package pl.justdoneit.shared

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.options
import org.springframework.test.web.servlet.post
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import pl.justdoneit.IntegrationTestBase
import pl.justdoneit.company.CompanyEntity
import pl.justdoneit.auth.AuthTokenResponse
import pl.justdoneit.auth.LoginRateLimiter
import pl.justdoneit.auth.LoginRequest
import pl.justdoneit.auth.RefreshRequest
import pl.justdoneit.auth.RefreshTokenRepository
import pl.justdoneit.auth.UserAuthStateCache
import pl.justdoneit.auth.UserSessionService
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserRepository
import tools.jackson.databind.ObjectMapper
import java.time.Clock

@Import(SecurityAndErrorHandlingIntegrationTest.TestErrorEndpointsConfig::class)
class SecurityAndErrorHandlingIntegrationTest : IntegrationTestBase() {

    @TestConfiguration
    class TestErrorEndpointsConfig {
        @RestController
        @RequestMapping("/api/v1/test-errors")
        class TestErrorController {
            @GetMapping("/boom")
            fun boom(): String = throw IllegalStateException("Sensitive SQL detail: password_hash leak")

            @GetMapping("/admin-only")
            @PreAuthorize("hasRole('ADMIN')")
            fun adminOnly(): String = "ok"
        }
    }

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var userRepository: UserRepository

    @Autowired
    private lateinit var refreshTokenRepository: RefreshTokenRepository

    @Autowired
    private lateinit var passwordEncoder: PasswordEncoder

    @Autowired
    private lateinit var loginRateLimiter: LoginRateLimiter

    @Autowired
    private lateinit var userAuthStateCache: UserAuthStateCache

    @Autowired
    private lateinit var userSessionService: UserSessionService

    @Autowired
    private lateinit var clock: Clock

    private lateinit var worker: UserEntity

    private lateinit var testCompany: CompanyEntity

    @BeforeEach
    fun setUp() {
        loginRateLimiter.clear()
        userAuthStateCache.evictAll()
        resetDatabase()
        testCompany = ensureTestCompany()

        worker = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "t.krawczyk",
                fullName = "Tomasz Krawczyk",
                phone = "+48505100200",
                specialization = "elektryk",
                role = UserRole.WORKER,
                passwordHash = checkNotNull(passwordEncoder.encode("WorkerPassword123!")),
                mustChangePassword = false,
                isActive = true,
                createdAt = clock.instant()
            )
        )
    }

    @Test
    fun `enforces 5 failed login attempts per 15 minutes across normalized username variants and returns 429 with Retry-After`() {
        val usernameVariants = listOf(
            "t.krawczyk",
            "T.KRAWCZYK",
            " t.krawczyk ",
            "T.Krawczyk",
            "  t.KRAWCZYK  "
        )

        usernameVariants.forEach { usernameVariant ->
            mockMvc.post("/api/v1/auth/login") {
                with { req -> req.remoteAddr = "198.51.100.10"; req }
                contentType = MediaType.APPLICATION_JSON
                content = objectMapper.writeValueAsString(LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = usernameVariant, password = "WrongPassword1!"))
            }.andExpect {
                status { isUnauthorized() }
                content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
                jsonPath("$.code") { value("INVALID_CREDENTIALS") }
            }
        }

        // 6th attempt from same IP + normalized username -> 429 Too Many Requests
        mockMvc.post("/api/v1/auth/login") {
            with { req -> req.remoteAddr = "198.51.100.10"; req }
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = "t.krawczyk", password = "WorkerPassword123!"))
        }.andExpect {
            status { isTooManyRequests() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            header { exists(HttpHeaders.RETRY_AFTER) }
            jsonPath("$.code") { value("TOO_MANY_REQUESTS") }
        }

        // Different IP is not rate-limited and succeeds
        mockMvc.post("/api/v1/auth/login") {
            with { req -> req.remoteAddr = "198.51.100.20"; req }
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = "t.krawczyk", password = "WorkerPassword123!"))
        }.andExpect {
            status { isOk() }
        }
    }

    @Test
    fun `evicts cached active state and revokes sessions immediately upon user deactivation`() {
        val tokens = login(worker.username, "WorkerPassword123!")

        // Populate UserAuthStateCache via authenticated call
        mockMvc.get("/api/v1/test-errors/admin-only") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${tokens.accessToken}")
        }.andExpect {
            status { isForbidden() }
        }

        // Deactivate user and invalidate sessions -> must take effect immediately (no 30s wait)
        worker.isActive = false
        userRepository.save(worker)
        userSessionService.invalidateUserSessions(worker.id)

        mockMvc.get("/api/v1/test-errors/admin-only") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${tokens.accessToken}")
        }.andExpect {
            status { isUnauthorized() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("UNAUTHORIZED") }
        }

        mockMvc.post("/api/v1/auth/refresh") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(RefreshRequest(tokens.refreshToken))
        }.andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("INVALID_TOKEN") }
        }
    }

    @Test
    fun `returns RFC 9457 ProblemDetail without leaking stacktraces for 400, 403, 404, 405, and 500`() {
        val tokens = login(worker.username, "WorkerPassword123!")

        // Malformed JSON -> 400 MALFORMED_REQUEST
        val malformed = mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.APPLICATION_JSON
            content = "{not-valid-json"
        }.andExpect {
            status { isBadRequest() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("MALFORMED_REQUEST") }
        }.andReturn().response.contentAsString
        assertFalse(malformed.contains("Jackson"))

        // Access denied -> 403 FORBIDDEN
        mockMvc.get("/api/v1/test-errors/admin-only") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${tokens.accessToken}")
        }.andExpect {
            status { isForbidden() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("FORBIDDEN") }
        }

        // Unknown endpoint -> 404 NOT_FOUND
        mockMvc.get("/api/v1/does-not-exist") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${tokens.accessToken}")
        }.andExpect {
            status { isNotFound() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("NOT_FOUND") }
        }

        // Wrong HTTP method -> 405 METHOD_NOT_ALLOWED
        mockMvc.get("/api/v1/auth/login") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${tokens.accessToken}")
        }.andExpect {
            status { isMethodNotAllowed() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("METHOD_NOT_ALLOWED") }
        }

        // Unsupported media type -> 415 UNSUPPORTED_MEDIA_TYPE
        mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.TEXT_PLAIN
            content = "plain-text"
        }.andExpect {
            status { isUnsupportedMediaType() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("UNSUPPORTED_MEDIA_TYPE") }
        }

        // Unhandled exception -> 500 INTERNAL_ERROR without leaking exception details or stacktrace
        val error500 = mockMvc.get("/api/v1/test-errors/boom") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${tokens.accessToken}")
        }.andExpect {
            status { isInternalServerError() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("INTERNAL_ERROR") }
            jsonPath("$.detail") { value("An unexpected error occurred") }
        }.andReturn().response.contentAsString
        assertFalse(error500.contains("Sensitive SQL"))
        assertFalse(error500.contains("IllegalStateException"))
        assertFalse(error500.contains("at pl.justdoneit"))
    }

    @Test
    fun `includes HTTP security headers including HSTS over HTTPS`() {
        val result = mockMvc.get("/actuator/health") {
            secure = true
        }.andExpect {
            status { isOk() }
            header { string("X-Content-Type-Options", "nosniff") }
            header { string("X-Frame-Options", "DENY") }
            header { string("Referrer-Policy", "no-referrer") }
            header { exists("Permissions-Policy") }
            header { exists("Strict-Transport-Security") }
        }.andReturn()

        val hsts = result.response.getHeader("Strict-Transport-Security").orEmpty()
        assertTrue(hsts.contains("max-age=31536000"))
        assertTrue(hsts.contains("includeSubDomains"))
    }

    @Test
    fun `enforces CORS allowlist for Web origins`() {
        mockMvc.options("/api/v1/auth/login") {
            header(HttpHeaders.ORIGIN, "http://localhost:3000")
            header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
            header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization, Content-Type, Accept, Idempotency-Key")
        }.andExpect {
            status { isOk() }
            header { string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3000") }
            header { string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true") }
        }

        mockMvc.post("/api/v1/auth/login") {
            header(HttpHeaders.ORIGIN, "http://localhost:3000")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = worker.username, password = "WorkerPassword123!"))
        }.andExpect {
            status { isOk() }
            header { string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3000") }
            header {
                string(
                    HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS,
                    "${HttpHeaders.RETRY_AFTER}, ${HttpHeaders.CONTENT_DISPOSITION}, ${HttpHeaders.ETAG}, ${HttpPreconditions.SERVER_TIME_HEADER}"
                )
            }
        }

        mockMvc.options("/api/v1/auth/login") {
            header(HttpHeaders.ORIGIN, "https://evil.example.com")
            header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
        }.andExpect {
            status { isForbidden() }
            header { doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN) }
        }
    }

    private fun login(username: String, password: String): AuthTokenResponse {
        val result = mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = username, password = password))
        }.andExpect {
            status { isOk() }
        }.andReturn()

        return objectMapper.readValue(result.response.contentAsString, AuthTokenResponse::class.java)
    }
}

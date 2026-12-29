package pl.justdoneit.shared

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import pl.justdoneit.IntegrationTestBase
import pl.justdoneit.company.CompanyEntity
import pl.justdoneit.attachment.AttachmentTempCleanupJob
import pl.justdoneit.attachment.StorageProperties
import pl.justdoneit.auth.AuthTokenResponse
import pl.justdoneit.auth.LoginRateLimiter
import pl.justdoneit.auth.LoginRequest
import pl.justdoneit.auth.LogoutRequest
import pl.justdoneit.auth.RefreshRequest
import pl.justdoneit.auth.TokenPairResponse
import pl.justdoneit.auth.UserAuthStateCache
import pl.justdoneit.project.ChangeProjectStatusRequest
import pl.justdoneit.project.CreateProjectRequest
import pl.justdoneit.project.ProjectDetailsResponse
import pl.justdoneit.project.ProjectErrorCodes
import pl.justdoneit.project.ProjectStatus
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserRepository
import tools.jackson.databind.ObjectMapper
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import java.time.Clock
import java.time.Duration

class SecurityHardeningIntegrationTest : IntegrationTestBase() {

    companion object {
        private const val PASSWORD = "StrongPassword123!"
    }

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var userRepository: UserRepository

    @Autowired
    private lateinit var passwordEncoder: PasswordEncoder

    @Autowired
    private lateinit var loginRateLimiter: LoginRateLimiter

    @Autowired
    private lateinit var userAuthStateCache: UserAuthStateCache

    @Autowired
    private lateinit var storageProperties: StorageProperties

    @Autowired
    private lateinit var attachmentTempCleanupJob: AttachmentTempCleanupJob

    @Autowired
    private lateinit var clock: Clock

    private lateinit var admin: UserEntity
    private lateinit var supervisorA: UserEntity
    private lateinit var supervisorB: UserEntity

    private lateinit var testCompany: CompanyEntity

    @BeforeEach
    fun setUp() {
        loginRateLimiter.clear()
        userAuthStateCache.evictAll()
        resetDatabase()
        testCompany = ensureTestCompany()
        Path.of(storageProperties.rootPath).toFile().listFiles()?.forEach { it.deleteRecursively() }

        val encoded = checkNotNull(passwordEncoder.encode(PASSWORD))
        val now = clock.instant()

        admin = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "admin_sh", fullName = "Szef", phone = "+48500700001", specialization = "admin", role = UserRole.ADMIN, passwordHash = encoded, createdAt = now)
        )
        supervisorA = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "sup_a_sh", fullName = "Brygadzista A", phone = "+48500700002", specialization = "brygadzista", role = UserRole.SUPERVISOR, passwordHash = encoded, createdAt = now)
        )
        supervisorB = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "sup_b_sh", fullName = "Brygadzista B", phone = "+48500700003", specialization = "brygadzista", role = UserRole.SUPERVISOR, passwordHash = encoded, createdAt = now)
        )
    }

    @Test
    fun `rejects oversized JSON request body (fixed and chunked) with 413, sets baseline CSP, and exposes health probes`() {
        val hugePayload = """{"phone":"+48500700001","password":"${"a".repeat(270_000)}"}"""
        mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.APPLICATION_JSON
            content = hugePayload
        }.andExpect {
            status { isContentTooLarge() }
            jsonPath("$.code") { value(ErrorCodes.FILE_TOO_LARGE) }
        }

        // Chunked transfer (no Content-Length) still returns 413 FILE_TOO_LARGE, not 400
        mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.APPLICATION_JSON
            content = hugePayload
            with { req ->
                req.removeHeader(HttpHeaders.CONTENT_LENGTH)
                req.addHeader(HttpHeaders.TRANSFER_ENCODING, "chunked")
                req
            }
        }.andExpect {
            status { isContentTooLarge() }
            jsonPath("$.code") { value(ErrorCodes.FILE_TOO_LARGE) }
        }

        // Actuator liveness/readiness probes are publicly accessible
        mockMvc.get("/actuator/health/liveness").andExpect { status { isOk() } }
        mockMvc.get("/actuator/health/readiness").andExpect { status { isOk() } }

        // Valid login right after still succeeds (rate limiter was not triggered) and response includes baseline CSP
        val token = login(admin.username).accessToken
        mockMvc.get("/api/v1/me") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $token")
        }.andExpect {
            status { isOk() }
            header { string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'") }
        }
    }

    @Test
    fun `blocks SUPERVISOR from creating a project assigned to another supervisor and enforces DELAYED state machine`() {
        val supervisorAToken = login(supervisorA.username).accessToken

        // SUPERVISOR A cannot assign project to SUPERVISOR B -> 403 SUPERVISOR_CHANGE_FORBIDDEN
        mockMvc.post("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateProjectRequest(
                    title = "Cross Supervisor",
                    address = "ul. Test 1",
                    description = "Opis",
                    supervisorId = supervisorB.id
                )
            )
        }.andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value(ProjectErrorCodes.SUPERVISOR_CHANGE_FORBIDDEN) }
        }

        // SUPERVISOR A can assign themselves -> 201 Created (PLANNED)
        val projectJson = mockMvc.post("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateProjectRequest(
                    title = "Own Project",
                    address = "ul. Test 2",
                    description = "Opis",
                    supervisorId = supervisorA.id
                )
            )
        }.andExpect { status { isCreated() } }.andReturn().response.contentAsString
        val project = objectMapper.readValue(projectJson, ProjectDetailsResponse::class.java)

        // PLANNED -> DELAYED -> IN_PROGRESS must be rejected (no stage started yet), while DELAYED -> PLANNED is allowed
        mockMvc.patch("/api/v1/projects/${project.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(ChangeProjectStatusRequest(status = ProjectStatus.DELAYED))
        }.andExpect { status { isOk() } }

        mockMvc.patch("/api/v1/projects/${project.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(ChangeProjectStatusRequest(status = ProjectStatus.IN_PROGRESS))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.INVALID_STATUS_TRANSITION) }
        }

        mockMvc.patch("/api/v1/projects/${project.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(ChangeProjectStatusRequest(status = ProjectStatus.PLANNED))
        }.andExpect {
            status { isOk() }
            jsonPath("$.status") { value(ProjectStatus.PLANNED.name) }
        }
    }

    @Test
    fun `logout revokes entire refresh token family and IPv6 rate-limiter masks to slash-64`() {
        val initial = login(admin.username)
        val rotatedBody = mockMvc.post("/api/v1/auth/refresh") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(RefreshRequest(initial.refreshToken))
        }.andExpect { status { isOk() } }.andReturn().response.contentAsString
        val rotated = objectMapper.readValue(rotatedBody, TokenPairResponse::class.java)

        // Logging out with the older stolen/rotated RT1 must revoke the entire family including RT2
        mockMvc.post("/api/v1/auth/logout") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(LogoutRequest(initial.refreshToken))
        }.andExpect { status { isNoContent() } }

        mockMvc.post("/api/v1/auth/refresh") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(RefreshRequest(rotated.refreshToken))
        }.andExpect { status { isUnauthorized() } }

        // IPv6 /64 normalization groups addresses from same subnet; IPv4-mapped IPv6 unwraps cleanly
        assertEquals(
            loginRateLimiter.normalizeIpKey("2001:db8:abcd:0012::1"),
            loginRateLimiter.normalizeIpKey("2001:db8:abcd:0012:ffff:ffff:ffff:ffff")
        )
        assertEquals("192.0.2.1", loginRateLimiter.normalizeIpKey("::ffff:192.0.2.1"))
    }

    @Test
    fun `purges stale upload temp files older than 1 hour while preserving fresh temp and real files`() {
        val dir = Files.createDirectories(Path.of(storageProperties.rootPath).resolve("attachments/proj-clean"))
        val staleTmp = Files.writeString(dir.resolve(".upload-stale.tmp"), "stale")
        Files.setLastModifiedTime(staleTmp, FileTime.from(clock.instant().minus(Duration.ofHours(2))))
        val freshTmp = Files.writeString(dir.resolve(".upload-fresh.tmp"), "fresh")
        val realFile = Files.writeString(dir.resolve("real-attachment-id"), "real")

        attachmentTempCleanupJob.purgeStaleTempFiles()

        assertFalse(Files.exists(staleTmp))
        assertTrue(Files.exists(freshTmp))
        assertTrue(Files.exists(realFile))
    }

    private fun login(username: String): AuthTokenResponse {
        val result = mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = username, password = PASSWORD))
        }.andExpect { status { isOk() } }.andReturn()
        return objectMapper.readValue(result.response.contentAsString, AuthTokenResponse::class.java)
    }
}

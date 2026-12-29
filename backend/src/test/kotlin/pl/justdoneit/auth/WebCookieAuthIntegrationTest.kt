package pl.justdoneit.auth

import jakarta.servlet.http.Cookie
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post
import pl.justdoneit.IntegrationTestBase
import pl.justdoneit.company.CompanyEntity
import pl.justdoneit.shared.UserRole
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserRepository
import tools.jackson.databind.ObjectMapper
import java.time.Clock

@TestPropertySource(
    properties = [
        "app.auth.web-cookie.enabled=true"
    ]
)
class WebCookieAuthIntegrationTest : IntegrationTestBase() {

    companion object {
        private const val PASSWORD = "StrongWebPassword123!"
        private const val ALLOWED_ORIGIN = "http://localhost:3000"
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
            UserEntity(companyId = testCompany.id, username = "web.worker",
                fullName = "Web Worker",
                email = "web@justdoneit.pl",
                specialization = "glazurnik",
                role = UserRole.WORKER,
                passwordHash = checkNotNull(passwordEncoder.encode(PASSWORD)),
                isActive = true,
                createdAt = clock.instant()
            )
        )
    }

    @Test
    fun `enforces 3-layer CSRF guard and rotates HttpOnly Host-prefixed refresh cookie across login, refresh, change-password, and logout`() {
        // 1. CSRF layer 1: missing X-Requested-With -> 403
        mockMvc.post("/api/v1/auth/login") {
            header(WebRefreshCookieHelper.HEADER_REFRESH_TRANSPORT, WebRefreshCookieHelper.TRANSPORT_COOKIE)
            header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
            header(WebCookieCsrfGuard.HEADER_SEC_FETCH_SITE, "same-site")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = worker.username, password = PASSWORD))
        }.andExpect { status { isForbidden() } }

        // 2. CSRF layer 2: Sec-Fetch-Site: cross-site -> 403
        mockMvc.post("/api/v1/auth/login") {
            header(WebRefreshCookieHelper.HEADER_REFRESH_TRANSPORT, WebRefreshCookieHelper.TRANSPORT_COOKIE)
            header(WebCookieCsrfGuard.HEADER_X_REQUESTED_WITH, "XMLHttpRequest")
            header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
            header(WebCookieCsrfGuard.HEADER_SEC_FETCH_SITE, "cross-site")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = worker.username, password = PASSWORD))
        }.andExpect { status { isForbidden() } }

        // 3. CSRF layer 3: disallowed Origin -> 403
        mockMvc.post("/api/v1/auth/login") {
            header(WebRefreshCookieHelper.HEADER_REFRESH_TRANSPORT, WebRefreshCookieHelper.TRANSPORT_COOKIE)
            header(WebCookieCsrfGuard.HEADER_X_REQUESTED_WITH, "XMLHttpRequest")
            header(HttpHeaders.ORIGIN, "https://evil.example")
            header(WebCookieCsrfGuard.HEADER_SEC_FETCH_SITE, "same-site")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = worker.username, password = PASSWORD))
        }.andExpect { status { isForbidden() } }

        // 4. Missing Sec-Fetch-Site header -> 403
        mockMvc.post("/api/v1/auth/login") {
            header(WebRefreshCookieHelper.HEADER_REFRESH_TRANSPORT, WebRefreshCookieHelper.TRANSPORT_COOKIE)
            header(WebCookieCsrfGuard.HEADER_X_REQUESTED_WITH, "XMLHttpRequest")
            header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = worker.username, password = PASSWORD))
        }.andExpect { status { isForbidden() } }

        // 5. Valid Web cookie login sets __Host-jdi_refresh cookie and hides refreshToken from JSON body
        val loginResult = mockMvc.post("/api/v1/auth/login") {
            header(WebRefreshCookieHelper.HEADER_REFRESH_TRANSPORT, WebRefreshCookieHelper.TRANSPORT_COOKIE)
            header(WebCookieCsrfGuard.HEADER_X_REQUESTED_WITH, "XMLHttpRequest")
            header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
            header(WebCookieCsrfGuard.HEADER_SEC_FETCH_SITE, "same-site")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = worker.username, password = PASSWORD))
        }.andExpect {
            status { isOk() }
            jsonPath("$.accessToken") { isNotEmpty() }
            jsonPath("$.refreshToken") { value("") }
        }.andReturn()

        val setCookie1 = checkNotNull(loginResult.response.getHeader(HttpHeaders.SET_COOKIE))
        assertTrue(setCookie1.startsWith("${WebAuthCookieProperties.DEFAULT_COOKIE_NAME}="))
        assertTrue(setCookie1.contains("HttpOnly"))
        assertTrue(setCookie1.contains("Secure"))
        assertTrue(setCookie1.contains("SameSite=Strict"))
        assertTrue(setCookie1.contains("Path=/"))
        val rt1 = extractCookieValue(setCookie1)
        assertTrue(rt1.isNotBlank())

        // 6. Refresh via cookie without CSRF header -> 403
        mockMvc.post("/api/v1/auth/refresh") {
            cookie(Cookie(WebAuthCookieProperties.DEFAULT_COOKIE_NAME, rt1))
            header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
            header(WebCookieCsrfGuard.HEADER_SEC_FETCH_SITE, "same-site")
        }.andExpect { status { isForbidden() } }

        // 7. Ambiguous refresh (both cookie transport header and JSON body) -> 400
        mockMvc.post("/api/v1/auth/refresh") {
            header(WebRefreshCookieHelper.HEADER_REFRESH_TRANSPORT, WebRefreshCookieHelper.TRANSPORT_COOKIE)
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(RefreshRequest(rt1))
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
        }

        // 8. Refresh via cookie with valid 3-layer CSRF rotates cookie and returns empty JSON refreshToken
        val refreshResult = mockMvc.post("/api/v1/auth/refresh") {
            cookie(Cookie(WebAuthCookieProperties.DEFAULT_COOKIE_NAME, rt1))
            header(WebCookieCsrfGuard.HEADER_X_REQUESTED_WITH, "XMLHttpRequest")
            header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
            header(WebCookieCsrfGuard.HEADER_SEC_FETCH_SITE, "same-site")
        }.andExpect {
            status { isOk() }
            jsonPath("$.accessToken") { isNotEmpty() }
            jsonPath("$.refreshToken") { value("") }
        }.andReturn()

        val refreshTokens = objectMapper.readValue(refreshResult.response.contentAsString, TokenPairResponse::class.java)
        val rt2 = extractCookieValue(checkNotNull(refreshResult.response.getHeader(HttpHeaders.SET_COOKIE)))
        assertNotEquals(rt1, rt2)

        // 9. Change-password in cookie mode: missing CSRF -> 403
        val updatedPassword = "RotatedWebPassword456!"
        mockMvc.post("/api/v1/auth/change-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${refreshTokens.accessToken}")
            cookie(Cookie(WebAuthCookieProperties.DEFAULT_COOKIE_NAME, rt2))
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(ChangePasswordRequest(PASSWORD, updatedPassword))
        }.andExpect { status { isForbidden() } }

        // 10. Change-password in cookie mode with CSRF rotates cookie, returns empty refreshToken, revokes rt2
        val changeResult = mockMvc.post("/api/v1/auth/change-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${refreshTokens.accessToken}")
            cookie(Cookie(WebAuthCookieProperties.DEFAULT_COOKIE_NAME, rt2))
            header(WebCookieCsrfGuard.HEADER_X_REQUESTED_WITH, "XMLHttpRequest")
            header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
            header(WebCookieCsrfGuard.HEADER_SEC_FETCH_SITE, "same-site")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(ChangePasswordRequest(PASSWORD, updatedPassword))
        }.andExpect {
            status { isOk() }
            jsonPath("$.accessToken") { isNotEmpty() }
            jsonPath("$.refreshToken") { value("") }
        }.andReturn()

        val rt3 = extractCookieValue(checkNotNull(changeResult.response.getHeader(HttpHeaders.SET_COOKIE)))
        assertNotEquals(rt2, rt3)

        // Old rt2 is revoked after password change
        mockMvc.post("/api/v1/auth/refresh") {
            cookie(Cookie(WebAuthCookieProperties.DEFAULT_COOKIE_NAME, rt2))
            header(WebCookieCsrfGuard.HEADER_X_REQUESTED_WITH, "XMLHttpRequest")
            header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
            header(WebCookieCsrfGuard.HEADER_SEC_FETCH_SITE, "same-site")
        }.andExpect { status { isUnauthorized() } }

        // 11. Logout via cookie without CSRF -> 403
        mockMvc.post("/api/v1/auth/logout") {
            cookie(Cookie(WebAuthCookieProperties.DEFAULT_COOKIE_NAME, rt3))
        }.andExpect { status { isForbidden() } }

        // 12. Logout via cookie revokes session and clears cookie (Max-Age=0)
        val logoutResult = mockMvc.post("/api/v1/auth/logout") {
            cookie(Cookie(WebAuthCookieProperties.DEFAULT_COOKIE_NAME, rt3))
            header(WebCookieCsrfGuard.HEADER_X_REQUESTED_WITH, "XMLHttpRequest")
            header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
            header(WebCookieCsrfGuard.HEADER_SEC_FETCH_SITE, "same-site")
        }.andExpect { status { isNoContent() } }.andReturn()

        val clearedCookie = checkNotNull(logoutResult.response.getHeader(HttpHeaders.SET_COOKIE))
        assertTrue(clearedCookie.contains("Max-Age=0"))

        // 13. Missing-cookie logout is idempotent 204 and clears cookie; missing-cookie refresh returns 401 and clears cookie
        val emptyLogout = mockMvc.post("/api/v1/auth/logout") {
            header(WebCookieCsrfGuard.HEADER_X_REQUESTED_WITH, "XMLHttpRequest")
            header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
            header(WebCookieCsrfGuard.HEADER_SEC_FETCH_SITE, "same-site")
        }.andExpect { status { isNoContent() } }.andReturn()
        assertTrue(checkNotNull(emptyLogout.response.getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0"))

        val missingCookieRefresh = mockMvc.post("/api/v1/auth/refresh") {
            header(WebCookieCsrfGuard.HEADER_X_REQUESTED_WITH, "XMLHttpRequest")
            header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
            header(WebCookieCsrfGuard.HEADER_SEC_FETCH_SITE, "same-site")
        }.andExpect { status { isUnauthorized() } }.andReturn()
        assertTrue(checkNotNull(missingCookieRefresh.response.getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0"))

        // 14. Reusing revoked cookie returns 401 and clears cookie
        val revokedResult = mockMvc.post("/api/v1/auth/refresh") {
            cookie(Cookie(WebAuthCookieProperties.DEFAULT_COOKIE_NAME, rt3))
            header(WebCookieCsrfGuard.HEADER_X_REQUESTED_WITH, "XMLHttpRequest")
            header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
            header(WebCookieCsrfGuard.HEADER_SEC_FETCH_SITE, "same-site")
        }.andExpect { status { isUnauthorized() } }.andReturn()
        assertTrue(checkNotNull(revokedResult.response.getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0"))

        // 15. Standard JSON mobile login still works identically without cookie headers
        val mobileLoginJson = mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = worker.username, password = updatedPassword))
        }.andExpect {
            status { isOk() }
            jsonPath("$.refreshToken") { isNotEmpty() }
        }.andReturn().response.contentAsString
        val mobileTokens = objectMapper.readValue(mobileLoginJson, AuthTokenResponse::class.java)
        assertEquals(null, mobileTokens.user.phone)
        assertTrue(mobileTokens.refreshToken.isNotBlank())
    }

    @Test
    fun `does not clear refresh cookie when logout is rate-limited with 429`() {
        repeat(60) {
            mockMvc.post("/api/v1/auth/logout") {
                header(WebCookieCsrfGuard.HEADER_X_REQUESTED_WITH, "XMLHttpRequest")
                header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
                header(WebCookieCsrfGuard.HEADER_SEC_FETCH_SITE, "same-site")
            }.andExpect { status { isNoContent() } }
        }

        val limited = mockMvc.post("/api/v1/auth/logout") {
            cookie(Cookie(WebAuthCookieProperties.DEFAULT_COOKIE_NAME, "still-valid-token"))
            header(WebCookieCsrfGuard.HEADER_X_REQUESTED_WITH, "XMLHttpRequest")
            header(HttpHeaders.ORIGIN, ALLOWED_ORIGIN)
            header(WebCookieCsrfGuard.HEADER_SEC_FETCH_SITE, "same-site")
        }.andExpect {
            status { isTooManyRequests() }
        }.andReturn()

        assertEquals(null, limited.response.getHeader(HttpHeaders.SET_COOKIE))
    }

    private fun extractCookieValue(setCookieHeader: String): String =
        setCookieHeader.substringAfter('=').substringBefore(';')
}

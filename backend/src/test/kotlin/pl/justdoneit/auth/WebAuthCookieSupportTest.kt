package pl.justdoneit.auth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.http.HttpHeaders
import org.springframework.mock.web.MockHttpServletRequest
import pl.justdoneit.shared.CorsOriginAllowlist
import pl.justdoneit.shared.ForbiddenException

class WebAuthCookieSupportTest {

    private fun allowlist(origins: List<String>, allowCredentials: Boolean = true): CorsOriginAllowlist =
        object : CorsOriginAllowlist {
            override val sanitizedOrigins: List<String> = origins
            override val allowCredentials: Boolean = allowCredentials
        }

    @Test
    fun `enforces RFC 6265 cookie name syntax and case-insensitive Host and Secure prefix invariants`() {
        WebAuthCookieProperties(enabled = true, cookieName = "__Host-jdi_refresh", secure = true, path = "/")
        WebAuthCookieProperties(enabled = true, cookieName = "__Secure-jdi_refresh", secure = true, path = "/api")

        assertThrows(IllegalArgumentException::class.java) {
            WebAuthCookieProperties(enabled = true, cookieName = "bad;cookie=name")
        }
        assertThrows(IllegalArgumentException::class.java) {
            WebAuthCookieProperties(enabled = true, cookieName = "__host-jdi_refresh", secure = false, path = "/")
        }
        assertThrows(IllegalArgumentException::class.java) {
            WebAuthCookieProperties(enabled = true, cookieName = "__HOST-jdi_refresh", secure = true, path = "/api/v1/auth")
        }
        assertThrows(IllegalArgumentException::class.java) {
            WebAuthCookieProperties(enabled = true, cookieName = "__secure-jdi_refresh", secure = false, path = "/")
        }
    }

    @Test
    fun `fails fast on misconfigured CORS or insecure web cookie outside exclusive dev profiles`() {
        val enabledSecure = WebAuthCookieProperties(enabled = true, secure = true)
        val enabledInsecure = WebAuthCookieProperties(
            enabled = true,
            cookieName = "jdi_refresh_dev",
            secure = false,
            path = "/"
        )

        // Missing allowCredentials or explicit origins
        assertThrows(IllegalStateException::class.java) {
            WebRefreshCookieHelper.validateConfiguration(
                enabledSecure,
                allowlist(listOf("https://app.justdoneit.pl"), allowCredentials = false),
                setOf("prod")
            )
        }
        assertThrows(IllegalStateException::class.java) {
            WebRefreshCookieHelper.validateConfiguration(
                enabledSecure,
                allowlist(emptyList(), allowCredentials = true),
                setOf("prod")
            )
        }
        assertThrows(IllegalStateException::class.java) {
            WebRefreshCookieHelper.validateConfiguration(
                enabledSecure,
                allowlist(listOf("*"), allowCredentials = true),
                setOf("prod")
            )
        }

        // secure=false rejected for empty, prod, or mixed prod+dev profiles
        assertThrows(IllegalStateException::class.java) {
            WebRefreshCookieHelper.validateConfiguration(
                enabledInsecure,
                allowlist(listOf("http://localhost:3000")),
                emptySet()
            )
        }
        assertThrows(IllegalStateException::class.java) {
            WebRefreshCookieHelper.validateConfiguration(
                enabledInsecure,
                allowlist(listOf("http://localhost:3000")),
                setOf("prod", "dev")
            )
        }

        // Valid configurations pass
        WebRefreshCookieHelper.validateConfiguration(
            enabledSecure,
            allowlist(listOf("https://app.justdoneit.pl")),
            setOf("prod")
        )
        WebRefreshCookieHelper.validateConfiguration(
            enabledInsecure,
            allowlist(listOf("http://localhost:3000")),
            setOf("local")
        )
    }

    @Test
    fun `CSRF guard requires X-Requested-With, Sec-Fetch-Site, and explicit CORS Origin without trusting Host`() {
        val guard = WebCookieCsrfGuard(allowlist(listOf("https://app.justdoneit.pl", "http://localhost:3000")))

        // Valid same-origin with default :443 port normalization
        val valid = MockHttpServletRequest("POST", "/api/v1/auth/refresh").apply {
            addHeader(WebCookieCsrfGuard.HEADER_X_REQUESTED_WITH, "XMLHttpRequest")
            addHeader(WebCookieCsrfGuard.HEADER_SEC_FETCH_SITE, "same-origin")
            addHeader(HttpHeaders.ORIGIN, "https://APP.JUSTDONEIT.PL:443")
        }
        guard.verify(valid)

        // Missing Sec-Fetch-Site must be rejected
        val missingSecFetch = MockHttpServletRequest("POST", "/api/v1/auth/refresh").apply {
            addHeader(WebCookieCsrfGuard.HEADER_X_REQUESTED_WITH, "XMLHttpRequest")
            addHeader(HttpHeaders.ORIGIN, "https://app.justdoneit.pl")
        }
        assertThrows(ForbiddenException::class.java) { guard.verify(missingSecFetch) }

        // Spoofed Host header matching attacker Origin must STILL be rejected (never trust serverName)
        val spoofedHost = MockHttpServletRequest("POST", "/api/v1/auth/refresh").apply {
            scheme = "https"
            serverName = "evil.example"
            serverPort = 443
            addHeader(HttpHeaders.HOST, "evil.example")
            addHeader(WebCookieCsrfGuard.HEADER_X_REQUESTED_WITH, "XMLHttpRequest")
            addHeader(WebCookieCsrfGuard.HEADER_SEC_FETCH_SITE, "same-origin")
            addHeader(HttpHeaders.ORIGIN, "https://evil.example")
        }
        assertThrows(ForbiddenException::class.java) { guard.verify(spoofedHost) }

        // Origin with path/query/null is rejected
        val badOrigin = MockHttpServletRequest("POST", "/api/v1/auth/refresh").apply {
            addHeader(WebCookieCsrfGuard.HEADER_X_REQUESTED_WITH, "XMLHttpRequest")
            addHeader(WebCookieCsrfGuard.HEADER_SEC_FETCH_SITE, "same-origin")
            addHeader(HttpHeaders.ORIGIN, "https://app.justdoneit.pl/extra")
        }
        assertThrows(ForbiddenException::class.java) { guard.verify(badOrigin) }
    }

    @Test
    fun `normalizes valid HTTP origins and rejects malformed ones`() {
        assertEquals("http://localhost", CorsOriginAllowlist.normalizeHttpOriginOrNull("HTTP://LOCALHOST:80"))
        assertEquals("https://app.justdoneit.pl", CorsOriginAllowlist.normalizeHttpOriginOrNull("https://app.justdoneit.pl:443"))
        assertEquals("http://localhost:3000", CorsOriginAllowlist.normalizeHttpOriginOrNull("http://localhost:3000"))
        assertNull(CorsOriginAllowlist.normalizeHttpOriginOrNull("null"))
        assertNull(CorsOriginAllowlist.normalizeHttpOriginOrNull("ftp://app.justdoneit.pl"))
        assertNull(CorsOriginAllowlist.normalizeHttpOriginOrNull("https://user@app.justdoneit.pl"))
        assertNull(CorsOriginAllowlist.normalizeHttpOriginOrNull("https://app.justdoneit.pl/path"))
    }
}

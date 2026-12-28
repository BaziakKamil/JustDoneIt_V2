package pl.justdoneit.auth

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.core.env.Environment
import org.springframework.http.HttpHeaders
import org.springframework.http.ResponseCookie
import org.springframework.stereotype.Component
import pl.justdoneit.shared.CorsOriginAllowlist
import pl.justdoneit.shared.ForbiddenException
import pl.justdoneit.shared.ValidationException
import java.util.Locale

@ConfigurationProperties(prefix = "app.auth.web-cookie")
data class WebAuthCookieProperties(
    val enabled: Boolean = false,
    val cookieName: String = DEFAULT_COOKIE_NAME,
    val secure: Boolean = true,
    val sameSite: String = "Strict",
    val path: String = "/"
) {
    init {
        require(COOKIE_NAME_REGEX.matches(cookieName)) {
            "app.auth.web-cookie.cookie-name must be a valid RFC 6265 cookie-name token"
        }
        require(sameSite in ALLOWED_SAME_SITE) {
            "app.auth.web-cookie.same-site must be one of $ALLOWED_SAME_SITE"
        }
        require(path.startsWith("/")) { "app.auth.web-cookie.path must start with '/'" }
        if (cookieName.startsWith("__Host-", ignoreCase = true)) {
            require(secure) { "__Host- cookies require app.auth.web-cookie.secure=true (RFC 6265bis)" }
            require(path == "/") { "__Host- cookies require app.auth.web-cookie.path=/ (RFC 6265bis)" }
        }
        if (cookieName.startsWith("__Secure-", ignoreCase = true)) {
            require(secure) { "__Secure- cookies require app.auth.web-cookie.secure=true (RFC 6265bis)" }
        }
    }

    companion object {
        const val DEFAULT_COOKIE_NAME = "__Host-jdi_refresh"
        private val ALLOWED_SAME_SITE = setOf("Strict", "Lax")
        private val COOKIE_NAME_REGEX = Regex("^[!#$%&'*+\\-.^_`|~0-9A-Za-z]+$")
    }
}

/**
 * 3-layer CSRF defense for cookie-based Web auth endpoints (`/auth/login`, `/auth/refresh`,
 * `/auth/logout`, `/auth/change-password`):
 * 1. Mandatory custom header `X-Requested-With` (forces CORS preflight, blocks HTML forms).
 * 2. Mandatory `Sec-Fetch-Site` allowlist (`same-origin` or `same-site`).
 * 3. Strict `Origin` match against the explicit configured CORS allowlist (never trusts `Host`).
 */
@Component
class WebCookieCsrfGuard(
    corsOriginAllowlist: CorsOriginAllowlist
) {
    private val normalizedAllowedOrigins: Set<String> = corsOriginAllowlist.sanitizedOrigins
        .filter { it != "*" }
        .mapNotNull(CorsOriginAllowlist::normalizeHttpOriginOrNull)
        .toSet()

    fun verify(request: HttpServletRequest) {
        val requestedWith = request.getHeader(HEADER_X_REQUESTED_WITH)?.trim()
        if (requestedWith.isNullOrEmpty()) {
            throw ForbiddenException("Missing required CSRF header")
        }

        val secFetchSite = request.getHeader(HEADER_SEC_FETCH_SITE)?.trim()?.lowercase(Locale.ROOT)
        if (secFetchSite == null || secFetchSite !in ALLOWED_FETCH_SITES) {
            throw ForbiddenException("Cross-site cookie request rejected")
        }

        val origin = request.getHeader(HttpHeaders.ORIGIN)?.trim()
        val normalizedOrigin = origin?.let(CorsOriginAllowlist::normalizeHttpOriginOrNull)
        if (normalizedOrigin == null || normalizedOrigin !in normalizedAllowedOrigins) {
            throw ForbiddenException("Origin not allowed for cookie authentication")
        }
    }

    companion object {
        const val HEADER_X_REQUESTED_WITH = "X-Requested-With"
        const val HEADER_SEC_FETCH_SITE = "Sec-Fetch-Site"
        private val ALLOWED_FETCH_SITES = setOf("same-origin", "same-site")
    }
}

@Component
class WebRefreshCookieHelper(
    private val properties: WebAuthCookieProperties,
    private val jwtProperties: JwtProperties,
    corsOriginAllowlist: CorsOriginAllowlist,
    environment: Environment
) {
    init {
        validateConfiguration(
            properties = properties,
            corsOriginAllowlist = corsOriginAllowlist,
            activeProfiles = environment.activeProfiles.toSet()
        )
    }

    val isEnabled: Boolean
        get() = properties.enabled

    /**
     * Parses `X-Auth-Refresh-Transport`. Returns `true` when cookie transport is requested and
     * enabled, `false` when header is absent, or fails closed (`400`/`403`) on unsupported values
     * or when cookie mode is disabled on the server.
     */
    fun resolveCookieTransportHeader(request: HttpServletRequest): Boolean {
        val rawHeader = request.getHeader(HEADER_REFRESH_TRANSPORT)?.trim()
        if (rawHeader.isNullOrEmpty()) {
            return false
        }
        if (!rawHeader.equals(TRANSPORT_COOKIE, ignoreCase = true)) {
            throw ValidationException(
                mapOf(HEADER_REFRESH_TRANSPORT to "Unsupported refresh transport '$rawHeader'")
            )
        }
        if (!properties.enabled) {
            throw ForbiddenException("Web cookie refresh transport is disabled")
        }
        return true
    }

    fun hasRefreshCookie(request: HttpServletRequest): Boolean {
        if (!properties.enabled) return false
        return request.cookies?.any { it.name == properties.cookieName } == true
    }

    fun extractRefreshCookie(request: HttpServletRequest): String? {
        if (!properties.enabled) return null
        return request.cookies
            ?.firstOrNull { it.name == properties.cookieName }
            ?.value
            ?.trim()
            ?.takeIf { it.isNotEmpty() && it.length <= MAX_REFRESH_TOKEN_LENGTH }
    }

    fun writeRefreshCookie(response: HttpServletResponse, refreshToken: String) {
        val cookie = ResponseCookie.from(properties.cookieName, refreshToken)
            .httpOnly(true)
            .secure(properties.secure)
            .sameSite(properties.sameSite)
            .path(properties.path)
            .maxAge(jwtProperties.refreshTokenTtl)
            .build()
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString())
    }

    fun clearRefreshCookie(response: HttpServletResponse) {
        val cookie = ResponseCookie.from(properties.cookieName, "")
            .httpOnly(true)
            .secure(properties.secure)
            .sameSite(properties.sameSite)
            .path(properties.path)
            .maxAge(0)
            .build()
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString())
    }

    companion object {
        const val HEADER_REFRESH_TRANSPORT = "X-Auth-Refresh-Transport"
        const val TRANSPORT_COOKIE = "cookie"
        const val MAX_REFRESH_TOKEN_LENGTH = 128
        private val ALLOWED_INSECURE_PROFILES: Set<String> = setOf("dev", "local", "test")

        fun validateConfiguration(
            properties: WebAuthCookieProperties,
            corsOriginAllowlist: CorsOriginAllowlist,
            activeProfiles: Set<String>
        ) {
            if (!properties.enabled) return

            check(corsOriginAllowlist.allowCredentials) {
                "app.cors.allow-credentials must be true when app.auth.web-cookie.enabled=true"
            }
            val hasExplicitOrigin = corsOriginAllowlist.sanitizedOrigins.any {
                it != "*" && CorsOriginAllowlist.normalizeHttpOriginOrNull(it) != null
            }
            check(hasExplicitOrigin) {
                "app.cors.allowed-origins must define at least one explicit origin when app.auth.web-cookie.enabled=true"
            }
            if (!properties.secure) {
                val normalizedProfiles = activeProfiles
                    .map { it.trim().lowercase(Locale.ROOT) }
                    .filter { it.isNotEmpty() }
                    .toSet()
                val allowed = normalizedProfiles.isNotEmpty() &&
                    normalizedProfiles.all { it in ALLOWED_INSECURE_PROFILES }
                check(allowed) {
                    "app.auth.web-cookie.secure=false is forbidden outside exclusive local/dev/test Spring profiles (active=$normalizedProfiles)"
                }
            }
        }
    }
}

package pl.justdoneit.auth

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.enums.ParameterIn
import io.swagger.v3.oas.annotations.headers.Header
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirements
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import jakarta.validation.Valid
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.ValidationException

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth", description = "Authentication, token rotation, logout, password recovery, and password change")
class AuthController(
    private val authService: AuthService,
    private val passwordResetService: PasswordResetService,
    private val webRefreshCookieHelper: WebRefreshCookieHelper,
    private val webCookieCsrfGuard: WebCookieCsrfGuard,
    private val loginRateLimiter: LoginRateLimiter
) {
    @PostMapping("/login")
    @SecurityRequirements
    @Operation(
        summary = "Authenticate with username and password (supports optional HttpOnly Web cookie mode)",
        parameters = [
            Parameter(
                name = WebRefreshCookieHelper.HEADER_REFRESH_TRANSPORT,
                `in` = ParameterIn.HEADER,
                required = false,
                description = "Optional 'cookie' value to deliver refreshToken via HttpOnly __Host-jdi_refresh cookie instead of JSON body (requires X-Requested-With, Sec-Fetch-Site, and allowed Origin)"
            )
        ]
    )
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Authenticated"),
        ApiResponse(
            responseCode = "401",
            description = "Invalid credentials",
            content = [Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = Schema(implementation = ProblemDetail::class))]
        ),
        ApiResponse(
            responseCode = "403",
            description = "Web cookie transport disabled or CSRF verification failed",
            content = [Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = Schema(implementation = ProblemDetail::class))]
        ),
        ApiResponse(
            responseCode = "429",
            description = "Rate limit exceeded",
            content = [Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = Schema(implementation = ProblemDetail::class))],
            headers = [
                Header(
                    name = HttpHeaders.RETRY_AFTER,
                    description = "Seconds to wait before retrying",
                    schema = Schema(type = "integer")
                )
            ]
        )
    )
    fun login(
        @Valid @RequestBody request: LoginRequest,
        httpRequest: HttpServletRequest,
        httpResponse: HttpServletResponse
    ): AuthTokenResponse {
        val cookieMode = webRefreshCookieHelper.resolveCookieTransportHeader(httpRequest)
        if (cookieMode) {
            webCookieCsrfGuard.verify(httpRequest)
        }
        val response = authService.login(request, clientIp = httpRequest.clientIp())
        return wrapCookieRefresh(cookieMode, httpResponse, response, response.refreshToken) {
            it.copy(refreshToken = "")
        }
    }

    @PostMapping("/refresh")
    @SecurityRequirements
    @Operation(
        summary = "Rotate refresh token and issue new token pair (JSON body or HttpOnly Web cookie)",
        description = "Mobile clients pass refreshToken in JSON body. Web clients in cookie mode omit the JSON body and send the __Host-jdi_refresh cookie with 3-layer CSRF headers."
    )
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Token pair rotated"),
        ApiResponse(
            responseCode = "400",
            description = "Missing refresh token or conflicting JSON body with cookie transport header",
            content = [Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = Schema(implementation = ProblemDetail::class))]
        ),
        ApiResponse(
            responseCode = "401",
            description = "Invalid, expired, or revoked refresh token",
            content = [Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = Schema(implementation = ProblemDetail::class))]
        ),
        ApiResponse(
            responseCode = "403",
            description = "Web cookie transport disabled or CSRF verification failed",
            content = [Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = Schema(implementation = ProblemDetail::class))]
        ),
        ApiResponse(
            responseCode = "429",
            description = "Rate limit exceeded",
            content = [Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = Schema(implementation = ProblemDetail::class))],
            headers = [
                Header(
                    name = HttpHeaders.RETRY_AFTER,
                    description = "Seconds to wait before retrying",
                    schema = Schema(type = "integer")
                )
            ]
        )
    )
    fun refresh(
        @Valid @RequestBody(required = false) request: RefreshRequest?,
        httpRequest: HttpServletRequest,
        httpResponse: HttpServletResponse
    ): TokenPairResponse {
        val headerRequestsCookie = webRefreshCookieHelper.resolveCookieTransportHeader(httpRequest)
        if (request != null) {
            if (headerRequestsCookie) {
                throw ValidationException(
                    mapOf("refreshToken" to "Do not send refreshToken in JSON body when requesting cookie transport")
                )
            }
            return authService.refresh(request, clientIp = httpRequest.clientIp())
        }
        if (!webRefreshCookieHelper.isEnabled) {
            throw ValidationException(mapOf("refreshToken" to "Refresh token is required"))
        }
        webCookieCsrfGuard.verify(httpRequest)
        val clientIp = httpRequest.clientIp()
        val cookieToken = webRefreshCookieHelper.extractRefreshCookie(httpRequest)
        if (cookieToken == null) {
            loginRateLimiter.checkAuthEndpointRateLimit(clientIp, "refresh")
            webRefreshCookieHelper.clearRefreshCookie(httpResponse)
            throw InvalidTokenException()
        }
        return try {
            val rotated = authService.refresh(RefreshRequest(cookieToken), clientIp = clientIp)
            wrapCookieRefresh(cookieMode = true, httpResponse, rotated, rotated.refreshToken) {
                it.copy(refreshToken = "")
            }
        } catch (ex: InvalidTokenException) {
            webRefreshCookieHelper.clearRefreshCookie(httpResponse)
            throw ex
        }
    }

    @PostMapping("/logout")
    @SecurityRequirements
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(
        summary = "Revoke refresh token session (JSON body or HttpOnly Web cookie)",
        description = "Mobile clients pass refreshToken in JSON body. Web clients in cookie mode omit the JSON body and send the __Host-jdi_refresh cookie with 3-layer CSRF headers."
    )
    @ApiResponses(
        ApiResponse(responseCode = "204", description = "Session revoked"),
        ApiResponse(
            responseCode = "400",
            description = "Missing refresh token or conflicting JSON body with cookie transport header",
            content = [Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = Schema(implementation = ProblemDetail::class))]
        ),
        ApiResponse(
            responseCode = "403",
            description = "Web cookie transport disabled or CSRF verification failed",
            content = [Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = Schema(implementation = ProblemDetail::class))]
        ),
        ApiResponse(
            responseCode = "429",
            description = "Rate limit exceeded",
            content = [Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = Schema(implementation = ProblemDetail::class))],
            headers = [
                Header(
                    name = HttpHeaders.RETRY_AFTER,
                    description = "Seconds to wait before retrying",
                    schema = Schema(type = "integer")
                )
            ]
        )
    )
    fun logout(
        @Valid @RequestBody(required = false) request: LogoutRequest?,
        httpRequest: HttpServletRequest,
        httpResponse: HttpServletResponse
    ) {
        val headerRequestsCookie = webRefreshCookieHelper.resolveCookieTransportHeader(httpRequest)
        if (request != null) {
            if (headerRequestsCookie) {
                throw ValidationException(
                    mapOf("refreshToken" to "Do not send refreshToken in JSON body when requesting cookie transport")
                )
            }
            authService.logout(request, clientIp = httpRequest.clientIp())
            return
        }
        if (!webRefreshCookieHelper.isEnabled) {
            throw ValidationException(mapOf("refreshToken" to "Refresh token is required"))
        }
        webCookieCsrfGuard.verify(httpRequest)
        val clientIp = httpRequest.clientIp()
        val cookieToken = webRefreshCookieHelper.extractRefreshCookie(httpRequest)
        if (cookieToken != null) {
            authService.logout(LogoutRequest(cookieToken), clientIp = clientIp)
        } else {
            loginRateLimiter.checkAuthEndpointRateLimit(clientIp, "logout")
        }
        webRefreshCookieHelper.clearRefreshCookie(httpResponse)
    }

    @PostMapping("/change-password")
    @Operation(
        summary = "Change current user's password and revoke previous sessions",
        parameters = [
            Parameter(
                name = WebRefreshCookieHelper.HEADER_REFRESH_TRANSPORT,
                `in` = ParameterIn.HEADER,
                required = false,
                description = "Optional 'cookie' value to rotate refreshToken via HttpOnly __Host-jdi_refresh cookie instead of JSON body"
            )
        ]
    )
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Password updated and fresh token pair issued"),
        ApiResponse(
            responseCode = "400",
            description = "Invalid current password or validation error",
            content = [Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = Schema(implementation = ProblemDetail::class))]
        ),
        ApiResponse(
            responseCode = "403",
            description = "Web cookie transport disabled or CSRF verification failed",
            content = [Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = Schema(implementation = ProblemDetail::class))]
        )
    )
    fun changePassword(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @Valid @RequestBody request: ChangePasswordRequest,
        httpRequest: HttpServletRequest,
        httpResponse: HttpServletResponse
    ): TokenPairResponse {
        val cookieMode = webRefreshCookieHelper.resolveCookieTransportHeader(httpRequest) ||
            webRefreshCookieHelper.hasRefreshCookie(httpRequest)
        if (cookieMode) {
            webCookieCsrfGuard.verify(httpRequest)
        }
        val rotated = authService.changePassword(principal.userId, request)
        return wrapCookieRefresh(cookieMode, httpResponse, rotated, rotated.refreshToken) {
            it.copy(refreshToken = "")
        }
    }

    @PostMapping("/forgot-password")
    @SecurityRequirements
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Request a one-time password reset code via optional email or phone (always returns 202)")
    @ApiResponses(
        ApiResponse(responseCode = "202", description = "Reset request accepted (neutral response without account enumeration)"),
        ApiResponse(
            responseCode = "400",
            description = "Validation error",
            content = [Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = Schema(implementation = ProblemDetail::class))]
        ),
        ApiResponse(
            responseCode = "429",
            description = "Rate limit exceeded",
            content = [Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = Schema(implementation = ProblemDetail::class))],
            headers = [
                Header(
                    name = HttpHeaders.RETRY_AFTER,
                    description = "Seconds to wait before retrying",
                    schema = Schema(type = "integer")
                )
            ]
        )
    )
    fun forgotPassword(
        @Valid @RequestBody request: ForgotPasswordRequest,
        httpRequest: HttpServletRequest
    ): ForgotPasswordResponse =
        passwordResetService.requestPasswordReset(request, clientIp = httpRequest.clientIp())

    @PostMapping("/reset-password/confirm")
    @SecurityRequirements
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Confirm one-time password reset code, update password, and revoke active sessions")
    @ApiResponses(
        ApiResponse(responseCode = "204", description = "Password reset successfully"),
        ApiResponse(
            responseCode = "400",
            description = "Invalid or expired reset code or validation error",
            content = [Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = Schema(implementation = ProblemDetail::class))]
        ),
        ApiResponse(
            responseCode = "429",
            description = "Rate limit exceeded",
            content = [Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = Schema(implementation = ProblemDetail::class))],
            headers = [
                Header(
                    name = HttpHeaders.RETRY_AFTER,
                    description = "Seconds to wait before retrying",
                    schema = Schema(type = "integer")
                )
            ]
        )
    )
    fun confirmPasswordReset(
        @Valid @RequestBody request: ConfirmPasswordResetRequest,
        httpRequest: HttpServletRequest
    ) {
        passwordResetService.confirmPasswordReset(request, clientIp = httpRequest.clientIp())
    }

    private inline fun <T> wrapCookieRefresh(
        cookieMode: Boolean,
        httpResponse: HttpServletResponse,
        payload: T,
        rawRefreshToken: String,
        clearBodyRefreshToken: (T) -> T
    ): T {
        if (!cookieMode) return payload
        webRefreshCookieHelper.writeRefreshCookie(httpResponse, rawRefreshToken)
        return clearBodyRefreshToken(payload)
    }

    private fun HttpServletRequest.clientIp(): String = remoteAddr ?: "unknown"
}

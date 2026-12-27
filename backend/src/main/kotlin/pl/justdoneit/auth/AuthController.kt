package pl.justdoneit.auth

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.headers.Header
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirements
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletRequest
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

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth", description = "Authentication, token rotation, logout, password recovery, and password change")
class AuthController(
    private val authService: AuthService,
    private val passwordResetService: PasswordResetService
) {
    @PostMapping("/login")
    @SecurityRequirements
    @Operation(summary = "Authenticate with username and password")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Authenticated"),
        ApiResponse(
            responseCode = "401",
            description = "Invalid credentials",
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
        httpRequest: HttpServletRequest
    ): AuthTokenResponse = authService.login(request, clientIp = httpRequest.clientIp())

    @PostMapping("/refresh")
    @SecurityRequirements
    @Operation(summary = "Rotate refresh token and issue new token pair")
    fun refresh(
        @Valid @RequestBody request: RefreshRequest,
        httpRequest: HttpServletRequest
    ): TokenPairResponse = authService.refresh(request, clientIp = httpRequest.clientIp())

    @PostMapping("/logout")
    @SecurityRequirements
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Revoke refresh token session")
    fun logout(
        @Valid @RequestBody request: LogoutRequest,
        httpRequest: HttpServletRequest
    ) {
        authService.logout(request, clientIp = httpRequest.clientIp())
    }

    @PostMapping("/change-password")
    @Operation(summary = "Change current user's password and revoke previous sessions")
    fun changePassword(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @Valid @RequestBody request: ChangePasswordRequest
    ): TokenPairResponse = authService.changePassword(principal.userId, request)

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

    private fun HttpServletRequest.clientIp(): String = remoteAddr ?: "unknown"
}

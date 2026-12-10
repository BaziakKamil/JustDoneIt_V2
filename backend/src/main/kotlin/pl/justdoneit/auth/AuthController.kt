package pl.justdoneit.auth

import io.swagger.v3.oas.annotations.headers.Header
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirements
import jakarta.servlet.http.HttpServletRequest
import jakarta.validation.Valid
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import pl.justdoneit.shared.AuthenticatedUser

@RestController
@RequestMapping("/api/v1/auth")
class AuthController(
    private val authService: AuthService
) {
    @PostMapping("/login")
    @SecurityRequirements
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Authenticated"),
        ApiResponse(responseCode = "401", description = "Invalid credentials"),
        ApiResponse(
            responseCode = "429",
            description = "Rate limit exceeded",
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
    ): AuthTokenResponse =
        authService.login(request, clientIp = httpRequest.remoteAddr ?: "unknown")

    @PostMapping("/refresh")
    @SecurityRequirements
    fun refresh(
        @Valid @RequestBody request: RefreshRequest,
        httpRequest: HttpServletRequest
    ): TokenPairResponse =
        authService.refresh(request, clientIp = httpRequest.remoteAddr ?: "unknown")

    @PostMapping("/logout")
    @SecurityRequirements
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun logout(
        @Valid @RequestBody request: LogoutRequest,
        httpRequest: HttpServletRequest
    ) {
        authService.logout(request, clientIp = httpRequest.remoteAddr ?: "unknown")
    }

    @PostMapping("/change-password")
    fun changePassword(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @Valid @RequestBody request: ChangePasswordRequest
    ): TokenPairResponse = authService.changePassword(principal.userId, request)
}

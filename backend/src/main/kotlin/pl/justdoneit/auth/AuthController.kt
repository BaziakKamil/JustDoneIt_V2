package pl.justdoneit.auth

import io.swagger.v3.oas.annotations.security.SecurityRequirements
import jakarta.servlet.http.HttpServletRequest
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/auth")
class AuthController(
    private val authService: AuthService
) {
    @PostMapping("/login")
    @SecurityRequirements
    fun login(
        @Valid @RequestBody request: LoginRequest,
        httpRequest: HttpServletRequest
    ): AuthTokenResponse =
        authService.login(request, clientIp = httpRequest.remoteAddr ?: "unknown")

    @PostMapping("/refresh")
    @SecurityRequirements
    fun refresh(@Valid @RequestBody request: RefreshRequest): TokenPairResponse =
        authService.refresh(request)

    @PostMapping("/logout")
    @SecurityRequirements
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun logout(@Valid @RequestBody request: LogoutRequest) {
        authService.logout(request)
    }

    @PostMapping("/change-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun changePassword(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @Valid @RequestBody request: ChangePasswordRequest
    ) {
        authService.changePassword(principal.userId, request)
    }
}

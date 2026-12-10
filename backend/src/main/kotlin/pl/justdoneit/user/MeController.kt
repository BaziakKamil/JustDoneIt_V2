package pl.justdoneit.user

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import pl.justdoneit.shared.AuthenticatedUser

@RestController
@RequestMapping("/api/v1/me")
@Tag(name = "Profile", description = "Current authenticated user profile")
class MeController(
    private val userService: UserService
) {
    @GetMapping
    @Operation(summary = "Get current authenticated user profile")
    fun getCurrentUser(@AuthenticationPrincipal principal: AuthenticatedUser): UserProfileResponse =
        userService.getCurrentUser(principal.userId)
}

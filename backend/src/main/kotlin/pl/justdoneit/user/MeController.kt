package pl.justdoneit.user

import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import pl.justdoneit.shared.AuthenticatedUser

@RestController
@RequestMapping("/api/v1/me")
class MeController(
    private val userService: UserService
) {
    @GetMapping
    fun getCurrentUser(@AuthenticationPrincipal principal: AuthenticatedUser): UserProfileResponse =
        userService.getCurrentUser(principal.userId)
}

package pl.justdoneit.user

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.PageResponse
import pl.justdoneit.shared.UserRole
import java.util.UUID

@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "Users", description = "Team member management and password reset")
class UserController(
    private val userService: UserService
) {
    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPERVISOR')")
    @Operation(
        summary = "List users with filtering, search, and pagination",
        description = "ADMIN receives full profiles and searches email/phone. SUPERVISOR receives minimized directory profiles (email omitted, mustChangePassword=false, ADMIN phone omitted) and searches username/fullName/specialization only."
    )
    fun listUsers(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @RequestParam(required = false) isActive: Boolean?,
        @RequestParam(required = false) role: UserRole?,
        @Parameter(description = "Case-insensitive search by username, fullName, or specialization (ADMIN also searches email and phone; max 100 chars)")
        @RequestParam(required = false) search: String?,
        @Parameter(description = "Zero-based page index (default 0)")
        @RequestParam(required = false) page: Int?,
        @Parameter(description = "Page size between 1 and 100 (default 20)")
        @RequestParam(required = false) size: Int?,
        @Parameter(description = "Sort format 'field,asc|desc'. Allowed fields: createdAt, username, fullName, role, isActive (default createdAt,desc)")
        @RequestParam(required = false) sort: String?
    ): PageResponse<UserProfileResponse> = userService.listUsers(
        actor = principal,
        isActive = isActive,
        role = role,
        search = search,
        page = page,
        size = size,
        sort = sort
    )

    @GetMapping("/{userId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPERVISOR')")
    @Operation(summary = "Get user profile by ID")
    fun getUserById(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable userId: UUID
    ): UserProfileResponse = userService.getUserById(principal, userId)

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create user with generated temporary password")
    fun createUser(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @Valid @RequestBody request: CreateUserRequest
    ): CreateUserResponse = userService.createUser(principal, request)

    @PatchMapping("/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update user profile, role, or active status")
    fun updateUser(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable userId: UUID,
        @Valid @RequestBody request: UpdateUserRequest
    ): UserProfileResponse = userService.updateUser(principal, userId, request)

    @PostMapping("/{userId}/reset-password")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Reset user password and revoke active sessions")
    fun resetPassword(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable userId: UUID
    ): ResetPasswordResponse = userService.resetPassword(principal, userId)
}

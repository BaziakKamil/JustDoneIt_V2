package pl.justdoneit.auth

import pl.justdoneit.user.UserRole
import java.util.UUID

data class AuthenticatedUser(
    val userId: UUID,
    val role: UserRole,
    val mustChangePassword: Boolean = false
)

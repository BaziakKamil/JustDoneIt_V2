package pl.justdoneit.shared

import java.util.UUID

data class AuthenticatedUser(
    val userId: UUID,
    val role: UserRole,
    val mustChangePassword: Boolean = false
)

package pl.justdoneit.shared

import java.util.UUID

data class AuthenticatedUser(
    val userId: UUID,
    val role: UserRole,
    val mustChangePassword: Boolean = false,
    val companyId: UUID? = null
) {
    fun requireCompanyId(): UUID = companyId
        ?: throw ForbiddenException("Platform SUPER_ADMIN cannot access company-scoped resources")
}

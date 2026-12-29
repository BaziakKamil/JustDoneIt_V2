package pl.justdoneit.platform

import jakarta.validation.Valid
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import pl.justdoneit.company.CompanyEntity
import pl.justdoneit.shared.MaxUtf8Bytes
import pl.justdoneit.shared.PasswordPolicy
import pl.justdoneit.user.UserProfileResponse
import java.time.Instant
import java.util.UUID

data class CompanyStatsResponse(
    val usersCount: Long,
    val activeUsersCount: Long,
    val projectsCount: Long,
    val storageUsedBytes: Long
)

data class CompanyResponse(
    val id: UUID,
    val slug: String,
    val name: String,
    val isActive: Boolean,
    val maxUsers: Int?,
    val maxProjects: Int?,
    val createdAt: Instant,
    val updatedAt: Instant,
    val stats: CompanyStatsResponse
)

data class CreateCompanyAdminRequest(
    @field:NotBlank(message = "Admin username is required")
    @field:Size(max = 64, message = "Username is too long")
    val username: String,

    @field:NotBlank(message = "Admin full name is required")
    @field:Size(max = 255, message = "Full name is too long")
    val fullName: String,

    @field:Size(max = 255, message = "Email is too long")
    val email: String? = null,

    @field:Size(max = 32, message = "Phone number is too long")
    val phone: String? = null,

    @field:Size(max = 255, message = "Specialization is too long")
    val specialization: String? = null,

    @field:Size(
        min = PasswordPolicy.MIN_LENGTH,
        max = PasswordPolicy.BCRYPT_MAX_BYTES,
        message = PasswordPolicy.LENGTH_MESSAGE
    )
    @field:MaxUtf8Bytes(
        value = PasswordPolicy.BCRYPT_MAX_BYTES,
        message = PasswordPolicy.BYTE_LIMIT_MESSAGE
    )
    val password: String? = null
) {
    override fun toString(): String =
        "CreateCompanyAdminRequest(username=***, fullName=***, email=***, phone=***, password=***)"
}

data class CreateCompanyRequest(
    @field:NotBlank(message = "Company slug is required")
    @field:Size(max = 64, message = "Company slug is too long")
    val slug: String,

    @field:NotBlank(message = "Company name is required")
    @field:Size(max = 255, message = "Company name is too long")
    val name: String,

    @field:Min(value = 1, message = "maxUsers must be at least 1")
    val maxUsers: Int? = null,

    @field:Min(value = 1, message = "maxProjects must be at least 1")
    val maxProjects: Int? = null,

    @field:Valid
    val admin: CreateCompanyAdminRequest
) {
    override fun toString(): String =
        "CreateCompanyRequest(slug=***, name=***, maxUsers=$maxUsers, maxProjects=$maxProjects, admin=***)"
}

data class CreateCompanyResponse(
    val company: CompanyResponse,
    val admin: UserProfileResponse,
    val temporaryPassword: String?
) {
    override fun toString(): String =
        "CreateCompanyResponse(companyId=${company.id}, adminId=${admin.id}, temporaryPassword=***)"
}

data class UpdateCompanyRequest(
    @field:Size(max = 255, message = "Company name is too long")
    val name: String? = null,

    val isActive: Boolean? = null,

    @field:Min(value = 1, message = "maxUsers must be at least 1")
    val maxUsers: Int? = null,

    val clearMaxUsers: Boolean = false,

    @field:Min(value = 1, message = "maxProjects must be at least 1")
    val maxProjects: Int? = null,

    val clearMaxProjects: Boolean = false
) {
    override fun toString(): String =
        "UpdateCompanyRequest(name=***, isActive=$isActive, maxUsers=$maxUsers, clearMaxUsers=$clearMaxUsers, maxProjects=$maxProjects, clearMaxProjects=$clearMaxProjects)"
}

fun CompanyEntity.toResponse(stats: CompanyStatsResponse): CompanyResponse = CompanyResponse(
    id = id,
    slug = slug,
    name = name,
    isActive = isActive,
    maxUsers = maxUsers,
    maxProjects = maxProjects,
    createdAt = createdAt,
    updatedAt = updatedAt,
    stats = stats
)

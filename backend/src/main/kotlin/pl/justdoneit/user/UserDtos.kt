package pl.justdoneit.user

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import pl.justdoneit.company.CompanyEntity
import pl.justdoneit.shared.MaxUtf8Bytes
import pl.justdoneit.shared.PasswordPolicy
import pl.justdoneit.shared.UserRole
import java.util.UUID

data class UserProfileResponse(
    val id: UUID,
    val username: String,
    val fullName: String,
    val email: String?,
    val phone: String?,
    val specialization: String,
    val role: UserRole,
    val mustChangePassword: Boolean,
    val isActive: Boolean,
    val companyId: UUID? = null,
    val companySlug: String? = null,
    val companyName: String? = null
) {
    override fun toString(): String =
        "UserProfileResponse(id=$id, companyId=$companyId, username=***, fullName=***, email=***, phone=***, specialization=$specialization, role=$role, mustChangePassword=$mustChangePassword, isActive=$isActive)"
}

data class CreateUserRequest(
    @field:NotBlank(message = "Username is required")
    @field:Size(max = 64, message = "Username is too long")
    val username: String,

    @field:NotBlank(message = "Full name is required")
    @field:Size(max = 255, message = "Full name is too long")
    val fullName: String,

    @field:Size(max = 255, message = "Email is too long")
    val email: String? = null,

    @field:Size(max = 32, message = "Phone number is too long")
    val phone: String? = null,

    @field:NotBlank(message = "Specialization is required")
    @field:Size(max = 255, message = "Specialization is too long")
    val specialization: String,

    val role: UserRole,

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
        "CreateUserRequest(username=***, fullName=***, email=***, phone=***, specialization=$specialization, role=$role, password=***)"
}

data class CreateUserResponse(
    val user: UserProfileResponse,
    val temporaryPassword: String?
) {
    override fun toString(): String =
        "CreateUserResponse(user=$user, temporaryPassword=***)"
}

data class UpdateUserRequest(
    @field:Size(max = 64, message = "Username is too long")
    val username: String? = null,

    @field:Size(max = 255, message = "Full name is too long")
    val fullName: String? = null,

    @field:Size(max = 255, message = "Email is too long")
    val email: String? = null,

    val clearEmail: Boolean = false,

    @field:Size(max = 32, message = "Phone number is too long")
    val phone: String? = null,

    val clearPhone: Boolean = false,

    @field:Size(max = 255, message = "Specialization is too long")
    val specialization: String? = null,

    val role: UserRole? = null,

    val isActive: Boolean? = null
) {
    override fun toString(): String =
        "UpdateUserRequest(username=***, fullName=***, email=***, clearEmail=$clearEmail, phone=***, clearPhone=$clearPhone, specialization=$specialization, role=$role, isActive=$isActive)"
}

data class ResetPasswordResponse(
    val userId: UUID,
    val temporaryPassword: String
) {
    override fun toString(): String =
        "ResetPasswordResponse(userId=$userId, temporaryPassword=***)"
}

fun UserEntity.toProfileResponse(company: CompanyEntity? = null): UserProfileResponse = UserProfileResponse(
    id = id,
    username = username,
    fullName = fullName,
    email = email,
    phone = phone,
    specialization = specialization,
    role = role,
    mustChangePassword = mustChangePassword,
    isActive = isActive,
    companyId = companyId,
    companySlug = company?.slug,
    companyName = company?.name
)

/**
 * Minimized directory projection for `SUPERVISOR` callers on `GET /api/v1/users`:
 * redacts private recovery `email`, hides `mustChangePassword` account state, and hides
 * `ADMIN` phone recovery details while retaining field crew contact phone numbers.
 */
fun UserEntity.toSupervisorProfileResponse(company: CompanyEntity? = null): UserProfileResponse = UserProfileResponse(
    id = id,
    username = username,
    fullName = fullName,
    email = null,
    phone = if (role == UserRole.ADMIN) null else phone,
    specialization = specialization,
    role = role,
    mustChangePassword = false,
    isActive = isActive,
    companyId = companyId,
    companySlug = company?.slug,
    companyName = company?.name
)

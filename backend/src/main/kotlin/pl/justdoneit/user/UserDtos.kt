package pl.justdoneit.user

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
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
    val isActive: Boolean
)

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
)

data class CreateUserResponse(
    val user: UserProfileResponse,
    val temporaryPassword: String?
)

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
)

data class ResetPasswordResponse(
    val userId: UUID,
    val temporaryPassword: String
)

fun UserEntity.toProfileResponse(): UserProfileResponse = UserProfileResponse(
    id = id,
    username = username,
    fullName = fullName,
    email = email,
    phone = phone,
    specialization = specialization,
    role = role,
    mustChangePassword = mustChangePassword,
    isActive = isActive
)

package pl.justdoneit.auth

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import pl.justdoneit.shared.MaxUtf8Bytes
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserRole
import java.util.UUID

data class LoginRequest(
    @field:NotBlank(message = "Phone number is required")
    @field:Size(max = 32, message = "Phone number is too long")
    val phone: String,
    @field:NotBlank(message = "Password is required")
    @field:Size(max = PasswordLimits.BCRYPT_MAX_BYTES, message = "Password is too long")
    val password: String
)

data class RefreshRequest(
    @field:NotBlank(message = "Refresh token is required")
    @field:Size(max = 128, message = "Refresh token is too long")
    val refreshToken: String
)

data class LogoutRequest(
    @field:NotBlank(message = "Refresh token is required")
    @field:Size(max = 128, message = "Refresh token is too long")
    val refreshToken: String
)

data class ChangePasswordRequest(
    @field:NotBlank(message = "Current password is required")
    @field:Size(max = PasswordLimits.BCRYPT_MAX_BYTES, message = "Current password is too long")
    val currentPassword: String,
    @field:NotBlank(message = "New password is required")
    @field:Size(
        min = PasswordLimits.MIN_LENGTH,
        max = PasswordLimits.BCRYPT_MAX_BYTES,
        message = "New password must be between 10 and 72 characters"
    )
    @field:MaxUtf8Bytes(
        value = PasswordLimits.BCRYPT_MAX_BYTES,
        message = "New password must not exceed 72 UTF-8 bytes"
    )
    val newPassword: String
)

data class UserProfileResponse(
    val id: UUID,
    val fullName: String,
    val phone: String,
    val specialization: String,
    val role: UserRole,
    val mustChangePassword: Boolean,
    val isActive: Boolean
)

data class AuthTokenResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long,
    val user: UserProfileResponse
)

data class TokenPairResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long
)

fun UserEntity.toProfileResponse(): UserProfileResponse = UserProfileResponse(
    id = id,
    fullName = fullName,
    phone = phone,
    specialization = specialization,
    role = role,
    mustChangePassword = mustChangePassword,
    isActive = isActive
)

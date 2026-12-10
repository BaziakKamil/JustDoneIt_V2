package pl.justdoneit.auth

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import pl.justdoneit.shared.MaxUtf8Bytes
import pl.justdoneit.shared.PasswordPolicy
import pl.justdoneit.user.UserProfileResponse

data class LoginRequest(
    @field:NotBlank(message = "Phone number is required")
    @field:Size(max = 32, message = "Phone number is too long")
    val phone: String,
    @field:NotBlank(message = "Password is required")
    @field:Size(max = PasswordPolicy.BCRYPT_MAX_BYTES, message = "Password is too long")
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
    @field:Size(max = PasswordPolicy.BCRYPT_MAX_BYTES, message = "Current password is too long")
    val currentPassword: String,
    @field:NotBlank(message = "New password is required")
    @field:Size(
        min = PasswordPolicy.MIN_LENGTH,
        max = PasswordPolicy.BCRYPT_MAX_BYTES,
        message = PasswordPolicy.LENGTH_MESSAGE
    )
    @field:MaxUtf8Bytes(
        value = PasswordPolicy.BCRYPT_MAX_BYTES,
        message = PasswordPolicy.BYTE_LIMIT_MESSAGE
    )
    val newPassword: String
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

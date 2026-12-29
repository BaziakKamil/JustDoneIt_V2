package pl.justdoneit.auth

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import pl.justdoneit.shared.MaxUtf8Bytes
import pl.justdoneit.shared.PasswordPolicy
import pl.justdoneit.user.UserProfileResponse

data class LoginRequest(
    @field:Size(max = 64, message = "Company slug is too long")
    val companySlug: String? = null,
    @field:NotBlank(message = "Username is required")
    @field:Size(max = 64, message = "Username is too long")
    val username: String,
    @field:NotBlank(message = "Password is required")
    @field:Size(max = PasswordPolicy.BCRYPT_MAX_BYTES, message = "Password is too long")
    val password: String
) {
    override fun toString(): String = "LoginRequest(companySlug=***, username=***, password=***)"
}

data class RefreshRequest(
    @field:NotBlank(message = "Refresh token is required")
    @field:Size(max = 128, message = "Refresh token is too long")
    val refreshToken: String
) {
    override fun toString(): String = "RefreshRequest(refreshToken=***)"
}

data class LogoutRequest(
    @field:NotBlank(message = "Refresh token is required")
    @field:Size(max = 128, message = "Refresh token is too long")
    val refreshToken: String
) {
    override fun toString(): String = "LogoutRequest(refreshToken=***)"
}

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
) {
    override fun toString(): String = "ChangePasswordRequest(currentPassword=***, newPassword=***)"
}

data class ForgotPasswordRequest(
    @field:Size(max = 64, message = "Company slug is too long")
    val companySlug: String? = null,
    @field:NotBlank(message = "Email or phone number is required")
    @field:Size(max = 255, message = "Identifier is too long")
    val identifier: String
) {
    override fun toString(): String = "ForgotPasswordRequest(companySlug=***, identifier=***)"
}

data class ForgotPasswordResponse(
    val message: String
)

data class ConfirmPasswordResetRequest(
    @field:Size(max = 64, message = "Company slug is too long")
    val companySlug: String? = null,
    @field:NotBlank(message = "Email or phone number is required")
    @field:Size(max = 255, message = "Identifier is too long")
    val identifier: String,
    @field:NotBlank(message = "Reset code is required")
    @field:Size(max = 32, message = "Reset code is too long")
    val code: String,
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
) {
    override fun toString(): String =
        "ConfirmPasswordResetRequest(companySlug=***, identifier=***, code=***, newPassword=***)"
}

data class AuthTokenResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long,
    val user: UserProfileResponse
) {
    override fun toString(): String =
        "AuthTokenResponse(accessToken=***, refreshToken=***, expiresInSeconds=$expiresInSeconds, userId=${user.id})"
}

data class TokenPairResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long
) {
    override fun toString(): String =
        "TokenPairResponse(accessToken=***, refreshToken=***, expiresInSeconds=$expiresInSeconds)"
}

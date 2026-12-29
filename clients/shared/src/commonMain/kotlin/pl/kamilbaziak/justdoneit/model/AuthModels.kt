/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.model

import kotlinx.serialization.Serializable

@Serializable
data class UserProfile(
    val id: String,
    val username: String,
    val fullName: String,
    val email: String? = null,
    val phone: String? = null,
    val specialization: String,
    val role: UserRole,
    val mustChangePassword: Boolean,
    val isActive: Boolean,
    val companyId: String? = null,
    val companySlug: String? = null,
    val companyName: String? = null
) {
    override fun toString(): String =
        "UserProfile(id=$id, companyId=$companyId, role=$role, mustChangePassword=$mustChangePassword, isActive=$isActive)"
}

@Serializable
data class AuthTokens(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long
) {
    override fun toString(): String =
        "AuthTokens(accessToken=***, refreshToken=***, expiresInSeconds=$expiresInSeconds)"
}

@Serializable
data class AuthSessionResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long,
    val user: UserProfile
) {
    fun toAuthTokens(): AuthTokens = AuthTokens(
        accessToken = accessToken,
        refreshToken = refreshToken,
        expiresInSeconds = expiresInSeconds
    )

    override fun toString(): String =
        "AuthSessionResponse(accessToken=***, refreshToken=***, expiresInSeconds=$expiresInSeconds, userId=${user.id})"
}

@Serializable
data class LoginRequest(
    val username: String,
    val password: String,
    val companySlug: String? = null
) {
    override fun toString(): String = "LoginRequest(companySlug=***, username=***, password=***)"
}

@Serializable
data class RefreshRequest(
    val refreshToken: String
) {
    override fun toString(): String = "RefreshRequest(refreshToken=***)"
}

@Serializable
data class LogoutRequest(
    val refreshToken: String
) {
    override fun toString(): String = "LogoutRequest(refreshToken=***)"
}

@Serializable
data class ChangePasswordRequest(
    val currentPassword: String,
    val newPassword: String
) {
    override fun toString(): String = "ChangePasswordRequest(currentPassword=***, newPassword=***)"
}

@Serializable
data class ForgotPasswordRequest(
    val identifier: String,
    val companySlug: String? = null
) {
    override fun toString(): String = "ForgotPasswordRequest(companySlug=***, identifier=***)"
}

@Serializable
data class ForgotPasswordResponse(
    val message: String
)

@Serializable
data class ConfirmPasswordResetRequest(
    val identifier: String,
    val code: String,
    val newPassword: String,
    val companySlug: String? = null
) {
    override fun toString(): String =
        "ConfirmPasswordResetRequest(companySlug=***, identifier=***, code=***, newPassword=***)"
}

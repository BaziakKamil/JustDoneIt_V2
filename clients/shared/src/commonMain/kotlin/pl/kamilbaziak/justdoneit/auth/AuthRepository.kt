/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.auth

import pl.kamilbaziak.justdoneit.model.AuthSessionResponse
import pl.kamilbaziak.justdoneit.model.AuthTokens
import pl.kamilbaziak.justdoneit.model.ChangePasswordRequest
import pl.kamilbaziak.justdoneit.model.ConfirmPasswordResetRequest
import pl.kamilbaziak.justdoneit.model.ForgotPasswordRequest
import pl.kamilbaziak.justdoneit.model.ForgotPasswordResponse
import pl.kamilbaziak.justdoneit.model.LoginRequest
import pl.kamilbaziak.justdoneit.model.LogoutRequest
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.security.normalizeCompanySlug

interface AuthRepository {
    suspend fun currentSessionGeneration(): Long
    suspend fun hasStoredSession(): Boolean
    suspend fun login(
        username: String,
        password: String,
        companySlug: String? = null
    ): ApiResult<AuthSessionResponse>

    suspend fun forgotPassword(
        identifier: String,
        companySlug: String? = null
    ): ApiResult<ForgotPasswordResponse>

    suspend fun confirmPasswordReset(
        identifier: String,
        code: String,
        newPassword: String,
        companySlug: String? = null
    ): ApiResult<Unit>

    suspend fun changePassword(currentPassword: String, newPassword: String): ApiResult<AuthTokens>
    suspend fun getMe(): ApiResult<UserProfile>
    suspend fun clearLocalSession(): Pair<AuthTokens?, Long>
    suspend fun revokeRemoteSession(refreshToken: String): ApiResult<Unit>
}

class DefaultAuthRepository(
    private val authApi: AuthApi,
    private val tokenRefreshCoordinator: TokenRefreshCoordinator
) : AuthRepository {

    override suspend fun currentSessionGeneration(): Long =
        tokenRefreshCoordinator.currentGeneration()

    override suspend fun hasStoredSession(): Boolean =
        tokenRefreshCoordinator.loadTokens() != null

    override suspend fun login(
        username: String,
        password: String,
        companySlug: String?
    ): ApiResult<AuthSessionResponse> {
        val result = authApi.login(
            LoginRequest(
                username = username,
                password = password,
                companySlug = normalizeCompanySlug(companySlug)
            )
        )
        if (result is ApiResult.Success) {
            tokenRefreshCoordinator.startSession(result.data.toAuthTokens())
        }
        return result
    }

    override suspend fun forgotPassword(
        identifier: String,
        companySlug: String?
    ): ApiResult<ForgotPasswordResponse> = authApi.forgotPassword(
        ForgotPasswordRequest(
            identifier = identifier,
            companySlug = normalizeCompanySlug(companySlug)
        )
    )

    override suspend fun confirmPasswordReset(
        identifier: String,
        code: String,
        newPassword: String,
        companySlug: String?
    ): ApiResult<Unit> = authApi.confirmPasswordReset(
        ConfirmPasswordResetRequest(
            identifier = identifier,
            code = code,
            newPassword = newPassword,
            companySlug = normalizeCompanySlug(companySlug)
        )
    )

    override suspend fun changePassword(currentPassword: String, newPassword: String): ApiResult<AuthTokens> {
        val startGeneration = tokenRefreshCoordinator.currentGeneration()
        val result = authApi.changePassword(
            ChangePasswordRequest(
                currentPassword = currentPassword,
                newPassword = newPassword
            )
        )
        if (result is ApiResult.Success) {
            tokenRefreshCoordinator.rotateSessionTokens(
                tokens = result.data,
                expectedGeneration = startGeneration
            )
        }
        return result
    }

    override suspend fun getMe(): ApiResult<UserProfile> = authApi.getMe()

    override suspend fun clearLocalSession(): Pair<AuthTokens?, Long> =
        tokenRefreshCoordinator.clearTokens()

    override suspend fun revokeRemoteSession(refreshToken: String): ApiResult<Unit> =
        authApi.logout(LogoutRequest(refreshToken = refreshToken))
}

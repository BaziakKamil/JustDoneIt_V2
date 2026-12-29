/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.auth

import io.ktor.client.HttpClient
import io.ktor.client.plugins.auth.AuthCircuitBreaker
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import pl.kamilbaziak.justdoneit.model.AuthSessionResponse
import pl.kamilbaziak.justdoneit.model.AuthTokens
import pl.kamilbaziak.justdoneit.model.ChangePasswordRequest
import pl.kamilbaziak.justdoneit.model.ConfirmPasswordResetRequest
import pl.kamilbaziak.justdoneit.model.ForgotPasswordRequest
import pl.kamilbaziak.justdoneit.model.ForgotPasswordResponse
import pl.kamilbaziak.justdoneit.model.LoginRequest
import pl.kamilbaziak.justdoneit.model.LogoutRequest
import pl.kamilbaziak.justdoneit.model.RefreshRequest
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.network.DefaultApiJson
import pl.kamilbaziak.justdoneit.network.safeApiCall

interface AuthApi {
    suspend fun login(request: LoginRequest): ApiResult<AuthSessionResponse>
    suspend fun refresh(request: RefreshRequest): ApiResult<AuthTokens>
    suspend fun logout(request: LogoutRequest): ApiResult<Unit>
    suspend fun changePassword(request: ChangePasswordRequest): ApiResult<AuthTokens>
    suspend fun forgotPassword(request: ForgotPasswordRequest): ApiResult<ForgotPasswordResponse>
    suspend fun confirmPasswordReset(request: ConfirmPasswordResetRequest): ApiResult<Unit>
    suspend fun getMe(): ApiResult<UserProfile>
}

class KtorAuthApi(
    private val httpClient: HttpClient,
    private val json: Json = DefaultApiJson
) : AuthApi {

    override suspend fun login(request: LoginRequest): ApiResult<AuthSessionResponse> =
        postPublic("auth/login", request)

    override suspend fun refresh(request: RefreshRequest): ApiResult<AuthTokens> =
        postPublic("auth/refresh", request)

    override suspend fun logout(request: LogoutRequest): ApiResult<Unit> =
        postPublic("auth/logout", request)

    override suspend fun changePassword(request: ChangePasswordRequest): ApiResult<AuthTokens> =
        httpClient.safeApiCall(json) {
            post("auth/change-password") {
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }

    override suspend fun forgotPassword(request: ForgotPasswordRequest): ApiResult<ForgotPasswordResponse> =
        postPublic("auth/forgot-password", request)

    override suspend fun confirmPasswordReset(request: ConfirmPasswordResetRequest): ApiResult<Unit> =
        postPublic("auth/reset-password/confirm", request)

    override suspend fun getMe(): ApiResult<UserProfile> =
        httpClient.safeApiCall(json) {
            get("me")
        }

    private suspend inline fun <reified Req, reified Res> postPublic(
        path: String,
        body: Req
    ): ApiResult<Res> = httpClient.safeApiCall(json) {
        post(path) {
            attributes.put(AuthCircuitBreaker, Unit)
            contentType(ContentType.Application.Json)
            setBody(body)
        }
    }

    companion object {
        val PUBLIC_AUTH_RELATIVE_PATHS: Set<String> = setOf(
            "auth/login",
            "auth/refresh",
            "auth/logout",
            "auth/forgot-password",
            "auth/reset-password/confirm"
        )
    }
}

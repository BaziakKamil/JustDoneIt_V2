/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.data

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import pl.kamilbaziak.justdoneit.model.CreateUserRequest
import pl.kamilbaziak.justdoneit.model.CreateUserResponse
import pl.kamilbaziak.justdoneit.model.PageResponse
import pl.kamilbaziak.justdoneit.model.ResetPasswordResponse
import pl.kamilbaziak.justdoneit.model.UpdateUserRequest
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.network.DefaultApiJson
import pl.kamilbaziak.justdoneit.network.safeApiCall

interface UsersApi {
    suspend fun listUsers(
        isActive: Boolean? = null,
        role: UserRole? = null,
        search: String? = null,
        page: Int? = null,
        size: Int? = null,
        sort: String? = null
    ): ApiResult<PageResponse<UserProfile>>

    suspend fun getUserById(userId: String): ApiResult<UserProfile>

    suspend fun createUser(request: CreateUserRequest): ApiResult<CreateUserResponse>

    suspend fun updateUser(
        userId: String,
        request: UpdateUserRequest
    ): ApiResult<UserProfile>

    suspend fun resetPassword(userId: String): ApiResult<ResetPasswordResponse>
}

class KtorUsersApi(
    private val httpClient: HttpClient,
    private val json: Json = DefaultApiJson
) : UsersApi {

    override suspend fun listUsers(
        isActive: Boolean?,
        role: UserRole?,
        search: String?,
        page: Int?,
        size: Int?,
        sort: String?
    ): ApiResult<PageResponse<UserProfile>> = httpClient.safeApiCall(json) {
        get {
            url { appendValidatedSegments("users") }
            isActive?.let { parameter("isActive", it) }
            role?.let { parameter("role", it.name) }
            search?.takeIf { it.isNotBlank() }?.let { parameter("search", it.trim()) }
            applyPagination(page, size, sort)
        }
    }

    override suspend fun getUserById(userId: String): ApiResult<UserProfile> =
        httpClient.safeApiCall(json) {
            get {
                url { appendValidatedSegments("users", userId) }
            }
        }

    override suspend fun createUser(request: CreateUserRequest): ApiResult<CreateUserResponse> =
        httpClient.safeApiCall(json) {
            post {
                url { appendValidatedSegments("users") }
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }

    override suspend fun updateUser(
        userId: String,
        request: UpdateUserRequest
    ): ApiResult<UserProfile> = httpClient.safeApiCall(json) {
        patch {
            url { appendValidatedSegments("users", userId) }
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    override suspend fun resetPassword(userId: String): ApiResult<ResetPasswordResponse> =
        httpClient.safeApiCall(json) {
            post {
                url { appendValidatedSegments("users", userId, "reset-password") }
            }
        }
}

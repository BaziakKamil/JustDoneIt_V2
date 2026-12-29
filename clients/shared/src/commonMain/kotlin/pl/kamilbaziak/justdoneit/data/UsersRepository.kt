/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.data

import pl.kamilbaziak.justdoneit.model.CreateUserRequest
import pl.kamilbaziak.justdoneit.model.CreateUserResponse
import pl.kamilbaziak.justdoneit.model.PageResponse
import pl.kamilbaziak.justdoneit.model.ResetPasswordResponse
import pl.kamilbaziak.justdoneit.model.UpdateUserRequest
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.network.ApiResult

interface UsersRepository {
    suspend fun listUsers(
        isActive: Boolean? = null,
        role: UserRole? = null,
        search: String? = null,
        page: Int = 0,
        size: Int = DEFAULT_PAGE_SIZE,
        sort: String? = null
    ): ApiResult<PageResponse<UserProfile>>

    suspend fun getUserById(userId: String): ApiResult<UserProfile>

    suspend fun createUser(request: CreateUserRequest): ApiResult<CreateUserResponse>

    suspend fun updateUser(
        userId: String,
        request: UpdateUserRequest
    ): ApiResult<UserProfile>

    suspend fun resetPassword(userId: String): ApiResult<ResetPasswordResponse>

    companion object {
        const val DEFAULT_PAGE_SIZE = DEFAULT_API_PAGE_SIZE
    }
}

class DefaultUsersRepository(
    private val api: UsersApi
) : UsersRepository {

    override suspend fun listUsers(
        isActive: Boolean?,
        role: UserRole?,
        search: String?,
        page: Int,
        size: Int,
        sort: String?
    ): ApiResult<PageResponse<UserProfile>> = api.listUsers(
        isActive = isActive,
        role = role,
        search = search,
        page = page,
        size = size,
        sort = sort
    )

    override suspend fun getUserById(userId: String): ApiResult<UserProfile> =
        api.getUserById(userId)

    override suspend fun createUser(request: CreateUserRequest): ApiResult<CreateUserResponse> =
        api.createUser(request)

    override suspend fun updateUser(
        userId: String,
        request: UpdateUserRequest
    ): ApiResult<UserProfile> = api.updateUser(userId, request)

    override suspend fun resetPassword(userId: String): ApiResult<ResetPasswordResponse> =
        api.resetPassword(userId)
}

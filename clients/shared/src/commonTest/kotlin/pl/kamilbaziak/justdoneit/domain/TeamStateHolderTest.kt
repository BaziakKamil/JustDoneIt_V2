/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import pl.kamilbaziak.justdoneit.data.UsersRepository
import pl.kamilbaziak.justdoneit.model.CreateUserRequest
import pl.kamilbaziak.justdoneit.model.CreateUserResponse
import pl.kamilbaziak.justdoneit.model.PageResponse
import pl.kamilbaziak.justdoneit.model.ResetPasswordResponse
import pl.kamilbaziak.justdoneit.model.UpdateUserRequest
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiErrorCodes
import pl.kamilbaziak.justdoneit.network.ApiResult

private class FakeUsersRepository : UsersRepository {
    var listCalls = 0
    var lastIsActive: Boolean? = null
    var lastRole: UserRole? = null
    var lastSearch: String? = null
    var lastPage: Int = -1
    var nextListResult: ApiResult<PageResponse<UserProfile>> = ApiResult.Success(
        PageResponse(emptyList(), 0, 20, 0, 0)
    )
    var nextCreateResult: ApiResult<CreateUserResponse>? = null
    var nextUpdateResult: ApiResult<UserProfile>? = null
    var nextResetResult: ApiResult<ResetPasswordResponse>? = null

    override suspend fun listUsers(
        isActive: Boolean?,
        role: UserRole?,
        search: String?,
        page: Int,
        size: Int,
        sort: String?
    ): ApiResult<PageResponse<UserProfile>> {
        listCalls += 1
        lastIsActive = isActive
        lastRole = role
        lastSearch = search
        lastPage = page
        return nextListResult
    }

    override suspend fun getUserById(userId: String): ApiResult<UserProfile> =
        error("Unused in TeamStateHolderTest")

    override suspend fun createUser(request: CreateUserRequest): ApiResult<CreateUserResponse> =
        nextCreateResult ?: error("nextCreateResult not set")

    override suspend fun updateUser(userId: String, request: UpdateUserRequest): ApiResult<UserProfile> =
        nextUpdateResult ?: error("nextUpdateResult not set")

    override suspend fun resetPassword(userId: String): ApiResult<ResetPasswordResponse> =
        nextResetResult ?: error("nextResetResult not set")
}

class TeamStateHolderTest {

    private val admin = UserProfile(
        id = "u-admin",
        username = "k.baziak",
        fullName = "Kamil Baziak",
        email = "kamil@justdoneit.pl",
        phone = "+48600100100",
        specialization = "Owner",
        role = UserRole.ADMIN,
        mustChangePassword = false,
        isActive = true
    )

    private val supervisor = UserProfile(
        id = "u-sup",
        username = "m.kowalski",
        fullName = "Marek Kowalski",
        specialization = "Brygadzista",
        role = UserRole.SUPERVISOR,
        mustChangePassword = false,
        isActive = true
    )

    private val worker = UserProfile(
        id = "u-worker",
        username = "t.nowak",
        fullName = "Tomasz Nowak",
        specialization = "Glazurnik",
        role = UserRole.WORKER,
        mustChangePassword = false,
        isActive = true
    )

    @Test
    fun workerRefreshIssuesZeroNetworkCalls() = runTest {
        val repo = FakeUsersRepository()
        val holder = TeamStateHolder(
            usersRepository = repo,
            currentUserProvider = { worker }
        )

        val result = holder.refresh()
        assertIs<ApiResult.Success<Unit>>(result)
        assertEquals(0, repo.listCalls)
        assertTrue(holder.state.value.items.isEmpty())
        assertFalse(holder.state.value.permissions.canViewTeam)
    }

    @Test
    fun supervisorForcesActiveFilterAndLoadsOnlySelfAsEligibleSupervisor() = runTest {
        val repo = FakeUsersRepository().apply {
            nextListResult = ApiResult.Success(
                PageResponse(listOf(supervisor, worker), 0, 20, 2, 1)
            )
        }
        val holder = TeamStateHolder(
            usersRepository = repo,
            currentUserProvider = { supervisor }
        )

        assertIs<ApiResult.Success<Unit>>(holder.setActiveFilter(false))
        assertEquals(true, repo.lastIsActive)
        assertEquals(true, holder.state.value.activeFilter)

        val eligible = holder.loadEligibleSupervisors()
        assertIs<ApiResult.Success<List<UserProfile>>>(eligible)
        assertEquals(listOf(supervisor), eligible.data)
        assertEquals(1, repo.listCalls) // no extra HTTP call for supervisor
    }

    @Test
    fun adminFiltersPaginatesCreatesUpdatesResetsAndResetsState() = runTest {
        val repo = FakeUsersRepository().apply {
            nextListResult = ApiResult.Success(
                PageResponse(listOf(admin, worker), 0, 2, 3, 2)
            )
        }
        var passwordChangeSignals = 0L
        val holder = TeamStateHolder(
            usersRepository = repo,
            currentUserProvider = { admin },
            sessionGenerationProvider = { 7L },
            onPasswordChangeRequired = { passwordChangeSignals = it },
            pageSize = 2
        )

        assertIs<ApiResult.Success<Unit>>(holder.refresh())
        assertEquals(2, holder.state.value.items.size)
        assertTrue(holder.state.value.hasMore)

        // Load next page deduplicating admin
        repo.nextListResult = ApiResult.Success(
            PageResponse(listOf(admin, supervisor), 1, 2, 3, 2)
        )
        assertIs<ApiResult.Success<Unit>>(holder.loadNextPage())
        assertEquals(listOf("u-admin", "u-worker", "u-sup"), holder.state.value.items.map { it.id })
        assertFalse(holder.state.value.hasMore)

        // Load eligible supervisors queries ADMIN and SUPERVISOR roles with pagination
        val pageResponses = mutableListOf(
            PageResponse(listOf(admin), 0, 100, 2, 2),
            PageResponse(listOf(admin.copy(id = "u-admin-2", fullName = "Anna Admin")), 1, 100, 2, 2),
            PageResponse(listOf(supervisor), 0, 100, 1, 1)
        )
        var pageIdx = 0
        val paginatedRepo = object : UsersRepository by repo {
            override suspend fun listUsers(
                isActive: Boolean?,
                role: UserRole?,
                search: String?,
                page: Int,
                size: Int,
                sort: String?
            ): ApiResult<PageResponse<UserProfile>> = ApiResult.Success(pageResponses[pageIdx++])
        }
        val paginatedHolder = TeamStateHolder(paginatedRepo, currentUserProvider = { admin })
        val supervisors = paginatedHolder.loadEligibleSupervisors()
        assertIs<ApiResult.Success<List<UserProfile>>>(supervisors)
        assertEquals(listOf("u-admin-2", "u-admin", "u-sup"), supervisors.data.map { it.id })

        // Create user refreshes list
        repo.nextCreateResult = ApiResult.Success(
            CreateUserResponse(user = worker.copy(id = "u-new"), temporaryPassword = "TempPass123!")
        )
        repo.nextListResult = ApiResult.Success(
            PageResponse(listOf(admin, worker, worker.copy(id = "u-new")), 0, 2, 3, 2)
        )
        assertIs<ApiResult.Success<CreateUserResponse>>(
            holder.createUser(
                CreateUserRequest(
                    username = "p.zielinski",
                    fullName = "Piotr Zieliński",
                    specialization = "Elektryk",
                    role = UserRole.WORKER
                )
            )
        )

        // Filter active=true then deactivate worker -> removed from list
        assertIs<ApiResult.Success<Unit>>(holder.setActiveFilter(true))
        repo.nextUpdateResult = ApiResult.Success(worker.copy(isActive = false))
        repo.nextListResult = ApiResult.Success(PageResponse(listOf(worker), 0, 2, 1, 1))
        holder.refresh()
        assertIs<ApiResult.Success<UserProfile>>(
            holder.updateUser(worker.id, UpdateUserRequest(isActive = false))
        )
        assertTrue(holder.state.value.items.isEmpty())

        // Reset password marks mustChangePassword = true
        repo.nextListResult = ApiResult.Success(PageResponse(listOf(worker), 0, 2, 1, 1))
        holder.refresh()
        repo.nextResetResult = ApiResult.Success(ResetPasswordResponse(worker.id, "NewTemp1234!"))
        assertIs<ApiResult.Success<ResetPasswordResponse>>(holder.resetPassword(worker.id))
        assertTrue(holder.state.value.items.first().mustChangePassword)

        // Global PASSWORD_CHANGE_REQUIRED triggers callback with requestGeneration
        repo.nextListResult = ApiResult.Failure(
            ApiError.Http(
                statusCode = 403,
                code = ApiErrorCodes.PASSWORD_CHANGE_REQUIRED,
                title = "Forbidden",
                detail = "Change password"
            )
        )
        assertIs<ApiResult.Failure>(holder.refresh())
        assertEquals(7L, passwordChangeSignals)

        // Reset clears items and applied query
        holder.reset()
        assertTrue(holder.state.value.items.isEmpty())
        assertNull(holder.state.value.error)
    }

    @Test
    fun domainGuardsBlockUnauthorizedMutationsAndSelfProtectionWithZeroNetworkCalls() = runTest {
        val repo = FakeUsersRepository()
        val supervisorHolder = TeamStateHolder(repo, currentUserProvider = { supervisor })

        val createFailure = supervisorHolder.createUser(
            CreateUserRequest("j.nowak", "Jan Nowak", specialization = "Hydraulik", role = UserRole.WORKER)
        )
        assertIs<ApiResult.Failure>(createFailure)
        assertEquals(ApiErrorCodes.FORBIDDEN, (createFailure.error as ApiError.Http).code)

        val updateFailure = supervisorHolder.updateUser(worker.id, UpdateUserRequest(isActive = false))
        assertIs<ApiResult.Failure>(updateFailure)
        assertEquals(ApiErrorCodes.FORBIDDEN, (updateFailure.error as ApiError.Http).code)

        val resetFailure = supervisorHolder.resetPassword(worker.id)
        assertIs<ApiResult.Failure>(resetFailure)
        assertEquals(ApiErrorCodes.FORBIDDEN, (resetFailure.error as ApiError.Http).code)

        // Admin self-protection in domain layer
        val adminHolder = TeamStateHolder(repo, currentUserProvider = { admin })
        val selfDeactivate = adminHolder.updateUser(admin.id, UpdateUserRequest(isActive = false))
        assertIs<ApiResult.Failure>(selfDeactivate)
        assertEquals(ApiErrorCodes.CANNOT_DEACTIVATE_SELF, (selfDeactivate.error as ApiError.Http).code)

        val selfRoleChange = adminHolder.updateUser(admin.id, UpdateUserRequest(role = UserRole.WORKER))
        assertIs<ApiResult.Failure>(selfRoleChange)
        assertEquals(ApiErrorCodes.CANNOT_CHANGE_OWN_ROLE, (selfRoleChange.error as ApiError.Http).code)
    }

    @Test
    fun loadActiveTeamMembersGatesWorkerAndAbortsWhenSessionGenerationChanges() = runTest {
        val repo = FakeUsersRepository()
        val workerHolder = TeamStateHolder(repo, currentUserProvider = { worker })
        val workerResult = workerHolder.loadActiveTeamMembers()
        assertIs<ApiResult.Success<List<UserProfile>>>(workerResult)
        assertTrue(workerResult.data.isEmpty())
        assertEquals(0, repo.listCalls)

        var generation = 1L
        var calls = 0
        val changingSessionRepo = object : UsersRepository by repo {
            override suspend fun listUsers(
                isActive: Boolean?,
                role: UserRole?,
                search: String?,
                page: Int,
                size: Int,
                sort: String?
            ): ApiResult<PageResponse<UserProfile>> {
                calls += 1
                generation = 2L // simulate logout/account switch during page 0
                return ApiResult.Success(PageResponse(listOf(worker), page = 0, size = 100, totalElements = 2, totalPages = 2))
            }
        }
        val adminHolder = TeamStateHolder(
            usersRepository = changingSessionRepo,
            currentUserProvider = { admin },
            sessionGenerationProvider = { generation }
        )
        val result = adminHolder.loadActiveTeamMembers()
        assertIs<ApiResult.Success<List<UserProfile>>>(result)
        assertTrue(result.data.isEmpty())
        assertEquals(1, calls)
    }
}

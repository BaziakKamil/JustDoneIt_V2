package pl.kamilbaziak.justdoneit.domain

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.plusAssign
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import pl.kamilbaziak.justdoneit.data.UsersRepository
import pl.kamilbaziak.justdoneit.model.CreateUserRequest
import pl.kamilbaziak.justdoneit.model.CreateUserResponse
import pl.kamilbaziak.justdoneit.model.ResetPasswordResponse
import pl.kamilbaziak.justdoneit.model.UpdateUserRequest
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiErrorCodes
import pl.kamilbaziak.justdoneit.network.ApiResult

data class TeamUiState(
    val roleFilter: UserRole? = null,
    val activeFilter: Boolean? = null,
    val searchQuery: String = "",
    val items: List<UserProfile> = emptyList(),
    val page: Int = 0,
    val totalElements: Long = 0L,
    val totalPages: Int = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isMutating: Boolean = false,
    val error: ApiError? = null,
    val actionError: ApiError? = null,
    val permissions: RolePermissions = RolePermissions(),
    val currentUserId: String? = null
) {
    val hasMore: Boolean
        get() = page + 1 < totalPages
}

private data class AppliedTeamQuery(
    val isActive: Boolean?,
    val role: UserRole?,
    val search: String?
)

@OptIn(ExperimentalAtomicApi::class)
class TeamStateHolder(
    private val usersRepository: UsersRepository,
    private val currentUserProvider: () -> UserProfile? = { null },
    private val sessionGenerationProvider: () -> Long = { 0L },
    private val onPasswordChangeRequired: (Long) -> Unit = {},
    private val pageSize: Int = UsersRepository.DEFAULT_PAGE_SIZE
) {
    private val initialUser = currentUserProvider()
    private val _state = MutableStateFlow(
        TeamUiState(
            permissions = RolePermissions.evaluate(initialUser),
            currentUserId = initialUser?.id
        )
    )
    val state: StateFlow<TeamUiState> = _state.asStateFlow()

    private val loadSequence = AtomicLong(0L)
    private val activeMutations = AtomicInt(0)
    private var appliedQuery: AppliedTeamQuery? = null

    fun syncPermissions() {
        val currentUser = currentUserProvider()
        val permissions = RolePermissions.evaluate(currentUser)
        _state.update { current ->
            current.copy(
                permissions = permissions,
                currentUserId = currentUser?.id,
                activeFilter = if (!permissions.canManageTeam && current.activeFilter == false) {
                    true
                } else {
                    current.activeFilter
                }
            )
        }
    }

    suspend fun setRoleFilter(role: UserRole?): ApiResult<Unit> {
        clearItemsForFilterChange { it.copy(roleFilter = role) }
        return refresh()
    }

    suspend fun setActiveFilter(isActive: Boolean?): ApiResult<Unit> {
        val permissions = RolePermissions.evaluate(currentUserProvider())
        val effectiveFilter = if (!permissions.canManageTeam) true else isActive
        clearItemsForFilterChange { it.copy(activeFilter = effectiveFilter) }
        return refresh()
    }

    fun updateSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    suspend fun refresh(): ApiResult<Unit> {
        val currentUser = currentUserProvider()
        val permissions = RolePermissions.evaluate(currentUser)
        if (!permissions.canViewTeam) {
            loadSequence += 1L
            appliedQuery = null
            _state.value = TeamUiState(
                permissions = permissions,
                currentUserId = currentUser?.id
            )
            return ApiResult.Success(Unit)
        }

        val sequence = loadSequence.addAndFetch(1L)
        val requestGeneration = sessionGenerationProvider()
        val snapshot = _state.value
        val effectiveActiveFilter = if (!permissions.canManageTeam) true else snapshot.activeFilter
        val query = AppliedTeamQuery(
            isActive = effectiveActiveFilter,
            role = snapshot.roleFilter,
            search = snapshot.searchQuery.trim().takeIf { it.isNotEmpty() }
        )

        _state.update {
            it.copy(
                activeFilter = effectiveActiveFilter,
                isLoading = true,
                isLoadingMore = false,
                error = null,
                permissions = permissions,
                currentUserId = currentUser?.id
            )
        }

        val result = try {
            usersRepository.listUsers(
                isActive = query.isActive,
                role = query.role,
                search = query.search,
                page = 0,
                size = pageSize,
                sort = DEFAULT_SORT
            )
        } catch (e: CancellationException) {
            if (sequence == loadSequence.load()) {
                _state.update { it.copy(isLoading = false) }
            }
            throw e
        }

        if (sequence != loadSequence.load()) {
            return ApiResult.Success(Unit)
        }

        return when (result) {
            is ApiResult.Success -> {
                val pageData = result.data
                appliedQuery = query
                _state.update {
                    it.copy(
                        items = pageData.content,
                        page = pageData.page,
                        totalElements = pageData.totalElements,
                        totalPages = pageData.totalPages,
                        isLoading = false,
                        error = null,
                        permissions = RolePermissions.evaluate(currentUserProvider()),
                        currentUserId = currentUserProvider()?.id
                    )
                }
                ApiResult.Success(Unit)
            }
            is ApiResult.Failure -> {
                result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
                _state.update { it.copy(isLoading = false, error = result.error) }
                result
            }
        }
    }

    suspend fun loadNextPage(): ApiResult<Unit> {
        val currentUser = currentUserProvider()
        val permissions = RolePermissions.evaluate(currentUser)
        if (!permissions.canViewTeam) {
            return ApiResult.Success(Unit)
        }

        val activeQuery = appliedQuery ?: return ApiResult.Success(Unit)
        val sequence = loadSequence.load()
        var nextPage = -1
        _state.update { current ->
            if (current.isLoading || current.isLoadingMore || !current.hasMore) {
                nextPage = -1
                current
            } else {
                nextPage = current.page + 1
                current.copy(isLoadingMore = true, actionError = null)
            }
        }
        if (nextPage < 0) {
            return ApiResult.Success(Unit)
        }

        val requestGeneration = sessionGenerationProvider()
        val result = try {
            usersRepository.listUsers(
                isActive = activeQuery.isActive,
                role = activeQuery.role,
                search = activeQuery.search,
                page = nextPage,
                size = pageSize,
                sort = DEFAULT_SORT
            )
        } catch (e: CancellationException) {
            if (sequence == loadSequence.load()) {
                _state.update { it.copy(isLoadingMore = false) }
            }
            throw e
        }

        if (sequence != loadSequence.load()) {
            return ApiResult.Success(Unit)
        }

        return when (result) {
            is ApiResult.Success -> {
                val pageData = result.data
                _state.update { current ->
                    val existingIds = current.items.mapTo(HashSet()) { it.id }
                    val merged = current.items + pageData.content.filter { it.id !in existingIds }
                    current.copy(
                        items = merged,
                        page = pageData.page,
                        totalElements = pageData.totalElements,
                        totalPages = pageData.totalPages,
                        isLoadingMore = false,
                        actionError = null
                    )
                }
                ApiResult.Success(Unit)
            }
            is ApiResult.Failure -> {
                result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
                _state.update { it.copy(isLoadingMore = false, actionError = result.error) }
                result
            }
        }
    }

    /**
     * Loads all active team members visible to managers (`ADMIN` / `SUPERVISOR`).
     * Returns an empty list without issuing network requests for `WORKER` or unauthenticated users.
     */
    suspend fun loadActiveTeamMembers(): ApiResult<List<UserProfile>> {
        if (!RolePermissions.evaluate(currentUserProvider()).canViewTeam) {
            return ApiResult.Success(emptyList())
        }
        val requestGeneration = sessionGenerationProvider()
        val collected = mutableListOf<UserProfile>()
        var page = 0
        do {
            if (requestGeneration != sessionGenerationProvider()) {
                return ApiResult.Success(emptyList())
            }
            val result = usersRepository.listUsers(
                isActive = true,
                page = page,
                size = MAX_PAGE_SIZE,
                sort = DEFAULT_SORT
            )
            when (result) {
                is ApiResult.Success -> {
                    collected += result.data.content.filter { it.isActive }
                    val hasMore = page + 1 < result.data.totalPages
                    page += 1
                    if (!hasMore || page >= MAX_TEAM_PAGES) break
                }
                is ApiResult.Failure -> {
                    result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
                    return result
                }
            }
        } while (true)
        if (requestGeneration != sessionGenerationProvider()) {
            return ApiResult.Success(emptyList())
        }
        return ApiResult.Success(
            collected
                .distinctBy { it.id }
                .sortedBy { it.fullName.lowercase() }
        )
    }

    /**
     * Loads active users eligible to supervise a project.
     * - `SUPERVISOR`: returns only themselves without issuing an unnecessary network call.
     * - `ADMIN`: fetches active users and filters to `ADMIN` / `SUPERVISOR` sorted by full name.
     * - `WORKER` / unauthenticated / `mustChangePassword`: returns an empty list.
     */
    suspend fun loadEligibleSupervisors(): ApiResult<List<UserProfile>> {
        val currentUser = currentUserProvider()
        if (currentUser == null || !currentUser.isActive || currentUser.mustChangePassword) {
            return ApiResult.Success(emptyList())
        }
        if (currentUser.role == UserRole.SUPERVISOR) {
            return ApiResult.Success(listOf(currentUser))
        }
        if (currentUser.role != UserRole.ADMIN) {
            return ApiResult.Success(emptyList())
        }

        val requestGeneration = sessionGenerationProvider()
        val adminResult = fetchAllActiveByRole(UserRole.ADMIN, requestGeneration)
        if (adminResult is ApiResult.Failure) return adminResult
        val supervisorResult = fetchAllActiveByRole(UserRole.SUPERVISOR, requestGeneration)
        if (supervisorResult is ApiResult.Failure) return supervisorResult

        val combined = ((adminResult as ApiResult.Success).data + (supervisorResult as ApiResult.Success).data)
            .distinctBy { it.id }
            .sortedBy { it.fullName.lowercase() }
        return ApiResult.Success(combined)
    }

    private suspend fun fetchAllActiveByRole(
        role: UserRole,
        requestGeneration: Long
    ): ApiResult<List<UserProfile>> {
        val collected = mutableListOf<UserProfile>()
        var page = 0
        do {
            if (requestGeneration != sessionGenerationProvider()) {
                return ApiResult.Success(emptyList())
            }
            val result = usersRepository.listUsers(
                isActive = true,
                role = role,
                page = page,
                size = MAX_PAGE_SIZE,
                sort = DEFAULT_SORT
            )
            when (result) {
                is ApiResult.Success -> {
                    collected += result.data.content.filter { it.isActive && it.role == role }
                    val hasMore = page + 1 < result.data.totalPages
                    page += 1
                    if (!hasMore || page >= MAX_SUPERVISOR_PAGES) break
                }
                is ApiResult.Failure -> {
                    result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
                    return result
                }
            }
        } while (true)
        if (requestGeneration != sessionGenerationProvider()) {
            return ApiResult.Success(emptyList())
        }
        return ApiResult.Success(collected)
    }

    suspend fun createUser(request: CreateUserRequest): ApiResult<CreateUserResponse> {
        if (!RolePermissions.evaluate(currentUserProvider()).canManageTeam) {
            return forbiddenFailure("Only administrators can create users")
        }
        val sequence = loadSequence.load()
        val requestGeneration = sessionGenerationProvider()
        activeMutations += 1
        _state.update { it.copy(isMutating = true, actionError = null) }

        val result = try {
            usersRepository.createUser(request)
        } catch (e: CancellationException) {
            val remaining = activeMutations.addAndFetch(-1).coerceAtLeast(0)
            _state.update { it.copy(isMutating = remaining > 0) }
            throw e
        }

        val remaining = activeMutations.addAndFetch(-1).coerceAtLeast(0)
        val sameSequence = sequence == loadSequence.load()
        if (!sameSequence) {
            _state.update { it.copy(isMutating = remaining > 0) }
            return result
        }

        return when (result) {
            is ApiResult.Success -> {
                _state.update { it.copy(isMutating = remaining > 0, actionError = null) }
                refresh()
                result
            }
            is ApiResult.Failure -> {
                result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
                _state.update { it.copy(isMutating = remaining > 0, actionError = result.error) }
                result
            }
        }
    }

    suspend fun updateUser(
        userId: String,
        request: UpdateUserRequest
    ): ApiResult<UserProfile> {
        val currentUser = currentUserProvider()
        if (!RolePermissions.evaluate(currentUser).canManageTeam) {
            return forbiddenFailure("Only administrators can update users")
        }
        if (currentUser != null && userId == currentUser.id) {
            if (request.isActive == false) {
                return ApiResult.Failure(
                    ApiError.Http(
                        statusCode = HTTP_CONFLICT,
                        code = ApiErrorCodes.CANNOT_DEACTIVATE_SELF,
                        title = "Conflict",
                        detail = "Cannot deactivate your own account"
                    )
                )
            }
            if (request.role != null && request.role != currentUser.role) {
                return ApiResult.Failure(
                    ApiError.Http(
                        statusCode = HTTP_CONFLICT,
                        code = ApiErrorCodes.CANNOT_CHANGE_OWN_ROLE,
                        title = "Conflict",
                        detail = "Cannot change your own role"
                    )
                )
            }
        }
        val sequence = loadSequence.load()
        val requestGeneration = sessionGenerationProvider()
        activeMutations += 1
        _state.update { it.copy(isMutating = true, actionError = null) }

        val result = try {
            usersRepository.updateUser(userId, request)
        } catch (e: CancellationException) {
            val remaining = activeMutations.addAndFetch(-1).coerceAtLeast(0)
            _state.update { it.copy(isMutating = remaining > 0) }
            throw e
        }

        val remaining = activeMutations.addAndFetch(-1).coerceAtLeast(0)
        val sameSequence = sequence == loadSequence.load()
        if (!sameSequence) {
            _state.update { it.copy(isMutating = remaining > 0) }
            return result
        }

        return when (result) {
            is ApiResult.Success -> {
                val updated = result.data
                _state.update { current ->
                    val matchesRole = current.roleFilter == null || updated.role == current.roleFilter
                    val matchesActive = current.activeFilter == null || updated.isActive == current.activeFilter
                    val nextItems = if (matchesRole && matchesActive) {
                        current.items.map { item -> if (item.id == updated.id) updated else item }
                    } else {
                        current.items.filterNot { it.id == updated.id }
                    }
                    val removed = nextItems.size < current.items.size
                    current.copy(
                        items = nextItems,
                        totalElements = if (removed) (current.totalElements - 1L).coerceAtLeast(0L) else current.totalElements,
                        isMutating = remaining > 0,
                        actionError = null
                    )
                }
                result
            }
            is ApiResult.Failure -> {
                result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
                _state.update { it.copy(isMutating = remaining > 0, actionError = result.error) }
                result
            }
        }
    }

    suspend fun resetPassword(userId: String): ApiResult<ResetPasswordResponse> {
        if (!RolePermissions.evaluate(currentUserProvider()).canManageTeam) {
            return forbiddenFailure("Only administrators can reset user passwords")
        }
        val sequence = loadSequence.load()
        val requestGeneration = sessionGenerationProvider()
        activeMutations += 1
        _state.update { it.copy(isMutating = true, actionError = null) }

        val result = try {
            usersRepository.resetPassword(userId)
        } catch (e: CancellationException) {
            val remaining = activeMutations.addAndFetch(-1).coerceAtLeast(0)
            _state.update { it.copy(isMutating = remaining > 0) }
            throw e
        }

        val remaining = activeMutations.addAndFetch(-1).coerceAtLeast(0)
        if (sequence != loadSequence.load()) {
            _state.update { it.copy(isMutating = remaining > 0) }
            return result
        }

        return when (result) {
            is ApiResult.Success -> {
                _state.update { current ->
                    current.copy(
                        items = current.items.map { item ->
                            if (item.id == userId) item.copy(mustChangePassword = true) else item
                        },
                        isMutating = remaining > 0,
                        actionError = null
                    )
                }
                result
            }
            is ApiResult.Failure -> {
                result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
                _state.update { it.copy(isMutating = remaining > 0, actionError = result.error) }
                result
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(error = null, actionError = null) }
    }

    fun reset() {
        loadSequence += 1L
        appliedQuery = null
        val currentUser = currentUserProvider()
        _state.value = TeamUiState(
            permissions = RolePermissions.evaluate(currentUser),
            currentUserId = currentUser?.id
        )
    }

    private fun clearItemsForFilterChange(
        transform: (TeamUiState) -> TeamUiState
    ) {
        appliedQuery = null
        val currentUser = currentUserProvider()
        _state.update { current ->
            transform(current).copy(
                items = emptyList(),
                page = 0,
                totalElements = 0L,
                totalPages = 0,
                isLoadingMore = false,
                error = null,
                permissions = RolePermissions.evaluate(currentUser),
                currentUserId = currentUser?.id
            )
        }
    }

    private fun forbiddenFailure(detail: String): ApiResult.Failure = ApiResult.Failure(
        ApiError.Http(
            statusCode = HTTP_FORBIDDEN,
            code = ApiErrorCodes.FORBIDDEN,
            title = "Forbidden",
            detail = detail
        )
    )

    companion object {
        const val DEFAULT_SORT = "fullName,asc"
        private const val MAX_PAGE_SIZE = 100
        private const val MAX_SUPERVISOR_PAGES = 10
        private const val MAX_TEAM_PAGES = 10
    }
}

package pl.kamilbaziak.justdoneit.domain

import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.plusAssign
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import pl.kamilbaziak.justdoneit.data.ProjectsRepository
import pl.kamilbaziak.justdoneit.model.CreateProjectRequest
import pl.kamilbaziak.justdoneit.model.ProjectDetails
import pl.kamilbaziak.justdoneit.model.ProjectSummary
import pl.kamilbaziak.justdoneit.model.ProjectView
import pl.kamilbaziak.justdoneit.model.StageAssignment
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiErrorCodes
import pl.kamilbaziak.justdoneit.network.ApiResult

data class ProjectsListUiState(
    val selectedView: ProjectView = ProjectView.ACTIVE,
    val assignedToMeOnly: Boolean = false,
    val supervisorId: String? = null,
    val searchQuery: String = "",
    val sort: String? = null,
    val items: List<ProjectSummary> = emptyList(),
    val page: Int = 0,
    val totalElements: Long = 0L,
    val totalPages: Int = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isCreatingProject: Boolean = false,
    val claimingProjectId: String? = null,
    val error: ApiError? = null,
    val actionError: ApiError? = null,
    val permissions: RolePermissions = RolePermissions()
) {
    val hasMore: Boolean
        get() = page + 1 < totalPages
}

private data class AppliedProjectsQuery(
    val view: ProjectView,
    val assignedToMe: Boolean?,
    val supervisorId: String?,
    val search: String?,
    val sort: String?
)

@OptIn(ExperimentalAtomicApi::class)
class ProjectsListStateHolder(
    private val projectsRepository: ProjectsRepository,
    private val currentUserProvider: () -> UserProfile? = { null },
    private val sessionGenerationProvider: () -> Long = { 0L },
    private val onPasswordChangeRequired: (Long) -> Unit = {},
    private val pageSize: Int = ProjectsRepository.DEFAULT_PAGE_SIZE
) {
    private val _state = MutableStateFlow(
        ProjectsListUiState(permissions = RolePermissions.evaluate(currentUserProvider()))
    )
    val state: StateFlow<ProjectsListUiState> = _state.asStateFlow()

    private val loadSequence = AtomicLong(0L)
    private var appliedQuery: AppliedProjectsQuery? = null

    fun syncPermissions() {
        _state.update { it.copy(permissions = RolePermissions.evaluate(currentUserProvider())) }
    }

    suspend fun selectView(view: ProjectView): ApiResult<Unit> {
        clearItemsForFilterChange { it.copy(selectedView = view) }
        return refresh()
    }

    suspend fun setAssignedToMeOnly(enabled: Boolean): ApiResult<Unit> {
        clearItemsForFilterChange { it.copy(assignedToMeOnly = enabled) }
        return refresh()
    }

    suspend fun setSupervisorId(supervisorId: String?): ApiResult<Unit> {
        val normalized = supervisorId?.trim()?.takeIf { it.isNotEmpty() }
        clearItemsForFilterChange { it.copy(supervisorId = normalized) }
        return refresh()
    }

    suspend fun setSort(sort: String?): ApiResult<Unit> {
        val normalized = sort?.trim()?.takeIf { it.isNotEmpty() }
        clearItemsForFilterChange { it.copy(sort = normalized) }
        return refresh()
    }

    fun updateSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    suspend fun refresh(): ApiResult<Unit> {
        val sequence = loadSequence.addAndFetch(1L)
        val requestGeneration = sessionGenerationProvider()
        val snapshot = _state.value
        val query = AppliedProjectsQuery(
            view = snapshot.selectedView,
            assignedToMe = snapshot.assignedToMeOnly.takeIf { it },
            supervisorId = snapshot.supervisorId,
            search = snapshot.searchQuery.trim().takeIf { it.isNotEmpty() },
            sort = snapshot.sort
        )

        _state.update {
            it.copy(
                isLoading = true,
                isLoadingMore = false,
                error = null,
                permissions = RolePermissions.evaluate(currentUserProvider())
            )
        }

        val result = try {
            projectsRepository.listProjects(
                view = query.view,
                assignedToMe = query.assignedToMe,
                supervisorId = query.supervisorId,
                search = query.search,
                page = 0,
                size = pageSize,
                sort = query.sort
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
                        permissions = RolePermissions.evaluate(currentUserProvider())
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
            projectsRepository.listProjects(
                view = activeQuery.view,
                assignedToMe = activeQuery.assignedToMe,
                supervisorId = activeQuery.supervisorId,
                search = activeQuery.search,
                page = nextPage,
                size = pageSize,
                sort = activeQuery.sort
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

    suspend fun createProject(request: CreateProjectRequest): ApiResult<ProjectDetails> {
        var claimed = false
        _state.update { current ->
            if (current.isCreatingProject) {
                claimed = false
                current
            } else {
                claimed = true
                current.copy(isCreatingProject = true, actionError = null)
            }
        }
        if (!claimed) {
            return ApiResult.Failure(ApiError.Unexpected("Project creation already in progress"))
        }

        val sequence = loadSequence.load()
        val requestGeneration = sessionGenerationProvider()
        val result = try {
            projectsRepository.createProject(request)
        } catch (e: CancellationException) {
            _state.update { it.copy(isCreatingProject = false) }
            throw e
        }

        return when (result) {
            is ApiResult.Success -> {
                _state.update { it.copy(isCreatingProject = false, actionError = null) }
                if (sequence == loadSequence.load()) {
                    refresh()
                }
                result
            }
            is ApiResult.Failure -> {
                result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
                _state.update { current ->
                    current.copy(
                        isCreatingProject = false,
                        actionError = if (sequence == loadSequence.load()) result.error else current.actionError
                    )
                }
                result
            }
        }
    }

    /**
     * Claims a `POOL` project's main stage directly from the list card (`DESIGN.md` `AND-02`/`IOS-02`).
     * Automatically refreshes the list both on success and on `409 STAGE_ALREADY_CLAIMED` /
     * `409 PROJECT_NOT_IN_POOL` so stale pool cards disappear immediately.
     */
    suspend fun claimProjectFromPool(
        projectId: String,
        stageId: String
    ): ApiResult<StageAssignment> {
        var claimed = false
        _state.update { current ->
            if (current.claimingProjectId != null) {
                claimed = false
                current
            } else {
                claimed = true
                current.copy(claimingProjectId = projectId, actionError = null)
            }
        }
        if (!claimed) {
            return ApiResult.Failure(ApiError.Unexpected("Pool claim already in progress"))
        }

        val sequence = loadSequence.load()
        val requestGeneration = sessionGenerationProvider()
        val result = try {
            projectsRepository.claimStage(projectId, stageId)
        } catch (e: CancellationException) {
            _state.update { current ->
                current.copy(
                    claimingProjectId = if (current.claimingProjectId == projectId) null else current.claimingProjectId
                )
            }
            throw e
        }

        return when (result) {
            is ApiResult.Success -> {
                _state.update { current ->
                    current.copy(
                        claimingProjectId = if (current.claimingProjectId == projectId) null else current.claimingProjectId,
                        actionError = null
                    )
                }
                if (sequence == loadSequence.load()) {
                    refresh()
                }
                result
            }
            is ApiResult.Failure -> {
                result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
                val sameSequence = sequence == loadSequence.load()
                _state.update { current ->
                    current.copy(
                        claimingProjectId = if (current.claimingProjectId == projectId) null else current.claimingProjectId,
                        actionError = if (sameSequence) result.error else current.actionError
                    )
                }
                val isPoolRace = result.error is ApiError.Http &&
                    (result.error.code == ApiErrorCodes.STAGE_ALREADY_CLAIMED ||
                        result.error.code == ApiErrorCodes.PROJECT_NOT_IN_POOL)
                if (isPoolRace && sameSequence) {
                    refresh()
                }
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
        _state.value = ProjectsListUiState(
            permissions = RolePermissions.evaluate(currentUserProvider())
        )
    }

    private fun clearItemsForFilterChange(
        transform: (ProjectsListUiState) -> ProjectsListUiState
    ) {
        appliedQuery = null
        _state.update { current ->
            transform(current).copy(
                items = emptyList(),
                page = 0,
                totalElements = 0L,
                totalPages = 0,
                isLoadingMore = false,
                error = null,
                permissions = RolePermissions.evaluate(currentUserProvider())
            )
        }
    }
}

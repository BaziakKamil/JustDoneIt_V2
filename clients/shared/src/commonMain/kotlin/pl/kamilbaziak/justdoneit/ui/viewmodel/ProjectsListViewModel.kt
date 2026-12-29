/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.snackbar_project_created_named
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.kamilbaziak.justdoneit.domain.ProjectsListStateHolder
import pl.kamilbaziak.justdoneit.domain.ProjectsListUiState
import pl.kamilbaziak.justdoneit.domain.TeamStateHolder
import pl.kamilbaziak.justdoneit.model.CreateProjectRequest
import pl.kamilbaziak.justdoneit.model.ProjectSummary
import pl.kamilbaziak.justdoneit.model.ProjectView
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.ui.common.UiText
import pl.kamilbaziak.justdoneit.ui.common.toUiText
import pl.kamilbaziak.justdoneit.ui.common.validateProjectForm
import pl.kamilbaziak.justdoneit.ui.platform.SnackbarTone

class ProjectsListViewModel(
    private val stateHolder: ProjectsListStateHolder,
    private val teamStateHolder: TeamStateHolder,
    private val currentUserProvider: () -> UserProfile?
) : ViewModel() {
    val uiState: StateFlow<ProjectsListUiState> = stateHolder.state

    private val _createFormState = MutableStateFlow(CreateProjectFormState())
    val createFormState: StateFlow<CreateProjectFormState> = _createFormState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<UiSnackbarEvent>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<UiSnackbarEvent> = _snackbarEvents.asSharedFlow()

    private val _projectCreatedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val projectCreatedEvents: SharedFlow<Unit> = _projectCreatedEvents.asSharedFlow()

    private val _projectClaimedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val projectClaimedEvents: SharedFlow<Unit> = _projectClaimedEvents.asSharedFlow()

    private var searchJob: Job? = null

    init {
        refresh()
    }

    fun selectView(view: ProjectView) {
        searchJob?.cancel()
        viewModelScope.launch {
            stateHolder.selectView(view)
        }
    }

    fun onSearchQueryChanged(query: String) {
        stateHolder.updateSearchQuery(query)
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            stateHolder.refresh()
        }
    }

    fun submitSearch() {
        searchJob?.cancel()
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            stateHolder.refresh()
        }
    }

    fun loadNextPage() {
        viewModelScope.launch {
            val result = stateHolder.loadNextPage()
            if (result is ApiResult.Failure) {
                _snackbarEvents.tryEmit(
                    UiSnackbarEvent(result.error.toUiText(), SnackbarTone.ERROR)
                )
            }
        }
    }

    fun claimProject(project: ProjectSummary) {
        viewModelScope.launch {
            claimProjectFromPoolAndEmit(
                stateHolder = stateHolder,
                project = project,
                snackbarEvents = _snackbarEvents,
                projectClaimedEvents = _projectClaimedEvents
            )
        }
    }

    fun openCreateSheet() {
        val currentUser = currentUserProvider() ?: return
        if (!uiState.value.permissions.canCreateProject) return
        if (_createFormState.value.isVisible) return

        val isSupervisor = currentUser.role == UserRole.SUPERVISOR
        _createFormState.value = CreateProjectFormState(
            isVisible = true,
            selectedSupervisorId = if (isSupervisor) currentUser.id else "",
            isSupervisorLocked = isSupervisor,
            eligibleSupervisors = if (isSupervisor) listOf(currentUser) else emptyList(),
            isLoadingSupervisors = !isSupervisor
        )

        if (!isSupervisor) {
            viewModelScope.launch {
                when (val result = teamStateHolder.loadEligibleSupervisors()) {
                    is ApiResult.Success -> {
                        val supervisors = result.data
                        val defaultId = supervisors.firstOrNull { it.id == currentUser.id }?.id
                            ?: supervisors.firstOrNull()?.id
                            ?: ""
                        _createFormState.update { current ->
                            if (!current.isVisible) {
                                current
                            } else {
                                current.copy(
                                    eligibleSupervisors = supervisors,
                                    selectedSupervisorId = current.selectedSupervisorId.ifBlank { defaultId },
                                    isLoadingSupervisors = false
                                )
                            }
                        }
                    }
                    is ApiResult.Failure -> {
                        _createFormState.update { current ->
                            if (!current.isVisible) {
                                current
                            } else {
                                current.copy(
                                    isLoadingSupervisors = false,
                                    submitError = result.error.toUiText()
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    fun dismissCreateSheet() {
        _createFormState.update {
            if (it.isSubmitting) it else CreateProjectFormState()
        }
    }

    fun onCreateTitleChanged(value: String) {
        _createFormState.update { it.copy(title = value, validationError = null, submitError = null) }
    }

    fun onCreateAddressChanged(value: String) {
        _createFormState.update { it.copy(address = value, validationError = null, submitError = null) }
    }

    fun onCreateDescriptionChanged(value: String) {
        _createFormState.update { it.copy(description = value, validationError = null, submitError = null) }
    }

    fun onCreateSupervisorSelected(supervisorId: String) {
        _createFormState.update { current ->
            if (current.isSupervisorLocked) {
                current
            } else {
                current.copy(selectedSupervisorId = supervisorId, validationError = null, submitError = null)
            }
        }
    }

    fun onCreateStartDateChanged(value: String) {
        _createFormState.update { it.copy(startDate = value, validationError = null, submitError = null) }
    }

    fun onCreatePlannedEndDateChanged(value: String) {
        _createFormState.update { it.copy(plannedEndDate = value, validationError = null, submitError = null) }
    }

    fun onCreateMainStageTitleChanged(value: String) {
        _createFormState.update { it.copy(mainStageTitle = value, validationError = null, submitError = null) }
    }

    fun onCreateToolsInputChanged(value: String) {
        _createFormState.update { it.copy(toolsInput = value, validationError = null, submitError = null) }
    }

    fun submitCreateProject() {
        val currentUser = currentUserProvider() ?: return
        if (!uiState.value.permissions.canCreateProject) return

        val snapshot = _createFormState.value
        if (snapshot.isSubmitting) return

        val title = snapshot.title.trim()
        val address = snapshot.address.trim()
        val description = snapshot.description.trim()
        val supervisorId = if (snapshot.isSupervisorLocked) {
            currentUser.id
        } else {
            snapshot.selectedSupervisorId.trim()
        }
        val startDate = snapshot.startDate.trim().takeIf { it.isNotEmpty() }
        val plannedEndDate = snapshot.plannedEndDate.trim().takeIf { it.isNotEmpty() }
        val mainStageTitle = snapshot.mainStageTitle.trim().takeIf { it.isNotEmpty() }
        val tools = snapshot.toolsInput
            .split(',', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val validationError = validateProjectForm(
            title = title,
            address = address,
            description = description,
            supervisorId = supervisorId,
            startDate = startDate,
            plannedEndDate = plannedEndDate,
            tools = tools
        )

        if (validationError != null) {
            _createFormState.update { it.copy(validationError = validationError) }
            return
        }

        var claimed = false
        _createFormState.update { current ->
            if (current.isSubmitting) {
                claimed = false
                current
            } else {
                claimed = true
                current.copy(isSubmitting = true, validationError = null, submitError = null)
            }
        }
        if (!claimed) return

        val request = CreateProjectRequest(
            title = title,
            address = address,
            description = description,
            supervisorId = supervisorId,
            startDate = startDate,
            plannedEndDate = plannedEndDate,
            mainStageTitle = mainStageTitle,
            toolsToBring = tools
        )

        viewModelScope.launch {
            when (val result = stateHolder.createProject(request)) {
                is ApiResult.Success -> {
                    _createFormState.value = CreateProjectFormState()
                    _snackbarEvents.tryEmit(
                        UiSnackbarEvent(
                            message = UiText.StringResourceText(
                                Res.string.snackbar_project_created_named,
                                listOf(result.data.title)
                            ),
                            tone = SnackbarTone.SUCCESS
                        )
                    )
                    _projectCreatedEvents.tryEmit(Unit)
                }
                is ApiResult.Failure -> {
                    _createFormState.update {
                        it.copy(
                            isSubmitting = false,
                            submitError = result.error.toUiText()
                        )
                    }
                }
            }
        }
    }
}

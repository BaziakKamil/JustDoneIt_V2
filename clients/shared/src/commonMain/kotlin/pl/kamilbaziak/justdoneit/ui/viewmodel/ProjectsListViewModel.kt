package pl.kamilbaziak.justdoneit.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import pl.kamilbaziak.justdoneit.ui.common.compareIsoDates
import pl.kamilbaziak.justdoneit.ui.common.isValidIsoDate
import pl.kamilbaziak.justdoneit.ui.common.toPolishMessage
import pl.kamilbaziak.justdoneit.ui.platform.SnackbarTone

private const val MAX_TOOLS_COUNT = 100
private const val MAX_TOOL_LENGTH = 200

data class CreateProjectFormState(
    val isVisible: Boolean = false,
    val title: String = "",
    val address: String = "",
    val description: String = "",
    val selectedSupervisorId: String = "",
    val isSupervisorLocked: Boolean = false,
    val eligibleSupervisors: List<UserProfile> = emptyList(),
    val isLoadingSupervisors: Boolean = false,
    val startDate: String = "",
    val plannedEndDate: String = "",
    val mainStageTitle: String = "",
    val toolsInput: String = "",
    val isSubmitting: Boolean = false,
    val validationError: String? = null,
    val submitError: String? = null
)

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
                    UiSnackbarEvent(result.error.toPolishMessage(), SnackbarTone.ERROR)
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
                            current.copy(
                                isLoadingSupervisors = false,
                                submitError = result.error.toPolishMessage()
                            )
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

        val validationError = when {
            title.isEmpty() -> "Podaj nazwę projektu."
            address.isEmpty() -> "Podaj adres realizacji."
            description.isEmpty() -> "Podaj krótki opis zakresu prac."
            supervisorId.isEmpty() -> "Wybierz opiekuna projektu."
            startDate != null && !isValidIsoDate(startDate) ->
                "Nieprawidłowy format daty startu (użyj RRRR-MM-DD)."
            plannedEndDate != null && !isValidIsoDate(plannedEndDate) ->
                "Nieprawidłowy format planowanej daty zakończenia (użyj RRRR-MM-DD)."
            startDate != null && plannedEndDate != null &&
                (compareIsoDates(startDate, plannedEndDate) ?: 0) > 0 ->
                "Planowana data zakończenia nie może być wcześniejsza niż data startu."
            tools.size > MAX_TOOLS_COUNT ->
                "Możesz podać maksymalnie $MAX_TOOLS_COUNT narzędzi."
            tools.any { it.length > MAX_TOOL_LENGTH } ->
                "Nazwa pojedynczego narzędzia nie może przekraczać $MAX_TOOL_LENGTH znaków."
            else -> null
        }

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
                            message = "Projekt „${result.data.title}” został utworzony.",
                            tone = SnackbarTone.SUCCESS
                        )
                    )
                    _projectCreatedEvents.tryEmit(Unit)
                }
                is ApiResult.Failure -> {
                    _createFormState.update {
                        it.copy(
                            isSubmitting = false,
                            submitError = result.error.toPolishMessage()
                        )
                    }
                }
            }
        }
    }
}

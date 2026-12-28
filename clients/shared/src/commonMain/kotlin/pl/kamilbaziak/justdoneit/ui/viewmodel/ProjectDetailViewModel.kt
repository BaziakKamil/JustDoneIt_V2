package pl.kamilbaziak.justdoneit.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.assign_workers_validation_empty
import justdoneit.shared.generated.resources.attachments_open_failed_io
import justdoneit.shared.generated.resources.attachments_open_failed_mime
import justdoneit.shared.generated.resources.attachments_open_failed_no_app
import justdoneit.shared.generated.resources.attachments_open_failed_unsupported
import justdoneit.shared.generated.resources.attachments_pick_failed_read
import justdoneit.shared.generated.resources.attachments_pick_failed_unsupported
import justdoneit.shared.generated.resources.attachments_validation_empty
import justdoneit.shared.generated.resources.attachments_validation_mime
import justdoneit.shared.generated.resources.attachments_validation_signature
import justdoneit.shared.generated.resources.attachments_validation_too_large
import justdoneit.shared.generated.resources.close_project_validation_reason_empty
import justdoneit.shared.generated.resources.close_project_validation_reason_too_long
import justdoneit.shared.generated.resources.comments_validation_empty
import justdoneit.shared.generated.resources.comments_validation_too_long
import justdoneit.shared.generated.resources.complete_stage_validation_too_long
import justdoneit.shared.generated.resources.edit_project_validation_address
import justdoneit.shared.generated.resources.edit_project_validation_date_order
import justdoneit.shared.generated.resources.edit_project_validation_description
import justdoneit.shared.generated.resources.edit_project_validation_end_date
import justdoneit.shared.generated.resources.edit_project_validation_start_date
import justdoneit.shared.generated.resources.edit_project_validation_supervisor
import justdoneit.shared.generated.resources.edit_project_validation_title
import justdoneit.shared.generated.resources.materials_validation_item_empty
import justdoneit.shared.generated.resources.materials_validation_item_too_long
import justdoneit.shared.generated.resources.materials_validation_quantity_too_long
import justdoneit.shared.generated.resources.snackbar_attachment_deleted
import justdoneit.shared.generated.resources.snackbar_attachment_uploaded
import justdoneit.shared.generated.resources.snackbar_comment_created
import justdoneit.shared.generated.resources.snackbar_material_created
import justdoneit.shared.generated.resources.snackbar_material_status_updated
import justdoneit.shared.generated.resources.snackbar_project_claimed
import justdoneit.shared.generated.resources.snackbar_project_closed
import justdoneit.shared.generated.resources.snackbar_project_delayed
import justdoneit.shared.generated.resources.snackbar_project_reopened
import justdoneit.shared.generated.resources.snackbar_project_resumed
import justdoneit.shared.generated.resources.snackbar_project_updated
import justdoneit.shared.generated.resources.snackbar_stage_completed
import justdoneit.shared.generated.resources.snackbar_stage_started
import justdoneit.shared.generated.resources.snackbar_tools_updated
import justdoneit.shared.generated.resources.snackbar_worker_unassigned
import justdoneit.shared.generated.resources.snackbar_workers_assigned
import justdoneit.shared.generated.resources.stage_tool_validation_empty
import justdoneit.shared.generated.resources.stage_tool_validation_max_count
import justdoneit.shared.generated.resources.stage_tool_validation_too_long
import justdoneit.shared.generated.resources.status_reason_validation_too_long
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import pl.kamilbaziak.justdoneit.domain.ProjectDetailsStateHolder
import pl.kamilbaziak.justdoneit.domain.TeamStateHolder
import pl.kamilbaziak.justdoneit.model.AttachmentItem
import pl.kamilbaziak.justdoneit.model.AttachmentType
import pl.kamilbaziak.justdoneit.model.MaterialRequest
import pl.kamilbaziak.justdoneit.model.MaterialRequestStatus
import pl.kamilbaziak.justdoneit.model.StageAssignment
import pl.kamilbaziak.justdoneit.model.UpdateProjectRequest
import pl.kamilbaziak.justdoneit.model.UpdateStageRequest
import pl.kamilbaziak.justdoneit.network.ApiClientConfig
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiErrorCodes
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.ui.common.UiText
import pl.kamilbaziak.justdoneit.ui.common.compareIsoDates
import pl.kamilbaziak.justdoneit.ui.common.isValidIsoDate
import pl.kamilbaziak.justdoneit.ui.common.toUiText
import pl.kamilbaziak.justdoneit.ui.platform.AttachmentOpenFailureReason
import pl.kamilbaziak.justdoneit.ui.platform.AttachmentOpenResult
import pl.kamilbaziak.justdoneit.ui.platform.AttachmentPickFailureReason
import pl.kamilbaziak.justdoneit.ui.platform.AttachmentPickResult
import pl.kamilbaziak.justdoneit.ui.platform.AttachmentValidationFailure
import pl.kamilbaziak.justdoneit.ui.platform.PlatformFileBridge
import pl.kamilbaziak.justdoneit.ui.platform.SnackbarTone
import pl.kamilbaziak.justdoneit.ui.platform.allowedMimeTypesFor
import pl.kamilbaziak.justdoneit.ui.platform.buildAttachmentContentUrl
import pl.kamilbaziak.justdoneit.ui.platform.validateAttachmentPayload
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.AssignWorkersSheetState
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.CloseProjectDialogState
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.CompleteStageSheetState
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.EditProjectSheetState
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectDetailScreenUiState
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectDetailSnackbarEvent
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectDetailTab
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectStatusAction
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.StatusReasonSheetState

private const val MAX_TOOLS_COUNT = 100
private const val MAX_TOOL_LENGTH = 200
private const val MAX_MATERIAL_ITEM_LENGTH = 200
private const val MAX_MATERIAL_NOTE_LENGTH = 500
private const val MAX_COMMENT_LENGTH = 2000
private const val MAX_COMPLETION_SUMMARY_LENGTH = 1000
private const val MAX_STATUS_REASON_LENGTH = 500
private const val MAX_CLOSURE_REASON_LENGTH = 1000

class ProjectDetailViewModel(
    private val stateHolder: ProjectDetailsStateHolder,
    private val teamStateHolder: TeamStateHolder,
    private val platformFileBridge: PlatformFileBridge,
    private val apiClientConfig: ApiClientConfig
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ProjectDetailScreenUiState(
            details = stateHolder.state.value,
            isFilePickerSupported = platformFileBridge.isFilePickerSupported
        )
    )
    val uiState: StateFlow<ProjectDetailScreenUiState> = _uiState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<ProjectDetailSnackbarEvent>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<ProjectDetailSnackbarEvent> = _snackbarEvents.asSharedFlow()

    private val _projectMutatedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val projectMutatedEvents: SharedFlow<Unit> = _projectMutatedEvents.asSharedFlow()

    init {
        viewModelScope.launch {
            stateHolder.state.collect { details ->
                _uiState.update { current ->
                    val clearedForReadOnly = if (details.permissions.isReadOnly) {
                        current.copy(
                            details = details,
                            isReportMaterialSheetVisible = false,
                            completeStageSheet = CompleteStageSheetState(),
                            editProjectSheet = EditProjectSheetState(),
                            assignWorkersSheet = AssignWorkersSheetState(),
                            statusReasonSheet = StatusReasonSheetState(),
                            closeProjectDialog = CloseProjectDialogState(),
                            pendingDeleteAttachment = null,
                            pendingUnassignAssignment = null,
                            newToolInput = "",
                            toolValidationError = null,
                            materialValidationError = null,
                            commentValidationError = null
                        )
                    } else {
                        current.copy(details = details)
                    }
                    if (!details.permissions.canViewProjectResources) {
                        clearedForReadOnly.copy(
                            photoPreviewAttachment = null,
                            pendingDeleteAttachment = null
                        )
                    } else {
                        clearedForReadOnly
                    }
                }
            }
        }
        refreshAll()
    }

    fun refreshAll() {
        viewModelScope.launch {
            stateHolder.loadAll()
        }
    }

    fun refreshTab(tab: ProjectDetailTab) {
        viewModelScope.launch {
            when (tab) {
                ProjectDetailTab.STAGE -> stateHolder.refreshProject()
                ProjectDetailTab.MATERIALS -> stateHolder.refreshMaterialRequests()
                ProjectDetailTab.ATTACHMENTS -> stateHolder.refreshAttachments()
                ProjectDetailTab.COMMENTS -> stateHolder.refreshComments()
            }
        }
    }

    fun selectTab(tab: ProjectDetailTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun attachmentContentUrl(attachmentId: String): String =
        buildAttachmentContentUrl(apiClientConfig, stateHolder.projectId, attachmentId)

    // --- Stage primary actions ---

    fun claimMainStage() {
        val details = stateHolder.state.value
        val stage = details.project?.mainStage ?: return
        if (!details.permissions.forStage(stage.id).canClaim || details.isMutating) return

        viewModelScope.launch {
            when (val result = stateHolder.claimStage(stage.id)) {
                is ApiResult.Success -> {
                    emitSuccess(Res.string.snackbar_project_claimed)
                    _projectMutatedEvents.tryEmit(Unit)
                }
                is ApiResult.Failure -> handleMutationError(result.error)
            }
        }
    }

    fun startMainStage() {
        val details = stateHolder.state.value
        val stage = details.project?.mainStage ?: return
        if (!details.permissions.forStage(stage.id).canStart || details.isMutating) return

        viewModelScope.launch {
            when (val result = stateHolder.startStage(stage.id)) {
                is ApiResult.Success -> {
                    emitSuccess(Res.string.snackbar_stage_started)
                    _projectMutatedEvents.tryEmit(Unit)
                }
                is ApiResult.Failure -> handleMutationError(result.error)
            }
        }
    }

    // --- Complete stage sheet ---

    fun openCompleteStageSheet() {
        val details = stateHolder.state.value
        val stage = details.project?.mainStage ?: return
        if (!details.permissions.forStage(stage.id).canComplete) return
        _uiState.update {
            it.copy(completeStageSheet = CompleteStageSheetState(isVisible = true))
        }
    }

    fun dismissCompleteStageSheet() {
        _uiState.update { current ->
            if (current.completeStageSheet.isSubmitting) {
                current
            } else {
                current.copy(completeStageSheet = CompleteStageSheetState())
            }
        }
    }

    fun onCompleteStageSummaryChanged(value: String) {
        _uiState.update { current ->
            current.copy(
                completeStageSheet = current.completeStageSheet.copy(
                    summary = value,
                    validationError = null,
                    submitError = null
                )
            )
        }
    }

    fun submitCompleteStage() {
        val details = stateHolder.state.value
        val stage = details.project?.mainStage ?: return
        if (!details.permissions.forStage(stage.id).canComplete) return

        val trimmedSummary = _uiState.value.completeStageSheet.summary.trim().takeIf { it.isNotEmpty() }
        if (trimmedSummary != null && trimmedSummary.length > MAX_COMPLETION_SUMMARY_LENGTH) {
            _uiState.update { state ->
                state.copy(
                    completeStageSheet = state.completeStageSheet.copy(
                        validationError = UiText.StringResourceText(
                            Res.string.complete_stage_validation_too_long,
                            listOf(MAX_COMPLETION_SUMMARY_LENGTH)
                        )
                    )
                )
            }
            return
        }

        if (!claimSubmission(
                isAlreadySubmitting = { it.completeStageSheet.isSubmitting },
                markSubmitting = {
                    copy(
                        completeStageSheet = completeStageSheet.copy(
                            isSubmitting = true,
                            validationError = null,
                            submitError = null
                        )
                    )
                }
            )
        ) {
            return
        }

        viewModelScope.launch {
            when (val result = stateHolder.completeStage(stage.id, trimmedSummary)) {
                is ApiResult.Success -> {
                    _uiState.update { it.copy(completeStageSheet = CompleteStageSheetState()) }
                    emitSuccess(Res.string.snackbar_stage_completed)
                    _projectMutatedEvents.tryEmit(Unit)
                }
                is ApiResult.Failure -> {
                    _uiState.update { state ->
                        state.copy(
                            completeStageSheet = state.completeStageSheet.copy(
                                isSubmitting = false,
                                submitError = result.error.toUiText()
                            )
                        )
                    }
                    handleStaleConflictIfNeeded(result.error)
                }
            }
        }
    }

    // --- Tools to bring ---

    fun onNewToolInputChanged(value: String) {
        _uiState.update { it.copy(newToolInput = value, toolValidationError = null) }
    }

    fun addToolToBring() {
        val details = stateHolder.state.value
        val stage = details.project?.mainStage ?: return
        if (!details.permissions.forStage(stage.id).canEditStage || details.isMutating) return

        val toolName = _uiState.value.newToolInput.trim()
        val validationError = when {
            toolName.isEmpty() -> UiText.StringResourceText(Res.string.stage_tool_validation_empty)
            toolName.length > MAX_TOOL_LENGTH -> UiText.StringResourceText(
                Res.string.stage_tool_validation_too_long,
                listOf(MAX_TOOL_LENGTH)
            )
            stage.toolsToBring.size >= MAX_TOOLS_COUNT -> UiText.StringResourceText(
                Res.string.stage_tool_validation_max_count,
                listOf(MAX_TOOLS_COUNT)
            )
            else -> null
        }

        if (validationError != null) {
            _uiState.update { it.copy(toolValidationError = validationError) }
            return
        }

        val updatedTools = stage.toolsToBring + toolName
        viewModelScope.launch {
            when (val result = stateHolder.updateStage(stage.id, UpdateStageRequest(toolsToBring = updatedTools))) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            details = stateHolder.state.value,
                            newToolInput = "",
                            toolValidationError = null
                        )
                    }
                    emitSuccess(Res.string.snackbar_tools_updated)
                }
                is ApiResult.Failure -> handleMutationError(result.error)
            }
        }
    }

    fun removeToolToBring(toolIndex: Int) {
        val details = stateHolder.state.value
        val stage = details.project?.mainStage ?: return
        if (!details.permissions.forStage(stage.id).canEditStage || details.isMutating) return
        if (toolIndex !in stage.toolsToBring.indices) return

        val updatedTools = stage.toolsToBring.filterIndexed { index, _ -> index != toolIndex }
        viewModelScope.launch {
            when (val result = stateHolder.updateStage(stage.id, UpdateStageRequest(toolsToBring = updatedTools))) {
                is ApiResult.Success -> emitSuccess(Res.string.snackbar_tools_updated)
                is ApiResult.Failure -> handleMutationError(result.error)
            }
        }
    }

    // --- Stage assignments ---

    fun openAssignWorkersSheet() {
        val details = stateHolder.state.value
        val stage = details.project?.mainStage ?: return
        if (!details.permissions.forStage(stage.id).canManageAssignments) return

        _uiState.update {
            it.copy(
                assignWorkersSheet = AssignWorkersSheetState(
                    isVisible = true,
                    isLoadingMembers = true
                )
            )
        }

        val alreadyAssignedIds = stage.assignments
            .filter { it.isActive }
            .mapTo(HashSet()) { it.userId }

        viewModelScope.launch {
            when (val result = teamStateHolder.loadActiveTeamMembers()) {
                is ApiResult.Success -> {
                    val candidates = result.data.filterNot { it.id in alreadyAssignedIds }
                    _uiState.update { state ->
                        if (!state.assignWorkersSheet.isVisible) {
                            state
                        } else {
                            state.copy(
                                assignWorkersSheet = state.assignWorkersSheet.copy(
                                    isLoadingMembers = false,
                                    availableMembers = candidates
                                )
                            )
                        }
                    }
                }
                is ApiResult.Failure -> {
                    _uiState.update { state ->
                        if (!state.assignWorkersSheet.isVisible) {
                            state
                        } else {
                            state.copy(
                                assignWorkersSheet = state.assignWorkersSheet.copy(
                                    isLoadingMembers = false,
                                    submitError = result.error.toUiText()
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    fun dismissAssignWorkersSheet() {
        _uiState.update { current ->
            if (current.assignWorkersSheet.isSubmitting) {
                current
            } else {
                current.copy(assignWorkersSheet = AssignWorkersSheetState())
            }
        }
    }

    fun toggleWorkerSelection(userId: String) {
        _uiState.update { current ->
            val selected = current.assignWorkersSheet.selectedUserIds
            val nextSelected = if (userId in selected) selected - userId else selected + userId
            current.copy(
                assignWorkersSheet = current.assignWorkersSheet.copy(
                    selectedUserIds = nextSelected,
                    validationError = null,
                    submitError = null
                )
            )
        }
    }

    fun submitAssignWorkers() {
        val details = stateHolder.state.value
        val stage = details.project?.mainStage ?: return
        if (!details.permissions.forStage(stage.id).canManageAssignments) return

        val selectedIds = _uiState.value.assignWorkersSheet.selectedUserIds.toList()
        if (selectedIds.isEmpty()) {
            _uiState.update { state ->
                state.copy(
                    assignWorkersSheet = state.assignWorkersSheet.copy(
                        validationError = UiText.StringResourceText(Res.string.assign_workers_validation_empty)
                    )
                )
            }
            return
        }

        if (!claimSubmission(
                isAlreadySubmitting = { it.assignWorkersSheet.isSubmitting },
                markSubmitting = {
                    copy(
                        assignWorkersSheet = assignWorkersSheet.copy(
                            isSubmitting = true,
                            validationError = null,
                            submitError = null
                        )
                    )
                }
            )
        ) {
            return
        }

        viewModelScope.launch {
            when (val result = stateHolder.assignUsers(stage.id, selectedIds)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            details = stateHolder.state.value,
                            assignWorkersSheet = AssignWorkersSheetState()
                        )
                    }
                    emitSuccess(Res.string.snackbar_workers_assigned)
                    _projectMutatedEvents.tryEmit(Unit)
                }
                is ApiResult.Failure -> {
                    _uiState.update { state ->
                        state.copy(
                            assignWorkersSheet = state.assignWorkersSheet.copy(
                                isSubmitting = false,
                                submitError = result.error.toUiText()
                            )
                        )
                    }
                    handleStaleConflictIfNeeded(result.error)
                }
            }
        }
    }

    fun requestUnassignWorker(assignment: StageAssignment) {
        val details = stateHolder.state.value
        val stage = details.project?.mainStage ?: return
        if (!details.permissions.forStage(stage.id).canManageAssignments) return
        _uiState.update { it.copy(pendingUnassignAssignment = assignment) }
    }

    fun dismissUnassignWorkerDialog() {
        _uiState.update { it.copy(pendingUnassignAssignment = null) }
    }

    fun confirmUnassignWorker() {
        val details = stateHolder.state.value
        val stage = details.project?.mainStage ?: return
        val assignment = _uiState.value.pendingUnassignAssignment ?: return
        _uiState.update { it.copy(pendingUnassignAssignment = null) }
        if (!details.permissions.forStage(stage.id).canManageAssignments || details.isMutating) return

        viewModelScope.launch {
            when (val result = stateHolder.unassignUser(stage.id, assignment.userId)) {
                is ApiResult.Success -> {
                    emitSuccess(Res.string.snackbar_worker_unassigned)
                    _projectMutatedEvents.tryEmit(Unit)
                }
                is ApiResult.Failure -> handleMutationError(result.error)
            }
        }
    }

    // --- Edit project sheet ---

    fun openEditProjectSheet() {
        val details = stateHolder.state.value
        val project = details.project ?: return
        if (!details.permissions.canEditProject) return
        val canChangeSupervisor = details.permissions.canChangeSupervisor

        _uiState.update {
            it.copy(
                editProjectSheet = EditProjectSheetState(
                    isVisible = true,
                    title = project.title,
                    address = project.address,
                    description = project.description,
                    selectedSupervisorId = project.supervisorId,
                    canChangeSupervisor = canChangeSupervisor,
                    isLoadingSupervisors = canChangeSupervisor,
                    startDate = project.startDate.orEmpty(),
                    plannedEndDate = project.plannedEndDate.orEmpty()
                )
            )
        }

        if (canChangeSupervisor) {
            viewModelScope.launch {
                when (val result = teamStateHolder.loadEligibleSupervisors()) {
                    is ApiResult.Success -> {
                        _uiState.update { state ->
                            if (!state.editProjectSheet.isVisible) {
                                state
                            } else {
                                state.copy(
                                    editProjectSheet = state.editProjectSheet.copy(
                                        eligibleSupervisors = result.data,
                                        isLoadingSupervisors = false
                                    )
                                )
                            }
                        }
                    }
                    is ApiResult.Failure -> {
                        _uiState.update { state ->
                            if (!state.editProjectSheet.isVisible) {
                                state
                            } else {
                                state.copy(
                                    editProjectSheet = state.editProjectSheet.copy(
                                        isLoadingSupervisors = false,
                                        submitError = result.error.toUiText()
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    fun dismissEditProjectSheet() {
        _uiState.update { current ->
            if (current.editProjectSheet.isSubmitting) {
                current
            } else {
                current.copy(editProjectSheet = EditProjectSheetState())
            }
        }
    }

    fun onEditTitleChanged(value: String) = updateEditSheet { copy(title = value) }
    fun onEditAddressChanged(value: String) = updateEditSheet { copy(address = value) }
    fun onEditDescriptionChanged(value: String) = updateEditSheet { copy(description = value) }
    fun onEditStartDateChanged(value: String) = updateEditSheet { copy(startDate = value) }
    fun onEditPlannedEndDateChanged(value: String) = updateEditSheet { copy(plannedEndDate = value) }
    fun onEditSupervisorSelected(supervisorId: String) {
        updateEditSheet {
            if (canChangeSupervisor) copy(selectedSupervisorId = supervisorId) else this
        }
    }

    fun submitEditProject() {
        val details = stateHolder.state.value
        val project = details.project ?: return
        if (!details.permissions.canEditProject) return
        val sheet = _uiState.value.editProjectSheet

        val title = sheet.title.trim()
        val address = sheet.address.trim()
        val description = sheet.description.trim()
        val startDate = sheet.startDate.trim().takeIf { it.isNotEmpty() }
        val plannedEndDate = sheet.plannedEndDate.trim().takeIf { it.isNotEmpty() }
        val supervisorId = if (sheet.canChangeSupervisor) {
            sheet.selectedSupervisorId.trim()
        } else {
            project.supervisorId
        }

        val validationError = when {
            title.isEmpty() -> UiText.StringResourceText(Res.string.edit_project_validation_title)
            address.isEmpty() -> UiText.StringResourceText(Res.string.edit_project_validation_address)
            description.isEmpty() -> UiText.StringResourceText(Res.string.edit_project_validation_description)
            supervisorId.isEmpty() -> UiText.StringResourceText(Res.string.edit_project_validation_supervisor)
            startDate != null && !isValidIsoDate(startDate) ->
                UiText.StringResourceText(Res.string.edit_project_validation_start_date)
            plannedEndDate != null && !isValidIsoDate(plannedEndDate) ->
                UiText.StringResourceText(Res.string.edit_project_validation_end_date)
            startDate != null && plannedEndDate != null &&
                (compareIsoDates(startDate, plannedEndDate) ?: 0) > 0 ->
                UiText.StringResourceText(Res.string.edit_project_validation_date_order)
            else -> null
        }

        if (validationError != null) {
            _uiState.update { state ->
                state.copy(
                    editProjectSheet = state.editProjectSheet.copy(validationError = validationError)
                )
            }
            return
        }

        if (!claimSubmission(
                isAlreadySubmitting = { it.editProjectSheet.isSubmitting },
                markSubmitting = {
                    copy(
                        editProjectSheet = editProjectSheet.copy(
                            isSubmitting = true,
                            validationError = null,
                            submitError = null
                        )
                    )
                }
            )
        ) {
            return
        }

        val request = UpdateProjectRequest(
            title = title,
            address = address,
            description = description,
            startDate = startDate,
            plannedEndDate = plannedEndDate,
            clearStartDate = startDate == null && project.startDate != null,
            clearPlannedEndDate = plannedEndDate == null && project.plannedEndDate != null,
            supervisorId = if (sheet.canChangeSupervisor && supervisorId != project.supervisorId) {
                supervisorId
            } else {
                null
            }
        )

        viewModelScope.launch {
            when (val result = stateHolder.updateProject(request)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            details = stateHolder.state.value,
                            editProjectSheet = EditProjectSheetState()
                        )
                    }
                    emitSuccess(Res.string.snackbar_project_updated)
                    _projectMutatedEvents.tryEmit(Unit)
                }
                is ApiResult.Failure -> {
                    _uiState.update { state ->
                        state.copy(
                            editProjectSheet = state.editProjectSheet.copy(
                                isSubmitting = false,
                                submitError = result.error.toUiText()
                            )
                        )
                    }
                    handleStaleConflictIfNeeded(result.error)
                }
            }
        }
    }

    // --- Project status transitions ---

    fun openStatusReasonSheet(action: ProjectStatusAction) {
        if (!isStatusActionAllowed(action, stateHolder.state.value.permissions)) return
        _uiState.update {
            it.copy(statusReasonSheet = StatusReasonSheetState(isVisible = true, action = action))
        }
    }

    fun dismissStatusReasonSheet() {
        _uiState.update { current ->
            if (current.statusReasonSheet.isSubmitting) {
                current
            } else {
                current.copy(statusReasonSheet = StatusReasonSheetState())
            }
        }
    }

    fun onStatusReasonChanged(value: String) {
        _uiState.update { current ->
            current.copy(
                statusReasonSheet = current.statusReasonSheet.copy(
                    reason = value,
                    validationError = null,
                    submitError = null
                )
            )
        }
    }

    fun submitStatusReason() {
        val details = stateHolder.state.value
        val sheet = _uiState.value.statusReasonSheet
        if (!isStatusActionAllowed(sheet.action, details.permissions)) return

        val trimmedReason = sheet.reason.trim().takeIf { it.isNotEmpty() }
        if (trimmedReason != null && trimmedReason.length > MAX_STATUS_REASON_LENGTH) {
            _uiState.update { state ->
                state.copy(
                    statusReasonSheet = state.statusReasonSheet.copy(
                        validationError = UiText.StringResourceText(
                            Res.string.status_reason_validation_too_long,
                            listOf(MAX_STATUS_REASON_LENGTH)
                        )
                    )
                )
            }
            return
        }

        if (!claimSubmission(
                isAlreadySubmitting = { it.statusReasonSheet.isSubmitting },
                markSubmitting = {
                    copy(
                        statusReasonSheet = statusReasonSheet.copy(
                            isSubmitting = true,
                            validationError = null,
                            submitError = null
                        )
                    )
                }
            )
        ) {
            return
        }

        viewModelScope.launch {
            val result = when (sheet.action) {
                ProjectStatusAction.MARK_DELAYED -> stateHolder.markDelayed(trimmedReason)
                ProjectStatusAction.RESUME_FROM_DELAYED -> stateHolder.resumeFromDelayed(trimmedReason)
                ProjectStatusAction.REOPEN_COMPLETED -> stateHolder.reopenCompleted(
                    reason = trimmedReason,
                    stageId = details.project?.mainStage?.id
                )
            }
            when (result) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            details = stateHolder.state.value,
                            statusReasonSheet = StatusReasonSheetState()
                        )
                    }
                    val messageResource = when (sheet.action) {
                        ProjectStatusAction.MARK_DELAYED -> Res.string.snackbar_project_delayed
                        ProjectStatusAction.RESUME_FROM_DELAYED -> Res.string.snackbar_project_resumed
                        ProjectStatusAction.REOPEN_COMPLETED -> Res.string.snackbar_project_reopened
                    }
                    emitSuccess(messageResource)
                    _projectMutatedEvents.tryEmit(Unit)
                }
                is ApiResult.Failure -> {
                    _uiState.update { state ->
                        state.copy(
                            statusReasonSheet = state.statusReasonSheet.copy(
                                isSubmitting = false,
                                submitError = result.error.toUiText()
                            )
                        )
                    }
                    handleStaleConflictIfNeeded(result.error)
                }
            }
        }
    }

    // --- Irreversible CLOSED dialog ---

    fun openCloseProjectDialog() {
        if (!stateHolder.state.value.permissions.canCloseProject) return
        _uiState.update {
            it.copy(closeProjectDialog = CloseProjectDialogState(isVisible = true))
        }
    }

    fun dismissCloseProjectDialog() {
        _uiState.update { current ->
            if (current.closeProjectDialog.isSubmitting) {
                current
            } else {
                current.copy(closeProjectDialog = CloseProjectDialogState())
            }
        }
    }

    fun onClosureReasonChanged(value: String) {
        _uiState.update { current ->
            current.copy(
                closeProjectDialog = current.closeProjectDialog.copy(
                    closureReason = value,
                    validationError = null,
                    submitError = null
                )
            )
        }
    }

    fun submitCloseProject() {
        if (!stateHolder.state.value.permissions.canCloseProject) return
        val reason = _uiState.value.closeProjectDialog.closureReason.trim()
        val validationError = when {
            reason.isEmpty() -> UiText.StringResourceText(Res.string.close_project_validation_reason_empty)
            reason.length > MAX_CLOSURE_REASON_LENGTH -> UiText.StringResourceText(
                Res.string.close_project_validation_reason_too_long,
                listOf(MAX_CLOSURE_REASON_LENGTH)
            )
            else -> null
        }

        if (validationError != null) {
            _uiState.update { state ->
                state.copy(
                    closeProjectDialog = state.closeProjectDialog.copy(validationError = validationError)
                )
            }
            return
        }

        if (!claimSubmission(
                isAlreadySubmitting = { it.closeProjectDialog.isSubmitting },
                markSubmitting = {
                    copy(
                        closeProjectDialog = closeProjectDialog.copy(
                            isSubmitting = true,
                            validationError = null,
                            submitError = null
                        )
                    )
                }
            )
        ) {
            return
        }

        viewModelScope.launch {
            when (val result = stateHolder.closeProject(reason)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            details = stateHolder.state.value,
                            closeProjectDialog = CloseProjectDialogState(),
                            isReportMaterialSheetVisible = false,
                            completeStageSheet = CompleteStageSheetState(),
                            editProjectSheet = EditProjectSheetState(),
                            assignWorkersSheet = AssignWorkersSheetState(),
                            statusReasonSheet = StatusReasonSheetState(),
                            pendingDeleteAttachment = null,
                            pendingUnassignAssignment = null,
                            newToolInput = "",
                            toolValidationError = null,
                            materialValidationError = null,
                            commentValidationError = null
                        )
                    }
                    emitSuccess(Res.string.snackbar_project_closed)
                    _projectMutatedEvents.tryEmit(Unit)
                }
                is ApiResult.Failure -> {
                    _uiState.update { state ->
                        state.copy(
                            closeProjectDialog = state.closeProjectDialog.copy(
                                isSubmitting = false,
                                submitError = result.error.toUiText()
                            )
                        )
                    }
                    handleStaleConflictIfNeeded(result.error)
                }
            }
        }
    }

    // --- Material requests (with Idempotency-Key preservation) ---

    fun openReportMaterialSheet() {
        if (!stateHolder.state.value.permissions.canReportMaterialRequest) return
        _uiState.update {
            it.copy(isReportMaterialSheetVisible = true, materialValidationError = null)
        }
    }

    fun dismissReportMaterialSheet() {
        if (stateHolder.state.value.materialDraft.isSubmitting) return
        _uiState.update { it.copy(isReportMaterialSheetVisible = false) }
    }

    fun onMaterialItemNameChanged(value: String) {
        stateHolder.updateMaterialDraft(itemName = value)
        _uiState.update {
            it.copy(details = stateHolder.state.value, materialValidationError = null)
        }
    }

    fun onMaterialQuantityNoteChanged(value: String) {
        stateHolder.updateMaterialDraft(quantityNote = value)
        _uiState.update {
            it.copy(details = stateHolder.state.value, materialValidationError = null)
        }
    }

    fun submitMaterialRequest() {
        val details = stateHolder.state.value
        if (!details.permissions.canReportMaterialRequest) return
        val draft = details.materialDraft
        if (draft.isSubmitting) return

        val itemName = draft.itemName.trim()
        val quantityNote = draft.quantityNote.trim()
        val validationError = when {
            itemName.isEmpty() -> UiText.StringResourceText(Res.string.materials_validation_item_empty)
            itemName.length > MAX_MATERIAL_ITEM_LENGTH -> UiText.StringResourceText(
                Res.string.materials_validation_item_too_long,
                listOf(MAX_MATERIAL_ITEM_LENGTH)
            )
            quantityNote.length > MAX_MATERIAL_NOTE_LENGTH -> UiText.StringResourceText(
                Res.string.materials_validation_quantity_too_long,
                listOf(MAX_MATERIAL_NOTE_LENGTH)
            )
            else -> null
        }

        if (validationError != null) {
            _uiState.update { it.copy(materialValidationError = validationError) }
            return
        }

        stateHolder.updateMaterialDraft(stageId = details.project?.mainStage?.id)
        viewModelScope.launch {
            when (val result = stateHolder.submitMaterialRequest()) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            details = stateHolder.state.value,
                            isReportMaterialSheetVisible = false,
                            materialValidationError = null
                        )
                    }
                    emitSuccess(Res.string.snackbar_material_created)
                    _projectMutatedEvents.tryEmit(Unit)
                }
                is ApiResult.Failure -> {
                    _uiState.update { it.copy(details = stateHolder.state.value) }
                    handleStaleConflictIfNeeded(result.error)
                }
            }
        }
    }

    fun updateMaterialRequestStatus(request: MaterialRequest, targetStatus: MaterialRequestStatus) {
        val details = stateHolder.state.value
        if (targetStatus !in details.permissions.allowedMaterialRequestTransitions(request)) return
        if (details.isMutating) return

        viewModelScope.launch {
            when (val result = stateHolder.updateMaterialRequestStatus(request.id, targetStatus)) {
                is ApiResult.Success -> {
                    emitSuccess(Res.string.snackbar_material_status_updated)
                    _projectMutatedEvents.tryEmit(Unit)
                }
                is ApiResult.Failure -> handleMutationError(result.error)
            }
        }
    }

    // --- Comments (with Idempotency-Key preservation) ---

    fun onCommentDraftChanged(value: String) {
        stateHolder.updateCommentDraft(value)
        _uiState.update {
            it.copy(details = stateHolder.state.value, commentValidationError = null)
        }
    }

    fun submitComment() {
        val details = stateHolder.state.value
        if (!details.permissions.canAddComment) return
        val draft = details.commentDraft
        if (draft.isSubmitting) return

        val content = draft.content.trim()
        val validationError = when {
            content.isEmpty() -> UiText.StringResourceText(Res.string.comments_validation_empty)
            content.length > MAX_COMMENT_LENGTH -> UiText.StringResourceText(
                Res.string.comments_validation_too_long,
                listOf(MAX_COMMENT_LENGTH)
            )
            else -> null
        }

        if (validationError != null) {
            _uiState.update { it.copy(commentValidationError = validationError) }
            return
        }

        viewModelScope.launch {
            when (val result = stateHolder.submitComment()) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            details = stateHolder.state.value,
                            commentValidationError = null
                        )
                    }
                    emitSuccess(Res.string.snackbar_comment_created)
                }
                is ApiResult.Failure -> {
                    _uiState.update { it.copy(details = stateHolder.state.value) }
                    handleStaleConflictIfNeeded(result.error)
                }
            }
        }
    }

    // --- Attachments ---

    fun prepareAttachmentPick(type: AttachmentType): List<String>? {
        val details = stateHolder.state.value
        val allowed = if (type == AttachmentType.PLAN_PDF) {
            details.permissions.canUploadPlanPdf
        } else {
            details.permissions.canUploadPhoto
        }
        if (!allowed || details.isUploadingAttachment) return null

        if (!_uiState.value.isFilePickerSupported) {
            emitError(UiText.StringResourceText(Res.string.attachments_pick_failed_unsupported))
            return null
        }

        _uiState.update { it.copy(pendingAttachmentUploadType = type) }
        return allowedMimeTypesFor(type)
    }

    fun handleAttachmentPickResult(result: AttachmentPickResult) {
        val type = _uiState.value.pendingAttachmentUploadType
        _uiState.update { it.copy(pendingAttachmentUploadType = null) }

        when (result) {
            AttachmentPickResult.Cancelled -> return
            is AttachmentPickResult.Failed -> {
                val messageRes = when (result.reason) {
                    AttachmentPickFailureReason.FILE_TOO_LARGE -> Res.string.attachments_validation_too_large
                    AttachmentPickFailureReason.EMPTY_FILE -> Res.string.attachments_validation_empty
                    AttachmentPickFailureReason.READ_FAILED -> Res.string.attachments_pick_failed_read
                    AttachmentPickFailureReason.UNSUPPORTED_PLATFORM ->
                        Res.string.attachments_pick_failed_unsupported
                }
                emitError(UiText.StringResourceText(messageRes))
            }
            is AttachmentPickResult.Selected -> {
                if (type == null) return
                val details = stateHolder.state.value
                val allowed = if (type == AttachmentType.PLAN_PDF) {
                    details.permissions.canUploadPlanPdf
                } else {
                    details.permissions.canUploadPhoto
                }
                if (!allowed) return

                val validationFailure = validateAttachmentPayload(type, result.payload)
                if (validationFailure != null) {
                    val messageRes = when (validationFailure) {
                        AttachmentValidationFailure.EMPTY_FILE -> Res.string.attachments_validation_empty
                        AttachmentValidationFailure.FILE_TOO_LARGE -> Res.string.attachments_validation_too_large
                        AttachmentValidationFailure.UNSUPPORTED_MIME_TYPE -> Res.string.attachments_validation_mime
                        AttachmentValidationFailure.INVALID_FILE_SIGNATURE ->
                            Res.string.attachments_validation_signature
                    }
                    emitError(UiText.StringResourceText(messageRes))
                    return
                }

                viewModelScope.launch {
                    when (
                        val uploadResult = stateHolder.uploadAttachment(
                            type = type,
                            payload = result.payload,
                            stageId = details.project?.mainStage?.id
                        )
                    ) {
                        is ApiResult.Success -> emitSuccess(Res.string.snackbar_attachment_uploaded)
                        is ApiResult.Failure -> handleMutationError(uploadResult.error)
                    }
                }
            }
        }
    }

    fun openAttachment(attachment: AttachmentItem) {
        if (attachment.mimeType.startsWith("image/", ignoreCase = true)) {
            _uiState.update { it.copy(photoPreviewAttachment = attachment) }
        } else {
            openAttachmentExternally(attachment)
        }
    }

    fun dismissPhotoPreview() {
        _uiState.update { it.copy(photoPreviewAttachment = null) }
    }

    fun openAttachmentExternally(attachment: AttachmentItem) {
        if (!claimSubmission(
                isAlreadySubmitting = { it.openingAttachmentId != null },
                markSubmitting = { copy(openingAttachmentId = attachment.id) }
            )
        ) {
            return
        }

        viewModelScope.launch {
            try {
                when (val downloadResult = stateHolder.downloadAttachment(attachment.id)) {
                    is ApiResult.Success -> {
                        val openResult = platformFileBridge.openDownloadedAttachment(
                            attachmentId = attachment.id,
                            downloadedAttachment = downloadResult.data,
                            fallbackFileName = attachment.fileName,
                            fallbackMimeType = attachment.mimeType
                        )
                        if (openResult is AttachmentOpenResult.Failed) {
                            val messageRes = when (openResult.reason) {
                                AttachmentOpenFailureReason.NO_VIEWER_APP ->
                                    Res.string.attachments_open_failed_no_app
                                AttachmentOpenFailureReason.UNSUPPORTED_MIME_TYPE ->
                                    Res.string.attachments_open_failed_mime
                                AttachmentOpenFailureReason.UNSUPPORTED_PLATFORM ->
                                    Res.string.attachments_open_failed_unsupported
                                AttachmentOpenFailureReason.IO_ERROR ->
                                    Res.string.attachments_open_failed_io
                            }
                            emitError(UiText.StringResourceText(messageRes))
                        }
                    }
                    is ApiResult.Failure -> emitError(downloadResult.error.toUiText())
                }
            } finally {
                _uiState.update { it.copy(openingAttachmentId = null) }
            }
        }
    }

    fun requestDeleteAttachment(attachment: AttachmentItem) {
        if (!stateHolder.state.value.permissions.canDeleteAttachment(attachment)) return
        _uiState.update { it.copy(pendingDeleteAttachment = attachment) }
    }

    fun dismissDeleteAttachmentDialog() {
        _uiState.update { it.copy(pendingDeleteAttachment = null) }
    }

    fun confirmDeleteAttachment() {
        val details = stateHolder.state.value
        val attachment = _uiState.value.pendingDeleteAttachment ?: return
        _uiState.update { it.copy(pendingDeleteAttachment = null) }
        if (!details.permissions.canDeleteAttachment(attachment) || details.isMutating) {
            return
        }

        viewModelScope.launch {
            when (val result = stateHolder.deleteAttachment(attachment.id)) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        if (state.photoPreviewAttachment?.id == attachment.id) {
                            state.copy(photoPreviewAttachment = null)
                        } else {
                            state
                        }
                    }
                    emitSuccess(Res.string.snackbar_attachment_deleted)
                }
                is ApiResult.Failure -> handleMutationError(result.error)
            }
        }
    }

    // --- Helpers ---

    private fun isStatusActionAllowed(
        action: ProjectStatusAction,
        permissions: pl.kamilbaziak.justdoneit.domain.ProjectPermissions
    ): Boolean = when (action) {
        ProjectStatusAction.MARK_DELAYED -> permissions.canMarkDelayed
        ProjectStatusAction.RESUME_FROM_DELAYED -> permissions.canResumeFromDelayed
        ProjectStatusAction.REOPEN_COMPLETED -> permissions.canReopenCompleted
    }

    private inline fun claimSubmission(
        isAlreadySubmitting: (ProjectDetailScreenUiState) -> Boolean,
        markSubmitting: ProjectDetailScreenUiState.() -> ProjectDetailScreenUiState
    ): Boolean {
        var claimed = false
        _uiState.update { state ->
            if (isAlreadySubmitting(state)) {
                claimed = false
                state
            } else {
                claimed = true
                state.markSubmitting()
            }
        }
        return claimed
    }

    private fun updateEditSheet(transform: EditProjectSheetState.() -> EditProjectSheetState) {
        _uiState.update { current ->
            current.copy(
                editProjectSheet = current.editProjectSheet.transform().copy(
                    validationError = null,
                    submitError = null
                )
            )
        }
    }

    private fun handleMutationError(error: ApiError) {
        emitError(error.toUiText())
        handleStaleConflictIfNeeded(error)
    }

    private fun handleStaleConflictIfNeeded(error: ApiError) {
        val isStaleStateConflict = error is ApiError.Http && (
            error.statusCode == 403 ||
                error.statusCode == 404 ||
                error.code == ApiErrorCodes.PROJECT_CLOSED ||
                error.code == ApiErrorCodes.STAGE_ALREADY_CLAIMED ||
                error.code == ApiErrorCodes.PROJECT_NOT_IN_POOL ||
                error.code == ApiErrorCodes.STAGE_ALREADY_COMPLETED ||
                error.code == ApiErrorCodes.INVALID_STATUS_TRANSITION ||
                error.code == ApiErrorCodes.INVALID_STAGE_TRANSITION ||
                error.code == ApiErrorCodes.INVALID_MATERIAL_REQUEST_TRANSITION
            )
        if (isStaleStateConflict) {
            viewModelScope.launch {
                stateHolder.loadAll()
                _projectMutatedEvents.tryEmit(Unit)
            }
        }
    }

    private fun emitSuccess(resource: StringResource) {
        _snackbarEvents.tryEmit(
            ProjectDetailSnackbarEvent(
                message = UiText.StringResourceText(resource),
                tone = SnackbarTone.SUCCESS
            )
        )
    }

    private fun emitError(message: UiText) {
        _snackbarEvents.tryEmit(
            ProjectDetailSnackbarEvent(
                message = message,
                tone = SnackbarTone.ERROR
            )
        )
    }
}

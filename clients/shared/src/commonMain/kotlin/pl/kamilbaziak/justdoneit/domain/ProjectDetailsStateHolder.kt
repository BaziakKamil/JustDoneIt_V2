package pl.kamilbaziak.justdoneit.domain

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.plusAssign
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import pl.kamilbaziak.justdoneit.data.AttachmentsRepository
import pl.kamilbaziak.justdoneit.data.MaterialsAndCommentsRepository
import pl.kamilbaziak.justdoneit.data.ProjectsRepository
import pl.kamilbaziak.justdoneit.model.AttachmentItem
import pl.kamilbaziak.justdoneit.model.AttachmentType
import pl.kamilbaziak.justdoneit.model.AttachmentUploadPayload
import pl.kamilbaziak.justdoneit.model.ChangeProjectStatusRequest
import pl.kamilbaziak.justdoneit.model.DownloadedAttachment
import pl.kamilbaziak.justdoneit.model.MaterialRequest
import pl.kamilbaziak.justdoneit.model.MaterialRequestStatus
import pl.kamilbaziak.justdoneit.model.ProjectComment
import pl.kamilbaziak.justdoneit.model.ProjectDetails
import pl.kamilbaziak.justdoneit.model.ProjectStatus
import pl.kamilbaziak.justdoneit.model.StageAssignment
import pl.kamilbaziak.justdoneit.model.StageDetails
import pl.kamilbaziak.justdoneit.model.UpdateProjectRequest
import pl.kamilbaziak.justdoneit.model.UpdateStageRequest
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiErrorCodes
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.network.IdempotencyKeyGenerator
import pl.kamilbaziak.justdoneit.network.UuidIdempotencyKeyGenerator

data class MaterialRequestDraftState(
    val itemName: String = "",
    val quantityNote: String = "",
    val stageId: String? = null,
    val pendingIdempotencyKey: String? = null,
    val isSubmitting: Boolean = false,
    val error: ApiError? = null
) {
    val canRetry: Boolean
        get() = error != null && itemName.isNotBlank() && !isSubmitting
}

data class CommentDraftState(
    val content: String = "",
    val pendingIdempotencyKey: String? = null,
    val isSubmitting: Boolean = false,
    val error: ApiError? = null
) {
    val canRetry: Boolean
        get() = error != null && content.isNotBlank() && !isSubmitting
}

data class ProjectDetailsUiState(
    val projectId: String,
    val project: ProjectDetails? = null,
    val permissions: ProjectPermissions = ProjectPermissions(),
    val isLoading: Boolean = false,
    val isMutating: Boolean = false,
    val error: ApiError? = null,
    val actionError: ApiError? = null,
    val materialRequests: List<MaterialRequest> = emptyList(),
    val materialsTotalCount: Long = 0L,
    val isLoadingMaterials: Boolean = false,
    val materialsError: ApiError? = null,
    val materialDraft: MaterialRequestDraftState = MaterialRequestDraftState(),
    val comments: List<ProjectComment> = emptyList(),
    val commentsTotalCount: Long = 0L,
    val isLoadingComments: Boolean = false,
    val commentsError: ApiError? = null,
    val commentDraft: CommentDraftState = CommentDraftState(),
    val attachments: List<AttachmentItem> = emptyList(),
    val attachmentsTotalCount: Long = 0L,
    val isLoadingAttachments: Boolean = false,
    val attachmentsError: ApiError? = null,
    val isUploadingAttachment: Boolean = false
)

@OptIn(ExperimentalAtomicApi::class)
class ProjectDetailsStateHolder(
    val projectId: String,
    private val projectsRepository: ProjectsRepository,
    private val materialsAndCommentsRepository: MaterialsAndCommentsRepository,
    private val attachmentsRepository: AttachmentsRepository,
    private val idempotencyKeyGenerator: IdempotencyKeyGenerator = UuidIdempotencyKeyGenerator,
    private val currentUserProvider: () -> UserProfile? = { null },
    private val sessionGenerationProvider: () -> Long = { 0L },
    private val onPasswordChangeRequired: (Long) -> Unit = {}
) {
    private val _state = MutableStateFlow(ProjectDetailsUiState(projectId = projectId))
    val state: StateFlow<ProjectDetailsUiState> = _state.asStateFlow()

    private val projectSequence = AtomicLong(0L)
    private val materialsSequence = AtomicLong(0L)
    private val commentsSequence = AtomicLong(0L)
    private val attachmentsSequence = AtomicLong(0L)
    private val activeMutations = AtomicInt(0)

    fun syncPermissions() {
        _state.update { current ->
            current.copy(permissions = ProjectPermissions.evaluate(currentUserProvider(), current.project))
        }
    }

    /**
     * Loads project details first and only fetches participant-only resource tabs
     * (`material-requests`, `comments`, `attachments`) when the current user is a manager
     * or actively assigned participant — preventing guaranteed `403 FORBIDDEN` calls on
     * unclaimed `POOL` projects.
     */
    suspend fun loadAll(): ApiResult<ProjectDetails> {
        val projectResult = refreshProject()
        if (projectResult is ApiResult.Success) {
            if (_state.value.permissions.canViewProjectResources) {
                loadResourceTabsConcurrently()
            } else {
                clearResourceTabs()
            }
        }
        return projectResult
    }

    suspend fun refreshProject(): ApiResult<ProjectDetails> =
        fetchProjectDetails(showLoading = true, propagateErrorToTopLevel = true)

    suspend fun refreshMaterialRequests(
        status: MaterialRequestStatus? = null
    ): ApiResult<List<MaterialRequest>> {
        val sequence = materialsSequence.addAndFetch(1L)
        val requestGeneration = sessionGenerationProvider()
        _state.update { it.copy(isLoadingMaterials = true, materialsError = null) }

        val result = try {
            materialsAndCommentsRepository.listMaterialRequests(
                projectId = projectId,
                status = status,
                page = 0,
                size = TAB_PAGE_SIZE
            )
        } catch (e: CancellationException) {
            if (sequence == materialsSequence.load()) {
                _state.update { it.copy(isLoadingMaterials = false) }
            }
            throw e
        }

        if (sequence != materialsSequence.load()) {
            return ApiResult.Success(_state.value.materialRequests)
        }

        return when (result) {
            is ApiResult.Success -> {
                _state.update {
                    it.copy(
                        materialRequests = result.data.content,
                        materialsTotalCount = result.data.totalElements,
                        isLoadingMaterials = false,
                        materialsError = null
                    )
                }
                ApiResult.Success(result.data.content)
            }
            is ApiResult.Failure -> {
                result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
                _state.update {
                    it.copy(isLoadingMaterials = false, materialsError = result.error)
                }
                result
            }
        }
    }

    suspend fun refreshComments(): ApiResult<List<ProjectComment>> {
        val sequence = commentsSequence.addAndFetch(1L)
        val requestGeneration = sessionGenerationProvider()
        _state.update { it.copy(isLoadingComments = true, commentsError = null) }

        val result = try {
            materialsAndCommentsRepository.listComments(
                projectId = projectId,
                page = 0,
                size = TAB_PAGE_SIZE
            )
        } catch (e: CancellationException) {
            if (sequence == commentsSequence.load()) {
                _state.update { it.copy(isLoadingComments = false) }
            }
            throw e
        }

        if (sequence != commentsSequence.load()) {
            return ApiResult.Success(_state.value.comments)
        }

        return when (result) {
            is ApiResult.Success -> {
                _state.update {
                    it.copy(
                        comments = result.data.content,
                        commentsTotalCount = result.data.totalElements,
                        isLoadingComments = false,
                        commentsError = null
                    )
                }
                ApiResult.Success(result.data.content)
            }
            is ApiResult.Failure -> {
                result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
                _state.update {
                    it.copy(isLoadingComments = false, commentsError = result.error)
                }
                result
            }
        }
    }

    suspend fun refreshAttachments(
        type: AttachmentType? = null
    ): ApiResult<List<AttachmentItem>> {
        val sequence = attachmentsSequence.addAndFetch(1L)
        val requestGeneration = sessionGenerationProvider()
        _state.update { it.copy(isLoadingAttachments = true, attachmentsError = null) }

        val result = try {
            attachmentsRepository.listAttachments(
                projectId = projectId,
                type = type,
                page = 0,
                size = TAB_PAGE_SIZE
            )
        } catch (e: CancellationException) {
            if (sequence == attachmentsSequence.load()) {
                _state.update { it.copy(isLoadingAttachments = false) }
            }
            throw e
        }

        if (sequence != attachmentsSequence.load()) {
            return ApiResult.Success(_state.value.attachments)
        }

        return when (result) {
            is ApiResult.Success -> {
                _state.update {
                    it.copy(
                        attachments = result.data.content,
                        attachmentsTotalCount = result.data.totalElements,
                        isLoadingAttachments = false,
                        attachmentsError = null
                    )
                }
                ApiResult.Success(result.data.content)
            }
            is ApiResult.Failure -> {
                result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
                _state.update {
                    it.copy(isLoadingAttachments = false, attachmentsError = result.error)
                }
                result
            }
        }
    }

    suspend fun claimStage(stageId: String): ApiResult<StageAssignment> =
        runMutation {
            val result = projectsRepository.claimStage(projectId, stageId)
            if (result is ApiResult.Success) {
                reloadProjectSilently()
                if (_state.value.permissions.canViewProjectResources) {
                    loadResourceTabsConcurrently()
                }
            }
            result
        }

    suspend fun startStage(stageId: String): ApiResult<StageDetails> =
        runMutation {
            val result = projectsRepository.startStage(projectId, stageId)
            if (result is ApiResult.Success) {
                projectSequence += 1L
                replaceStage(result.data)
                reloadProjectSilently()
            }
            result
        }

    suspend fun completeStage(
        stageId: String,
        completionSummary: String? = null
    ): ApiResult<StageDetails> =
        runMutation {
            val result = projectsRepository.completeStage(projectId, stageId, completionSummary)
            if (result is ApiResult.Success) {
                projectSequence += 1L
                replaceStage(result.data)
                reloadProjectSilently()
            }
            result
        }

    suspend fun updateStage(
        stageId: String,
        request: UpdateStageRequest
    ): ApiResult<StageDetails> =
        runMutation {
            val result = projectsRepository.updateStage(projectId, stageId, request)
            if (result is ApiResult.Success) {
                projectSequence += 1L
                replaceStage(result.data)
            }
            result
        }

    suspend fun assignUsers(
        stageId: String,
        userIds: List<String>
    ): ApiResult<List<StageAssignment>> =
        runMutation {
            val result = projectsRepository.assignUsers(projectId, stageId, userIds)
            if (result is ApiResult.Success) {
                reloadProjectSilently()
            }
            result
        }

    suspend fun unassignUser(
        stageId: String,
        userId: String
    ): ApiResult<Unit> =
        runMutation {
            val result = projectsRepository.unassignUser(projectId, stageId, userId)
            if (result is ApiResult.Success) {
                reloadProjectSilently()
            }
            result
        }

    suspend fun updateProject(request: UpdateProjectRequest): ApiResult<ProjectDetails> =
        runMutation {
            val result = projectsRepository.updateProject(projectId, request)
            if (result is ApiResult.Success) {
                projectSequence += 1L
                applyProjectDetails(result.data)
            }
            result
        }

    suspend fun markDelayed(reason: String? = null): ApiResult<ProjectDetails> =
        changeProjectStatus(
            ChangeProjectStatusRequest(
                status = ProjectStatus.DELAYED,
                reason = reason?.trim()?.takeIf { it.isNotEmpty() }
            )
        )

    suspend fun resumeFromDelayed(reason: String? = null): ApiResult<ProjectDetails> {
        val targetStatus = _state.value.permissions.resumeStatusFromDelayed ?: ProjectStatus.IN_PROGRESS
        return changeProjectStatus(
            ChangeProjectStatusRequest(
                status = targetStatus,
                reason = reason?.trim()?.takeIf { it.isNotEmpty() }
            )
        )
    }

    suspend fun reopenCompleted(
        reason: String? = null,
        stageId: String? = null
    ): ApiResult<ProjectDetails> =
        changeProjectStatus(
            ChangeProjectStatusRequest(
                status = ProjectStatus.IN_PROGRESS,
                reason = reason?.trim()?.takeIf { it.isNotEmpty() },
                stageId = stageId
            )
        )

    suspend fun closeProject(closureReason: String): ApiResult<ProjectDetails> =
        runMutation {
            val result = projectsRepository.closeProject(projectId, closureReason)
            if (result is ApiResult.Success) {
                projectSequence += 1L
                applyProjectDetails(result.data)
            }
            result
        }

    suspend fun changeProjectStatus(
        request: ChangeProjectStatusRequest
    ): ApiResult<ProjectDetails> =
        runMutation {
            val result = projectsRepository.changeProjectStatus(projectId, request)
            if (result is ApiResult.Success) {
                projectSequence += 1L
                applyProjectDetails(result.data)
            }
            result
        }

    /**
     * Updates the material shortage form draft. Ignored while a submission is in-flight so
     * concurrent edits cannot corrupt an active `Idempotency-Key`. Changing any payload field
     * invalidates any previously generated `pendingIdempotencyKey`.
     */
    fun updateMaterialDraft(
        itemName: String? = null,
        quantityNote: String? = null,
        stageId: String? = null,
        clearStageId: Boolean = false
    ) {
        _state.update { current ->
            val prev = current.materialDraft
            if (prev.isSubmitting || current.project?.isClosed == true) {
                return@update current
            }
            val nextItemName = itemName ?: prev.itemName
            val nextQuantityNote = quantityNote ?: prev.quantityNote
            val nextStageId = when {
                clearStageId -> null
                stageId != null -> stageId
                else -> prev.stageId
            }
            val payloadChanged = prev.itemName != nextItemName ||
                prev.quantityNote != nextQuantityNote ||
                prev.stageId != nextStageId
            current.copy(
                materialDraft = prev.copy(
                    itemName = nextItemName,
                    quantityNote = nextQuantityNote,
                    stageId = nextStageId,
                    pendingIdempotencyKey = if (payloadChanged) null else prev.pendingIdempotencyKey,
                    error = if (payloadChanged) null else prev.error
                )
            )
        }
    }

    /**
     * Atomically claims and submits the material shortage draft with an `Idempotency-Key`.
     * Preserves both draft text and `Idempotency-Key` across transient failures and coroutine
     * cancellation so `Retry` safely deduplicates on the backend.
     */
    suspend fun submitMaterialRequest(): ApiResult<MaterialRequest> {
        if (_state.value.project?.isClosed == true) {
            return projectClosedFailure()
        }

        var snapshot: MaterialRequestDraftState? = null
        var idempotencyKey = ""
        _state.update { current ->
            val draft = current.materialDraft
            if (draft.isSubmitting) {
                snapshot = null
                idempotencyKey = ""
                current
            } else {
                val key = draft.pendingIdempotencyKey ?: idempotencyKeyGenerator.generate()
                snapshot = draft
                idempotencyKey = key
                current.copy(
                    materialDraft = draft.copy(
                        pendingIdempotencyKey = key,
                        isSubmitting = true,
                        error = null
                    )
                )
            }
        }
        val claimedDraft = snapshot
            ?: return ApiResult.Failure(ApiError.Unexpected("Material request submission already in progress"))

        val requestGeneration = sessionGenerationProvider()
        val result = try {
            materialsAndCommentsRepository.createMaterialRequest(
                projectId = projectId,
                itemName = claimedDraft.itemName,
                quantityNote = claimedDraft.quantityNote,
                stageId = claimedDraft.stageId,
                idempotencyKey = idempotencyKey
            )
        } catch (e: CancellationException) {
            _state.update { current ->
                current.copy(
                    materialDraft = current.materialDraft.copy(
                        isSubmitting = false,
                        pendingIdempotencyKey = idempotencyKey
                    )
                )
            }
            throw e
        }

        return when (result) {
            is ApiResult.Success -> {
                val created = result.data
                _state.update { current ->
                    val alreadyPresent = current.materialRequests.any { it.id == created.id }
                    val updatedList = listOf(created) + current.materialRequests.filterNot { it.id == created.id }
                    current.copy(
                        materialRequests = updatedList,
                        materialsTotalCount = if (alreadyPresent) current.materialsTotalCount else current.materialsTotalCount + 1L,
                        materialDraft = MaterialRequestDraftState()
                    )
                }
                result
            }
            is ApiResult.Failure -> {
                result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
                val keepKey = result.error.shouldPreserveIdempotencyKey()
                _state.update { current ->
                    current.copy(
                        materialDraft = current.materialDraft.copy(
                            isSubmitting = false,
                            pendingIdempotencyKey = if (keepKey) idempotencyKey else null,
                            error = result.error
                        )
                    )
                }
                result
            }
        }
    }

    suspend fun updateMaterialRequestStatus(
        requestId: String,
        status: MaterialRequestStatus
    ): ApiResult<MaterialRequest> =
        runMutation {
            val result = materialsAndCommentsRepository.updateMaterialRequestStatus(
                projectId = projectId,
                requestId = requestId,
                status = status
            )
            if (result is ApiResult.Success) {
                val updated = result.data
                _state.update { current ->
                    current.copy(
                        materialRequests = current.materialRequests.map { item ->
                            if (item.id == updated.id) updated else item
                        }
                    )
                }
            }
            result
        }

    /**
     * Updates the comment draft. Ignored while a submission is in-flight or project is closed.
     * Changing the text invalidates any pending `Idempotency-Key`.
     */
    fun updateCommentDraft(content: String) {
        _state.update { current ->
            val prev = current.commentDraft
            if (prev.isSubmitting || current.project?.isClosed == true) {
                return@update current
            }
            val changed = prev.content != content
            current.copy(
                commentDraft = prev.copy(
                    content = content,
                    pendingIdempotencyKey = if (changed) null else prev.pendingIdempotencyKey,
                    error = if (changed) null else prev.error
                )
            )
        }
    }

    /**
     * Atomically claims and submits the comment draft with an `Idempotency-Key`.
     * Preserves both content and `Idempotency-Key` across transient failures and cancellation.
     */
    suspend fun submitComment(): ApiResult<ProjectComment> {
        if (_state.value.project?.isClosed == true) {
            return projectClosedFailure()
        }

        var snapshot: CommentDraftState? = null
        var idempotencyKey = ""
        _state.update { current ->
            val draft = current.commentDraft
            if (draft.isSubmitting) {
                snapshot = null
                idempotencyKey = ""
                current
            } else {
                val key = draft.pendingIdempotencyKey ?: idempotencyKeyGenerator.generate()
                snapshot = draft
                idempotencyKey = key
                current.copy(
                    commentDraft = draft.copy(
                        pendingIdempotencyKey = key,
                        isSubmitting = true,
                        error = null
                    )
                )
            }
        }
        val claimedDraft = snapshot
            ?: return ApiResult.Failure(ApiError.Unexpected("Comment submission already in progress"))

        val requestGeneration = sessionGenerationProvider()
        val result = try {
            materialsAndCommentsRepository.createComment(
                projectId = projectId,
                content = claimedDraft.content,
                idempotencyKey = idempotencyKey
            )
        } catch (e: CancellationException) {
            _state.update { current ->
                current.copy(
                    commentDraft = current.commentDraft.copy(
                        isSubmitting = false,
                        pendingIdempotencyKey = idempotencyKey
                    )
                )
            }
            throw e
        }

        return when (result) {
            is ApiResult.Success -> {
                val created = result.data
                _state.update { current ->
                    val alreadyPresent = current.comments.any { it.id == created.id }
                    val updatedList = listOf(created) + current.comments.filterNot { it.id == created.id }
                    current.copy(
                        comments = updatedList,
                        commentsTotalCount = if (alreadyPresent) current.commentsTotalCount else current.commentsTotalCount + 1L,
                        commentDraft = CommentDraftState()
                    )
                }
                result
            }
            is ApiResult.Failure -> {
                result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
                val keepKey = result.error.shouldPreserveIdempotencyKey()
                _state.update { current ->
                    current.copy(
                        commentDraft = current.commentDraft.copy(
                            isSubmitting = false,
                            pendingIdempotencyKey = if (keepKey) idempotencyKey else null,
                            error = result.error
                        )
                    )
                }
                result
            }
        }
    }

    suspend fun uploadAttachment(
        type: AttachmentType,
        payload: AttachmentUploadPayload,
        stageId: String? = null
    ): ApiResult<AttachmentItem> {
        if (_state.value.project?.isClosed == true) {
            return projectClosedFailure()
        }
        var claimed = false
        _state.update { current ->
            if (current.isUploadingAttachment) {
                claimed = false
                current
            } else {
                claimed = true
                current.copy(isUploadingAttachment = true, actionError = null)
            }
        }
        if (!claimed) {
            return ApiResult.Failure(ApiError.Unexpected("Attachment upload already in progress"))
        }

        val requestGeneration = sessionGenerationProvider()
        val result = try {
            attachmentsRepository.uploadAttachment(
                projectId = projectId,
                type = type,
                payload = payload,
                stageId = stageId
            )
        } catch (e: CancellationException) {
            _state.update { it.copy(isUploadingAttachment = false) }
            throw e
        }

        return when (result) {
            is ApiResult.Success -> {
                val uploaded = result.data
                _state.update { current ->
                    val alreadyPresent = current.attachments.any { it.id == uploaded.id }
                    current.copy(
                        attachments = listOf(uploaded) + current.attachments.filterNot { it.id == uploaded.id },
                        attachmentsTotalCount = if (alreadyPresent) current.attachmentsTotalCount else current.attachmentsTotalCount + 1L,
                        isUploadingAttachment = false,
                        actionError = null
                    )
                }
                result
            }
            is ApiResult.Failure -> {
                result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
                _state.update { it.copy(isUploadingAttachment = false, actionError = result.error) }
                result
            }
        }
    }

    suspend fun downloadAttachment(attachmentId: String): ApiResult<DownloadedAttachment> {
        val requestGeneration = sessionGenerationProvider()
        val result = attachmentsRepository.downloadAttachment(projectId, attachmentId)
        if (result is ApiResult.Failure) {
            result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
            _state.update { it.copy(actionError = result.error) }
        }
        return result
    }

    suspend fun deleteAttachment(attachmentId: String): ApiResult<Unit> =
        runMutation {
            val result = attachmentsRepository.deleteAttachment(projectId, attachmentId)
            if (result is ApiResult.Success) {
                _state.update { current ->
                    val existed = current.attachments.any { it.id == attachmentId }
                    current.copy(
                        attachments = current.attachments.filterNot { it.id == attachmentId },
                        attachmentsTotalCount = if (existed) {
                            (current.attachmentsTotalCount - 1L).coerceAtLeast(0L)
                        } else {
                            current.attachmentsTotalCount
                        }
                    )
                }
            }
            result
        }

    fun clearActionError() {
        _state.update { it.copy(actionError = null) }
    }

    fun clearError() {
        _state.update {
            it.copy(
                error = null,
                actionError = null,
                materialsError = null,
                commentsError = null,
                attachmentsError = null
            )
        }
    }

    private suspend fun loadResourceTabsConcurrently() = coroutineScope {
        val materialsDeferred = async { refreshMaterialRequests() }
        val commentsDeferred = async { refreshComments() }
        val attachmentsDeferred = async { refreshAttachments() }
        materialsDeferred.await()
        commentsDeferred.await()
        attachmentsDeferred.await()
    }

    private fun clearResourceTabs() {
        materialsSequence += 1L
        commentsSequence += 1L
        attachmentsSequence += 1L
        _state.update {
            it.copy(
                materialRequests = emptyList(),
                materialsTotalCount = 0L,
                isLoadingMaterials = false,
                materialsError = null,
                comments = emptyList(),
                commentsTotalCount = 0L,
                isLoadingComments = false,
                commentsError = null,
                attachments = emptyList(),
                attachmentsTotalCount = 0L,
                isLoadingAttachments = false,
                attachmentsError = null
            )
        }
    }

    private suspend fun reloadProjectSilently(): ApiResult<ProjectDetails> =
        fetchProjectDetails(showLoading = false, propagateErrorToTopLevel = false)

    private suspend fun fetchProjectDetails(
        showLoading: Boolean,
        propagateErrorToTopLevel: Boolean
    ): ApiResult<ProjectDetails> {
        val sequence = projectSequence.addAndFetch(1L)
        val requestGeneration = sessionGenerationProvider()
        if (showLoading) {
            _state.update { it.copy(isLoading = true, error = null) }
        }

        val result = try {
            projectsRepository.getProjectDetails(projectId)
        } catch (e: CancellationException) {
            if (showLoading && sequence == projectSequence.load()) {
                _state.update { it.copy(isLoading = false) }
            }
            throw e
        }

        if (sequence != projectSequence.load()) {
            val latest = _state.value.project
            return if (latest != null) ApiResult.Success(latest) else result
        }

        return when (result) {
            is ApiResult.Success -> {
                applyProjectDetails(result.data)
                result
            }
            is ApiResult.Failure -> {
                result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
                if (propagateErrorToTopLevel) {
                    _state.update { it.copy(isLoading = false, error = result.error) }
                } else if (showLoading) {
                    _state.update { it.copy(isLoading = false) }
                }
                result
            }
        }
    }

    private fun applyProjectDetails(details: ProjectDetails) {
        _state.update { current ->
            current.copy(
                project = details,
                permissions = ProjectPermissions.evaluate(currentUserProvider(), details),
                isLoading = false,
                error = null,
                materialDraft = if (details.isClosed) MaterialRequestDraftState() else current.materialDraft,
                commentDraft = if (details.isClosed) CommentDraftState() else current.commentDraft
            )
        }
    }

    private fun replaceStage(stage: StageDetails) {
        _state.update { current ->
            val project = current.project ?: return@update current
            val updatedProject = project.copy(
                stages = project.stages.map { existing ->
                    if (existing.id == stage.id) stage else existing
                }
            )
            current.copy(
                project = updatedProject,
                permissions = ProjectPermissions.evaluate(currentUserProvider(), updatedProject)
            )
        }
    }

    private suspend inline fun <T> runMutation(
        block: () -> ApiResult<T>
    ): ApiResult<T> {
        if (_state.value.project?.isClosed == true) {
            return projectClosedFailure()
        }
        val requestGeneration = sessionGenerationProvider()
        activeMutations += 1
        _state.update { it.copy(isMutating = true, actionError = null) }

        val result = try {
            block()
        } catch (throwable: Throwable) {
            val remaining = activeMutations.addAndFetch(-1).coerceAtLeast(0)
            _state.update { it.copy(isMutating = remaining > 0) }
            throw throwable
        }

        val remaining = activeMutations.addAndFetch(-1).coerceAtLeast(0)
        return when (result) {
            is ApiResult.Success -> {
                _state.update { it.copy(isMutating = remaining > 0) }
                result
            }
            is ApiResult.Failure -> {
                result.error.handleGlobalSessionSignal(requestGeneration, onPasswordChangeRequired)
                _state.update { it.copy(isMutating = remaining > 0, actionError = result.error) }
                result
            }
        }
    }

    private fun projectClosedFailure(): ApiResult.Failure {
        val error = ApiError.Http(
            statusCode = HTTP_CONFLICT,
            code = ApiErrorCodes.PROJECT_CLOSED,
            title = "Conflict",
            detail = "Closed projects are read-only and cannot be modified"
        )
        _state.update { it.copy(actionError = error) }
        return ApiResult.Failure(error)
    }

    private companion object {
        const val TAB_PAGE_SIZE = 50
    }
}

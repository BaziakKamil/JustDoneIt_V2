/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.viewmodel

import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.close_project_validation_reason_empty
import justdoneit.shared.generated.resources.edit_project_validation_date_order
import justdoneit.shared.generated.resources.snackbar_attachment_deleted
import justdoneit.shared.generated.resources.snackbar_attachment_uploaded
import justdoneit.shared.generated.resources.snackbar_material_created
import justdoneit.shared.generated.resources.snackbar_project_closed
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import pl.kamilbaziak.justdoneit.data.AttachmentsRepository
import pl.kamilbaziak.justdoneit.data.MaterialsAndCommentsRepository
import pl.kamilbaziak.justdoneit.data.ProjectsRepository
import pl.kamilbaziak.justdoneit.data.UsersRepository
import pl.kamilbaziak.justdoneit.domain.ProjectDetailsStateHolder
import pl.kamilbaziak.justdoneit.domain.TeamStateHolder
import pl.kamilbaziak.justdoneit.model.AssignmentSource
import pl.kamilbaziak.justdoneit.model.AttachmentItem
import pl.kamilbaziak.justdoneit.model.AttachmentType
import pl.kamilbaziak.justdoneit.model.AttachmentUploadPayload
import pl.kamilbaziak.justdoneit.model.ChangeProjectStatusRequest
import pl.kamilbaziak.justdoneit.model.CreateProjectRequest
import pl.kamilbaziak.justdoneit.model.CreateUserRequest
import pl.kamilbaziak.justdoneit.model.CreateUserResponse
import pl.kamilbaziak.justdoneit.model.DownloadedAttachment
import pl.kamilbaziak.justdoneit.model.MaterialRequest
import pl.kamilbaziak.justdoneit.model.MaterialRequestStatus
import pl.kamilbaziak.justdoneit.model.PageResponse
import pl.kamilbaziak.justdoneit.model.ProjectComment
import pl.kamilbaziak.justdoneit.model.ProjectCounters
import pl.kamilbaziak.justdoneit.model.ProjectDetails
import pl.kamilbaziak.justdoneit.model.ProjectStatus
import pl.kamilbaziak.justdoneit.model.ProjectSummary
import pl.kamilbaziak.justdoneit.model.ProjectView
import pl.kamilbaziak.justdoneit.model.ResetPasswordResponse
import pl.kamilbaziak.justdoneit.model.StageAssignment
import pl.kamilbaziak.justdoneit.model.StageDetails
import pl.kamilbaziak.justdoneit.model.StageStatus
import pl.kamilbaziak.justdoneit.model.UpdateProjectRequest
import pl.kamilbaziak.justdoneit.model.UpdateStageRequest
import pl.kamilbaziak.justdoneit.model.UpdateUserRequest
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.network.ApiClientConfig
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiErrorCodes
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.network.IdempotencyKeyGenerator
import pl.kamilbaziak.justdoneit.ui.common.UiText
import pl.kamilbaziak.justdoneit.ui.platform.AttachmentOpenResult
import pl.kamilbaziak.justdoneit.ui.platform.AttachmentPickResult
import pl.kamilbaziak.justdoneit.ui.platform.PlatformFileBridge
import pl.kamilbaziak.justdoneit.ui.platform.SnackbarTone
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectDetailTab
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectStatusAction

private class FakeIdempotencyKeys : IdempotencyKeyGenerator {
    private var counter = 0
    override fun generate(): String {
        counter += 1
        return "key-$counter"
    }
}

private class FakeDetailFileBridge : PlatformFileBridge {
    override val isFilePickerSupported: Boolean = true
    var openedAttachmentIds = mutableListOf<String>()
    var clearedCount = 0

    override suspend fun openDownloadedAttachment(
        attachmentId: String,
        downloadedAttachment: DownloadedAttachment,
        fallbackFileName: String,
        fallbackMimeType: String
    ): AttachmentOpenResult {
        openedAttachmentIds += attachmentId
        return AttachmentOpenResult.Opened
    }

    override fun clearCachedAttachments() {
        clearedCount += 1
    }
}

private class FakeDetailProjectsRepo(var project: ProjectDetails) : ProjectsRepository {
    var lastClosedReason: String? = null
    var lastStatusRequest: ChangeProjectStatusRequest? = null
    var lastAssignedIds: List<String> = emptyList()

    override suspend fun listProjects(
        view: ProjectView,
        assignedToMe: Boolean?,
        supervisorId: String?,
        search: String?,
        page: Int,
        size: Int,
        sort: String?
    ): ApiResult<PageResponse<ProjectSummary>> = error("unused")

    override suspend fun createProject(request: CreateProjectRequest): ApiResult<ProjectDetails> = error("unused")

    override suspend fun getProjectDetails(projectId: String): ApiResult<ProjectDetails> =
        ApiResult.Success(project)

    override suspend fun updateProject(projectId: String, request: UpdateProjectRequest): ApiResult<ProjectDetails> {
        project = project.copy(
            title = request.title ?: project.title,
            address = request.address ?: project.address,
            description = request.description ?: project.description
        )
        return ApiResult.Success(project)
    }

    override suspend fun changeProjectStatus(
        projectId: String,
        request: ChangeProjectStatusRequest
    ): ApiResult<ProjectDetails> {
        lastStatusRequest = request
        project = project.copy(status = request.status)
        return ApiResult.Success(project)
    }

    override suspend fun closeProject(projectId: String, closureReason: String): ApiResult<ProjectDetails> {
        lastClosedReason = closureReason
        project = project.copy(
            status = ProjectStatus.CLOSED,
            closureReason = closureReason,
            closedAt = "2026-12-28T18:00:00Z",
            closedByFullName = "Kamil Baziak"
        )
        return ApiResult.Success(project)
    }

    override suspend fun updateStage(
        projectId: String,
        stageId: String,
        request: UpdateStageRequest
    ): ApiResult<StageDetails> {
        val current = project.stages.single()
        val updated = current.copy(toolsToBring = request.toolsToBring ?: current.toolsToBring)
        project = project.copy(stages = listOf(updated))
        return ApiResult.Success(updated)
    }

    override suspend fun claimStage(projectId: String, stageId: String): ApiResult<StageAssignment> = error("unused")

    override suspend fun assignUsers(
        projectId: String,
        stageId: String,
        userIds: List<String>
    ): ApiResult<List<StageAssignment>> {
        lastAssignedIds = userIds
        val stage = project.stages.single()
        val created = userIds.map { userId ->
            StageAssignment(
                id = "a-$userId",
                stageId = stageId,
                userId = userId,
                userFullName = "Worker $userId",
                assignmentSource = AssignmentSource.ASSIGNED
            )
        }
        project = project.copy(stages = listOf(stage.copy(assignments = stage.assignments + created)))
        return ApiResult.Success(created)
    }

    override suspend fun unassignUser(projectId: String, stageId: String, userId: String): ApiResult<Unit> {
        val stage = project.stages.single()
        project = project.copy(
            stages = listOf(stage.copy(assignments = stage.assignments.filterNot { it.userId == userId }))
        )
        return ApiResult.Success(Unit)
    }

    override suspend fun startStage(projectId: String, stageId: String): ApiResult<StageDetails> {
        val stage = project.stages.single().copy(status = StageStatus.IN_PROGRESS)
        project = project.copy(status = ProjectStatus.IN_PROGRESS, stages = listOf(stage))
        return ApiResult.Success(stage)
    }

    override suspend fun completeStage(
        projectId: String,
        stageId: String,
        completionSummary: String?
    ): ApiResult<StageDetails> {
        val stage = project.stages.single().copy(
            status = StageStatus.COMPLETED,
            completionSummary = completionSummary
        )
        project = project.copy(status = ProjectStatus.COMPLETED, stages = listOf(stage))
        return ApiResult.Success(stage)
    }
}

private class FakeDetailMaterialsAndCommentsRepo : MaterialsAndCommentsRepository {
    val materialKeys = mutableListOf<String?>()
    val commentKeys = mutableListOf<String?>()
    var failNextMaterial = false
    var failNextComment = false

    override suspend fun listMaterialRequests(
        projectId: String,
        status: MaterialRequestStatus?,
        page: Int,
        size: Int,
        sort: String?
    ): ApiResult<PageResponse<MaterialRequest>> = ApiResult.Success(
        PageResponse(emptyList(), 0, size, 0, 0)
    )

    override suspend fun createMaterialRequest(
        projectId: String,
        itemName: String,
        quantityNote: String?,
        stageId: String?,
        idempotencyKey: String?
    ): ApiResult<MaterialRequest> {
        materialKeys += idempotencyKey
        if (failNextMaterial) {
            failNextMaterial = false
            return ApiResult.Failure(ApiError.Network("offline"))
        }
        return ApiResult.Success(
            MaterialRequest(
                id = "m-1",
                projectId = projectId,
                stageId = stageId,
                requestedById = "u-admin",
                requestedByFullName = "Kamil Baziak",
                targetSupervisorId = "u-sup",
                itemName = itemName,
                quantityNote = quantityNote,
                status = MaterialRequestStatus.OPEN,
                createdAt = "2026-12-28T12:00:00Z"
            )
        )
    }

    override suspend fun updateMaterialRequestStatus(
        projectId: String,
        requestId: String,
        status: MaterialRequestStatus
    ): ApiResult<MaterialRequest> = ApiResult.Success(
        MaterialRequest(
            id = requestId,
            projectId = projectId,
            requestedById = "u-admin",
            targetSupervisorId = "u-sup",
            itemName = "Klej",
            status = status,
            createdAt = "2026-12-28T12:00:00Z"
        )
    )

    override suspend fun listComments(
        projectId: String,
        page: Int,
        size: Int,
        sort: String?
    ): ApiResult<PageResponse<ProjectComment>> = ApiResult.Success(
        PageResponse(emptyList(), 0, size, 0, 0)
    )

    override suspend fun createComment(
        projectId: String,
        content: String,
        idempotencyKey: String?
    ): ApiResult<ProjectComment> {
        commentKeys += idempotencyKey
        if (failNextComment) {
            failNextComment = false
            return ApiResult.Failure(ApiError.Network("offline"))
        }
        return ApiResult.Success(
            ProjectComment(
                id = "c-1",
                projectId = projectId,
                authorId = "u-admin",
                authorFullName = "Kamil Baziak",
                content = content,
                createdAt = "2026-12-28T12:05:00Z"
            )
        )
    }
}

private class FakeDetailAttachmentsRepo : AttachmentsRepository {
    val uploadedItems = mutableListOf<AttachmentItem>()

    override suspend fun listAttachments(
        projectId: String,
        type: AttachmentType?,
        page: Int,
        size: Int,
        sort: String?
    ): ApiResult<PageResponse<AttachmentItem>> = ApiResult.Success(
        PageResponse(uploadedItems.toList(), 0, size, uploadedItems.size.toLong(), 1)
    )

    override suspend fun uploadAttachment(
        projectId: String,
        type: AttachmentType,
        payload: AttachmentUploadPayload,
        stageId: String?
    ): ApiResult<AttachmentItem> {
        val item = AttachmentItem(
            id = "att-${uploadedItems.size + 1}",
            projectId = projectId,
            stageId = stageId,
            type = type,
            fileName = payload.fileName,
            mimeType = payload.mimeType,
            fileSizeBytes = payload.bytes.size.toLong(),
            uploadedById = "u-admin",
            uploadedByFullName = "Kamil Baziak",
            createdAt = "2026-12-28T12:10:00Z"
        )
        uploadedItems += item
        return ApiResult.Success(item)
    }

    override suspend fun downloadAttachment(
        projectId: String,
        attachmentId: String
    ): ApiResult<DownloadedAttachment> = ApiResult.Success(
        DownloadedAttachment("plan.pdf", "application/pdf", byteArrayOf(0x25, 0x50, 0x44, 0x46, 0x2D))
    )

    override suspend fun deleteAttachment(projectId: String, attachmentId: String): ApiResult<Unit> {
        uploadedItems.removeAll { it.id == attachmentId }
        return ApiResult.Success(Unit)
    }
}

private class FakeDetailUsersRepo(private val users: List<UserProfile>) : UsersRepository {
    override suspend fun listUsers(
        isActive: Boolean?,
        role: UserRole?,
        search: String?,
        page: Int,
        size: Int,
        sort: String?
    ): ApiResult<PageResponse<UserProfile>> = ApiResult.Success(
        PageResponse(users, 0, size, users.size.toLong(), 1)
    )

    override suspend fun getUserById(userId: String): ApiResult<UserProfile> = error("unused")
    override suspend fun createUser(request: CreateUserRequest): ApiResult<CreateUserResponse> = error("unused")
    override suspend fun updateUser(userId: String, request: UpdateUserRequest): ApiResult<UserProfile> = error("unused")
    override suspend fun resetPassword(userId: String): ApiResult<ResetPasswordResponse> = error("unused")
}

@OptIn(ExperimentalCoroutinesApi::class)
class ProjectDetailViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private val adminUser = UserProfile(
        id = "u-admin",
        username = "k.baziak",
        fullName = "Kamil Baziak",
        specialization = "Właściciel",
        role = UserRole.ADMIN,
        mustChangePassword = false,
        isActive = true
    )

    private val workerUser = UserProfile(
        id = "u-worker",
        username = "t.nowak",
        fullName = "Tomasz Nowak",
        specialization = "Glazurnik",
        role = UserRole.WORKER,
        mustChangePassword = false,
        isActive = true
    )

    private val initialProject = ProjectDetails(
        id = "p-1",
        title = "Remont łazienki",
        address = "ul. Polna 5",
        description = "Płytki i montaż",
        status = ProjectStatus.PLANNED,
        supervisorId = "u-sup",
        supervisorFullName = "Marek Kowalski",
        createdById = adminUser.id,
        createdAt = "2026-12-20T10:00:00Z",
        updatedAt = "2026-12-20T10:00:00Z",
        stages = listOf(
            StageDetails(
                id = "s-1",
                projectId = "p-1",
                title = "Etap główny",
                toolsToBring = listOf("Poziomica"),
                status = StageStatus.PENDING,
                sortOrder = 1
            )
        ),
        counters = ProjectCounters(1, 0, 0)
    )

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun fullProjectWorkflowSupportsToolsAssignmentsMaterialsIdempotencyAttachmentsAndClose() = runTest(testDispatcher) {
        val projectsRepo = FakeDetailProjectsRepo(initialProject)
        val materialsRepo = FakeDetailMaterialsAndCommentsRepo()
        val attachmentsRepo = FakeDetailAttachmentsRepo()
        val usersRepo = FakeDetailUsersRepo(listOf(adminUser, workerUser))
        val fileBridge = FakeDetailFileBridge()
        val keys = FakeIdempotencyKeys()

        val detailsHolder = ProjectDetailsStateHolder(
            projectId = initialProject.id,
            projectsRepository = projectsRepo,
            materialsAndCommentsRepository = materialsRepo,
            attachmentsRepository = attachmentsRepo,
            idempotencyKeyGenerator = keys,
            currentUserProvider = { adminUser }
        )
        val teamHolder = TeamStateHolder(usersRepo, currentUserProvider = { adminUser })
        val viewModel = ProjectDetailViewModel(
            stateHolder = detailsHolder,
            teamStateHolder = teamHolder,
            platformFileBridge = fileBridge,
            apiClientConfig = ApiClientConfig(baseUrl = "https://api.justdoneit.test/api/v1")
        )
        advanceUntilIdle()

        val snackbars = mutableListOf<UiSnackbarEvent>()
        val collectJob = launch { viewModel.snackbarEvents.collect { snackbars += it } }

        // Tools add/remove
        viewModel.onNewToolInputChanged("Wiertarka")
        viewModel.addToolToBring()
        advanceUntilIdle()
        assertEquals(listOf("Poziomica", "Wiertarka"), viewModel.uiState.value.mainStage?.toolsToBring)

        // Assign worker
        viewModel.openAssignWorkersSheet()
        advanceUntilIdle()
        viewModel.toggleWorkerSelection(workerUser.id)
        viewModel.submitAssignWorkers()
        advanceUntilIdle()
        assertEquals(listOf(workerUser.id), projectsRepo.lastAssignedIds)

        // Start & complete stage
        viewModel.startMainStage()
        advanceUntilIdle()
        assertEquals(ProjectStatus.IN_PROGRESS, viewModel.uiState.value.details.project?.status)

        // Material request preserves draft & Idempotency-Key on network error
        viewModel.selectTab(ProjectDetailTab.MATERIALS)
        viewModel.openReportMaterialSheet()
        viewModel.onMaterialItemNameChanged("Klej C2TE")
        viewModel.onMaterialQuantityNoteChanged("3 worki")
        materialsRepo.failNextMaterial = true
        viewModel.submitMaterialRequest()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isReportMaterialSheetVisible)
        assertNotNull(viewModel.uiState.value.details.materialDraft.error)
        assertEquals("key-1", viewModel.uiState.value.details.materialDraft.pendingIdempotencyKey)

        // Retry reuses the exact same Idempotency-Key
        viewModel.submitMaterialRequest()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isReportMaterialSheetVisible)
        assertEquals(listOf<String?>("key-1", "key-1"), materialsRepo.materialKeys)
        assertEquals(
            Res.string.snackbar_material_created,
            assertIs<UiText.StringResourceText>(snackbars.last().message).resource
        )

        // Comment retry preserves Idempotency-Key
        viewModel.onCommentDraftChanged("Ustalenia z klientem")
        materialsRepo.failNextComment = true
        viewModel.submitComment()
        advanceUntilIdle()
        assertEquals("key-2", viewModel.uiState.value.details.commentDraft.pendingIdempotencyKey)
        viewModel.submitComment()
        advanceUntilIdle()
        assertEquals(listOf<String?>("key-2", "key-2"), materialsRepo.commentKeys)

        // Attachment upload validates magic bytes and opens PDF through PlatformFileBridge
        viewModel.selectTab(ProjectDetailTab.ATTACHMENTS)
        assertNotNull(viewModel.prepareAttachmentPick(AttachmentType.PLAN_PDF))
        viewModel.handleAttachmentPickResult(
            AttachmentPickResult.Selected(
                AttachmentUploadPayload("fake.pdf", "application/pdf", byteArrayOf(0x01, 0x02, 0x03))
            )
        )
        advanceUntilIdle()
        assertTrue(attachmentsRepo.uploadedItems.isEmpty())
        assertEquals(SnackbarTone.ERROR, snackbars.last().tone)

        val validPdf = byteArrayOf(0x25, 0x50, 0x44, 0x46, 0x2D, 0x31)
        assertNotNull(viewModel.prepareAttachmentPick(AttachmentType.PLAN_PDF))
        viewModel.handleAttachmentPickResult(
            AttachmentPickResult.Selected(
                AttachmentUploadPayload("plan.pdf", "application/pdf", validPdf)
            )
        )
        advanceUntilIdle()
        assertEquals(1, attachmentsRepo.uploadedItems.size)
        assertEquals(
            Res.string.snackbar_attachment_uploaded,
            assertIs<UiText.StringResourceText>(snackbars.last().message).resource
        )

        val pdfItem = attachmentsRepo.uploadedItems.single()
        viewModel.openAttachment(pdfItem)
        advanceUntilIdle()
        assertEquals(listOf(pdfItem.id), fileBridge.openedAttachmentIds)

        // Photo opens preview dialog instead of external viewer
        val validJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        assertNotNull(viewModel.prepareAttachmentPick(AttachmentType.SITE_PHOTO))
        viewModel.handleAttachmentPickResult(
            AttachmentPickResult.Selected(
                AttachmentUploadPayload("photo.jpg", "image/jpeg", validJpeg)
            )
        )
        advanceUntilIdle()
        val photoItem = attachmentsRepo.uploadedItems.last()
        viewModel.openAttachment(photoItem)
        assertEquals(photoItem.id, viewModel.uiState.value.photoPreviewAttachment?.id)
        viewModel.dismissPhotoPreview()
        assertNull(viewModel.uiState.value.photoPreviewAttachment)

        // Reopen / delayed status action
        viewModel.openStatusReasonSheet(ProjectStatusAction.MARK_DELAYED)
        viewModel.onStatusReasonChanged("Brak dostawy")
        viewModel.submitStatusReason()
        advanceUntilIdle()
        assertEquals(ProjectStatus.DELAYED, viewModel.uiState.value.details.project?.status)

        // Close requires non-blank closureReason and enforces read-only immediately
        viewModel.openCloseProjectDialog()
        viewModel.onClosureReasonChanged("   ")
        viewModel.submitCloseProject()
        assertEquals(
            Res.string.close_project_validation_reason_empty,
            assertIs<UiText.StringResourceText>(viewModel.uiState.value.closeProjectDialog.validationError).resource
        )

        viewModel.onClosureReasonChanged("Odbiór końcowy bez uwag")
        viewModel.submitCloseProject()
        advanceUntilIdle()
        assertEquals(ProjectStatus.CLOSED, viewModel.uiState.value.details.project?.status)
        assertTrue(viewModel.uiState.value.details.permissions.isReadOnly)
        assertFalse(viewModel.uiState.value.closeProjectDialog.isVisible)
        assertEquals(
            Res.string.snackbar_project_closed,
            assertIs<UiText.StringResourceText>(snackbars.last().message).resource
        )

        // Subsequent mutations are blocked in CLOSED mode
        assertNull(viewModel.prepareAttachmentPick(AttachmentType.SITE_PHOTO))
        viewModel.openReportMaterialSheet()
        assertFalse(viewModel.uiState.value.isReportMaterialSheetVisible)
        collectJob.cancel()
    }

    @Test
    fun staleStatusAndRemoteCloseEnforcePermissionsAndDismissOpenModals() = runTest(testDispatcher) {
        val projectsRepo = FakeDetailProjectsRepo(
            initialProject.copy(status = ProjectStatus.IN_PROGRESS)
        )
        val materialsRepo = FakeDetailMaterialsAndCommentsRepo()
        val attachmentsRepo = FakeDetailAttachmentsRepo()
        val usersRepo = FakeDetailUsersRepo(listOf(adminUser, workerUser))
        val fileBridge = FakeDetailFileBridge()

        val detailsHolder = ProjectDetailsStateHolder(
            projectId = initialProject.id,
            projectsRepository = projectsRepo,
            materialsAndCommentsRepository = materialsRepo,
            attachmentsRepository = attachmentsRepo,
            currentUserProvider = { adminUser }
        )
        val teamHolder = TeamStateHolder(usersRepo, currentUserProvider = { adminUser })
        val viewModel = ProjectDetailViewModel(
            stateHolder = detailsHolder,
            teamStateHolder = teamHolder,
            platformFileBridge = fileBridge,
            apiClientConfig = ApiClientConfig(baseUrl = "https://api.justdoneit.test/api/v1")
        )
        advanceUntilIdle()

        // Date-order validation in edit project sheet
        viewModel.openEditProjectSheet()
        viewModel.onEditStartDateChanged("2027-03-10")
        viewModel.onEditPlannedEndDateChanged("2027-03-01")
        viewModel.submitEditProject()
        assertEquals(
            Res.string.edit_project_validation_date_order,
            assertIs<UiText.StringResourceText>(viewModel.uiState.value.editProjectSheet.validationError).resource
        )
        viewModel.dismissEditProjectSheet()

        // Upload & delete attachment
        val validPdf = byteArrayOf(0x25, 0x50, 0x44, 0x46, 0x2D, 0x31)
        assertNotNull(viewModel.prepareAttachmentPick(AttachmentType.PLAN_PDF))
        viewModel.handleAttachmentPickResult(
            AttachmentPickResult.Selected(
                AttachmentUploadPayload("delete-me.pdf", "application/pdf", validPdf)
            )
        )
        advanceUntilIdle()
        val uploaded = attachmentsRepo.uploadedItems.single()
        viewModel.requestDeleteAttachment(uploaded)
        val snackbars = mutableListOf<UiSnackbarEvent>()
        val collectJob = launch { viewModel.snackbarEvents.collect { snackbars += it } }
        viewModel.confirmDeleteAttachment()
        advanceUntilIdle()
        assertTrue(attachmentsRepo.uploadedItems.isEmpty())
        assertEquals(
            Res.string.snackbar_attachment_deleted,
            assertIs<UiText.StringResourceText>(snackbars.last().message).resource
        )

        // Open MARK_DELAYED sheet, then simulate remote status change to COMPLETED before submit
        viewModel.openStatusReasonSheet(ProjectStatusAction.MARK_DELAYED)
        assertTrue(viewModel.uiState.value.statusReasonSheet.isVisible)
        projectsRepo.project = projectsRepo.project.copy(status = ProjectStatus.COMPLETED)
        viewModel.refreshAll()
        advanceUntilIdle()
        viewModel.submitStatusReason()
        advanceUntilIdle()
        assertNull(projectsRepo.lastStatusRequest)

        // Open report sheet and simulate remote CLOSED via refresh -> all modals auto-dismiss
        viewModel.openReportMaterialSheet()
        assertTrue(viewModel.uiState.value.isReportMaterialSheetVisible)
        projectsRepo.project = projectsRepo.project.copy(
            status = ProjectStatus.CLOSED,
            closureReason = "Zamknięty zdalnie"
        )
        viewModel.refreshAll()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.details.permissions.isReadOnly)
        assertFalse(viewModel.uiState.value.isReportMaterialSheetVisible)
        assertFalse(viewModel.uiState.value.statusReasonSheet.isVisible)
        collectJob.cancel()
    }

    @Test
    fun workerCannotTriggerManagerOnlyActions() = runTest(testDispatcher) {
        val projectsRepo = FakeDetailProjectsRepo(initialProject)
        val detailsHolder = ProjectDetailsStateHolder(
            projectId = initialProject.id,
            projectsRepository = projectsRepo,
            materialsAndCommentsRepository = FakeDetailMaterialsAndCommentsRepo(),
            attachmentsRepository = FakeDetailAttachmentsRepo(),
            currentUserProvider = { workerUser }
        )
        val teamHolder = TeamStateHolder(
            FakeDetailUsersRepo(listOf(workerUser)),
            currentUserProvider = { workerUser }
        )
        val viewModel = ProjectDetailViewModel(
            stateHolder = detailsHolder,
            teamStateHolder = teamHolder,
            platformFileBridge = FakeDetailFileBridge(),
            apiClientConfig = ApiClientConfig(baseUrl = "https://api.justdoneit.test/api/v1")
        )
        advanceUntilIdle()

        viewModel.openEditProjectSheet()
        assertFalse(viewModel.uiState.value.editProjectSheet.isVisible)
        viewModel.openAssignWorkersSheet()
        assertFalse(viewModel.uiState.value.assignWorkersSheet.isVisible)
        viewModel.openCloseProjectDialog()
        assertFalse(viewModel.uiState.value.closeProjectDialog.isVisible)
        assertNull(viewModel.prepareAttachmentPick(AttachmentType.PLAN_PDF))
    }
}

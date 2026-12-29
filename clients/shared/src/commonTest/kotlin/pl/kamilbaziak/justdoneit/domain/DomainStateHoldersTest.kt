/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import pl.kamilbaziak.justdoneit.data.AttachmentsRepository
import pl.kamilbaziak.justdoneit.data.MaterialsAndCommentsRepository
import pl.kamilbaziak.justdoneit.data.NotificationsRepository
import pl.kamilbaziak.justdoneit.data.ProjectsRepository
import pl.kamilbaziak.justdoneit.model.AssignmentSource
import pl.kamilbaziak.justdoneit.model.AttachmentItem
import pl.kamilbaziak.justdoneit.model.AttachmentType
import pl.kamilbaziak.justdoneit.model.AttachmentUploadPayload
import pl.kamilbaziak.justdoneit.model.ChangeProjectStatusRequest
import pl.kamilbaziak.justdoneit.model.CreateProjectRequest
import pl.kamilbaziak.justdoneit.model.DownloadedAttachment
import pl.kamilbaziak.justdoneit.model.MaterialRequest
import pl.kamilbaziak.justdoneit.model.MaterialRequestStatus
import pl.kamilbaziak.justdoneit.model.NotificationItem
import pl.kamilbaziak.justdoneit.model.NotificationListResponse
import pl.kamilbaziak.justdoneit.model.NotificationType
import pl.kamilbaziak.justdoneit.model.PageResponse
import pl.kamilbaziak.justdoneit.model.ProjectComment
import pl.kamilbaziak.justdoneit.model.ProjectCounters
import pl.kamilbaziak.justdoneit.model.ProjectDetails
import pl.kamilbaziak.justdoneit.model.ProjectStatus
import pl.kamilbaziak.justdoneit.model.ProjectSummary
import pl.kamilbaziak.justdoneit.model.ProjectView
import pl.kamilbaziak.justdoneit.model.StageAssignment
import pl.kamilbaziak.justdoneit.model.StageDetails
import pl.kamilbaziak.justdoneit.model.StageStatus
import pl.kamilbaziak.justdoneit.model.UpdateProjectRequest
import pl.kamilbaziak.justdoneit.model.UpdateStageRequest
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiErrorCodes
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.network.IdempotencyKeyGenerator

class DomainStateHoldersTest {

    private val worker = UserProfile(
        id = "u-worker",
        username = "t.nowak",
        fullName = "Tomasz Nowak",
        specialization = "Tiler",
        role = UserRole.WORKER,
        mustChangePassword = false,
        isActive = true
    )

    private val supervisor = UserProfile(
        id = "u-sup",
        username = "m.kowalski",
        fullName = "Marek Kowalski",
        specialization = "Supervisor",
        role = UserRole.SUPERVISOR,
        mustChangePassword = false,
        isActive = true
    )

    @Test
    fun projectsListStateHolderHandlesViewsPaginationAndStaleResponseProtection() = runTest {
        val activeGate = CompletableDeferred<Unit>()
        val seenQueries = mutableListOf<Pair<ProjectView, String?>>()
        val fakeRepo = FakeProjectsRepository(
            listHandler = { view, _, _, search, page ->
                seenQueries += view to search
                when (view) {
                    ProjectView.ACTIVE -> {
                        activeGate.await()
                        ApiResult.Success(
                            PageResponse(
                                content = listOf(summary("p-active-stale", ProjectStatus.IN_PROGRESS)),
                                page = page,
                                size = 1,
                                totalElements = 1,
                                totalPages = 1
                            )
                        )
                    }
                    ProjectView.POOL -> ApiResult.Success(
                        PageResponse(
                            content = listOf(summary("p-pool-$page", ProjectStatus.PLANNED)),
                            page = page,
                            size = 1,
                            totalElements = 2,
                            totalPages = 2
                        )
                    )
                    else -> ApiResult.Success(PageResponse(emptyList(), 0, 20, 0, 0))
                }
            }
        )

        var passwordChangeTriggered = false
        val holder = ProjectsListStateHolder(
            projectsRepository = fakeRepo,
            currentUserProvider = { supervisor },
            onPasswordChangeRequired = { passwordChangeTriggered = true },
            pageSize = 1
        )

        val staleJob = async { holder.refresh() }
        testScheduler.runCurrent()

        holder.selectView(ProjectView.POOL)
        assertEquals(ProjectView.POOL, holder.state.value.selectedView)
        assertEquals(listOf("p-pool-0"), holder.state.value.items.map { it.id })
        assertTrue(holder.state.value.hasMore)

        // Complete the stale ACTIVE call — must NOT overwrite POOL items
        activeGate.complete(Unit)
        staleJob.await()
        assertEquals(ProjectView.POOL, holder.state.value.selectedView)
        assertEquals(listOf("p-pool-0"), holder.state.value.items.map { it.id })

        // Typing search text without refresh() must NOT change the applied query of loadNextPage()
        holder.updateSearchQuery("kitchen")
        holder.loadNextPage()
        assertEquals(listOf("p-pool-0", "p-pool-1"), holder.state.value.items.map { it.id })
        assertEquals(ProjectView.POOL to null, seenQueries.last())
        assertFalse(holder.state.value.hasMore)
        assertTrue(holder.state.value.permissions.canCreateProject)
        assertFalse(passwordChangeTriggered)
    }

    @Test
    fun projectsListStateHolderSignalsPasswordChangeRequiredWithSessionGeneration() = runTest {
        val fakeRepo = FakeProjectsRepository(
            listHandler = { _, _, _, _, _ ->
                ApiResult.Failure(
                    ApiError.Http(
                        statusCode = 403,
                        code = ApiErrorCodes.PASSWORD_CHANGE_REQUIRED,
                        title = "Forbidden",
                        detail = "Password change required"
                    )
                )
            }
        )
        val receivedGenerations = mutableListOf<Long>()
        val holder = ProjectsListStateHolder(
            projectsRepository = fakeRepo,
            sessionGenerationProvider = { 7L },
            onPasswordChangeRequired = { receivedGenerations += it }
        )

        val result = holder.refresh()
        assertIs<ApiResult.Failure>(result)
        assertEquals(listOf(7L), receivedGenerations)
    }

    @Test
    fun projectsListStateHolderClaimsFromPoolAndAutoRefreshesOn409Race() = runTest {
        var listCalls = 0
        var claimAttempt = 0
        val fakeRepo = FakeProjectsRepository(
            listHandler = { _, _, _, _, _ ->
                listCalls++
                ApiResult.Success(
                    PageResponse(
                        content = if (listCalls == 1) listOf(summary("p-pool", ProjectStatus.PLANNED)) else emptyList(),
                        page = 0,
                        size = 20,
                        totalElements = if (listCalls == 1) 1 else 0,
                        totalPages = if (listCalls == 1) 1 else 0
                    )
                )
            },
            claimHandler = { _, stageId ->
                claimAttempt++
                if (claimAttempt == 1) {
                    ApiResult.Failure(
                        ApiError.Http(
                            statusCode = 409,
                            code = ApiErrorCodes.STAGE_ALREADY_CLAIMED,
                            title = "Conflict",
                            detail = "Already claimed"
                        )
                    )
                } else {
                    ApiResult.Success(
                        StageAssignment(
                            id = "a-1",
                            stageId = stageId,
                            userId = worker.id,
                            userFullName = worker.fullName,
                            userSpecialization = worker.specialization,
                            assignmentSource = AssignmentSource.SELF_CLAIMED
                        )
                    )
                }
            }
        )

        val holder = ProjectsListStateHolder(fakeRepo, currentUserProvider = { worker })
        holder.selectView(ProjectView.POOL)
        assertEquals(1, listCalls)
        assertEquals(listOf("p-pool"), holder.state.value.items.map { it.id })

        // 409 race exposes actionError AND automatically refreshes stale POOL list
        val race = assertIs<ApiResult.Failure>(holder.claimProjectFromPool("p-pool", "s-1"))
        assertEquals(ApiErrorCodes.STAGE_ALREADY_CLAIMED, assertIs<ApiError.Http>(race.error).code)
        assertEquals(2, listCalls)
        assertNull(holder.state.value.claimingProjectId)
        assertTrue(holder.state.value.items.isEmpty())

        // Successful claim also refreshes list and clears actionError
        assertIs<ApiResult.Success<*>>(holder.claimProjectFromPool("p-pool", "s-1"))
        assertEquals(3, listCalls)
        assertNull(holder.state.value.actionError)
    }

    @Test
    fun cancellationMidFlightResetsInFlightFlagsAcrossStateHoldersAndPreservesIdempotencyKey() = runTest {
        val listGate = CompletableDeferred<Unit>()
        val listHolder = ProjectsListStateHolder(
            projectsRepository = FakeProjectsRepository(
                listHandler = { _, _, _, _, _ ->
                    listGate.await()
                    ApiResult.Success(PageResponse(emptyList(), 0, 20, 0, 0))
                }
            )
        )
        val listJob = launch { listHolder.refresh() }
        testScheduler.runCurrent()
        assertTrue(listHolder.state.value.isLoading)
        listJob.cancel()
        listJob.join()
        assertFalse(listHolder.state.value.isLoading)

        val notifGate = CompletableDeferred<Unit>()
        val notifHolder = NotificationsStateHolder(
            notificationsRepository = FakeNotificationsRepository(
                listHandler = { _, _, _ ->
                    notifGate.await()
                    ApiResult.Success(NotificationListResponse(emptyList(), 0, 0, 20, 0, 0))
                },
                markAsReadHandler = { error("unused") }
            )
        )
        val notifJob = launch { notifHolder.refresh() }
        testScheduler.runCurrent()
        assertTrue(notifHolder.state.value.isLoading)
        notifJob.cancel()
        notifJob.join()
        assertFalse(notifHolder.state.value.isLoading)

        // Material submit cancellation resets isSubmitting while preserving pendingIdempotencyKey
        val submitGate = CompletableDeferred<Unit>()
        var attempts = 0
        val keys = mutableListOf<String?>()
        val detailsHolder = ProjectDetailsStateHolder(
            projectId = "p-1",
            projectsRepository = FakeProjectsRepository(),
            materialsAndCommentsRepository = FakeMaterialsAndCommentsRepository(
                createMaterialHandler = { _, name, _, _, key ->
                    keys += key
                    attempts++
                    if (attempts == 1) {
                        submitGate.await()
                    }
                    ApiResult.Success(
                        MaterialRequest(
                            id = "m-1",
                            projectId = "p-1",
                            requestedById = worker.id,
                            targetSupervisorId = supervisor.id,
                            itemName = name,
                            status = MaterialRequestStatus.OPEN,
                            createdAt = "2026-01-01T00:00:00Z"
                        )
                    )
                }
            ),
            attachmentsRepository = FakeAttachmentsRepository(),
            idempotencyKeyGenerator = SequentialIdempotencyKeyGenerator("cancel-key-1", "cancel-key-2"),
            currentUserProvider = { worker }
        )

        detailsHolder.updateMaterialDraft(itemName = "Primer")
        val submitJob = launch { detailsHolder.submitMaterialRequest() }
        testScheduler.runCurrent()
        assertTrue(detailsHolder.state.value.materialDraft.isSubmitting)

        // Draft edit during in-flight submit is ignored (prevents key corruption)
        detailsHolder.updateMaterialDraft(itemName = "Modified while submitting")
        assertEquals("Primer", detailsHolder.state.value.materialDraft.itemName)

        // Double submit while in-flight is rejected atomically
        assertIs<ApiResult.Failure>(detailsHolder.submitMaterialRequest())

        submitJob.cancel()
        submitJob.join()
        assertFalse(detailsHolder.state.value.materialDraft.isSubmitting)
        assertEquals("cancel-key-1", detailsHolder.state.value.materialDraft.pendingIdempotencyKey)

        // Subsequent retry reuses cancel-key-1 and succeeds
        assertIs<ApiResult.Success<*>>(detailsHolder.submitMaterialRequest())
        assertEquals(listOf<String?>("cancel-key-1", "cancel-key-1"), keys)
    }

    @Test
    fun projectDetailsStateHolderPreservesDraftAndIdempotencyKeyAcrossMaterialRetriesAndResetsOnEdit() = runTest {
        val keySeq = SequentialIdempotencyKeyGenerator("key-1", "key-2", "key-3")
        val receivedKeys = mutableListOf<String?>()
        var attempt = 0

        val fakeMaterialsRepo = FakeMaterialsAndCommentsRepository(
            createMaterialHandler = { _, itemName, quantityNote, _, key ->
                receivedKeys += key
                attempt++
                when (attempt) {
                    1 -> ApiResult.Failure(ApiError.Network("Connection timed out"))
                    2 -> ApiResult.Success(
                        MaterialRequest(
                            id = "m-1",
                            projectId = "p-1",
                            requestedById = worker.id,
                            targetSupervisorId = supervisor.id,
                            itemName = itemName,
                            quantityNote = quantityNote,
                            status = MaterialRequestStatus.OPEN,
                            createdAt = "2026-01-01T00:00:00Z"
                        )
                    )
                    3 -> ApiResult.Failure(ApiError.Http(503, "SERVICE_UNAVAILABLE", "Unavailable", null))
                    else -> ApiResult.Success(
                        MaterialRequest(
                            id = "m-2",
                            projectId = "p-1",
                            requestedById = worker.id,
                            targetSupervisorId = supervisor.id,
                            itemName = itemName,
                            quantityNote = quantityNote,
                            status = MaterialRequestStatus.OPEN,
                            createdAt = "2026-01-01T00:05:00Z"
                        )
                    )
                }
            }
        )

        val holder = ProjectDetailsStateHolder(
            projectId = "p-1",
            projectsRepository = FakeProjectsRepository(),
            materialsAndCommentsRepository = fakeMaterialsRepo,
            attachmentsRepository = FakeAttachmentsRepository(),
            idempotencyKeyGenerator = keySeq,
            currentUserProvider = { worker }
        )

        // 1. First submit fails with network error -> draft + key-1 preserved
        holder.updateMaterialDraft(itemName = "Tile adhesive C2TE", quantityNote = "5 bags")
        assertIs<ApiResult.Failure>(holder.submitMaterialRequest())
        val afterFirstFail = holder.state.value.materialDraft
        assertEquals("Tile adhesive C2TE", afterFirstFail.itemName)
        assertEquals("5 bags", afterFirstFail.quantityNote)
        assertEquals("key-1", afterFirstFail.pendingIdempotencyKey)
        assertTrue(afterFirstFail.canRetry)

        // 2. Retry without editing -> sends the EXACT same key-1 and succeeds
        assertIs<ApiResult.Success<*>>(holder.submitMaterialRequest())
        assertEquals(listOf<String?>("key-1", "key-1"), receivedKeys)
        assertEquals("", holder.state.value.materialDraft.itemName)
        assertNull(holder.state.value.materialDraft.pendingIdempotencyKey)
        assertEquals(listOf("m-1"), holder.state.value.materialRequests.map { it.id })

        // 3. New draft fails with 503 (keeps key-2), then user EDITS text -> key-2 invalidated -> sends key-3
        holder.updateMaterialDraft(itemName = "Silicone", quantityNote = "2 tubes")
        assertIs<ApiResult.Failure>(holder.submitMaterialRequest())
        assertEquals("key-2", holder.state.value.materialDraft.pendingIdempotencyKey)

        holder.updateMaterialDraft(itemName = "Silicone white", quantityNote = "3 tubes")
        assertNull(holder.state.value.materialDraft.pendingIdempotencyKey)
        assertNull(holder.state.value.materialDraft.error)

        assertIs<ApiResult.Success<*>>(holder.submitMaterialRequest())
        assertEquals(listOf<String?>("key-1", "key-1", "key-2", "key-3"), receivedKeys)
        assertEquals(listOf("m-2", "m-1"), holder.state.value.materialRequests.map { it.id })
    }

    @Test
    fun projectDetailsStateHolderPreservesCommentDraftAndIdempotencyKeyOnRetryAndClearsOn409Conflict() = runTest {
        val keySeq = SequentialIdempotencyKeyGenerator("ck-1", "ck-2")
        val receivedKeys = mutableListOf<String?>()
        var call = 0

        val fakeRepo = FakeMaterialsAndCommentsRepository(
            createCommentHandler = { _, content, key ->
                receivedKeys += key
                call++
                when (call) {
                    1 -> ApiResult.Failure(ApiError.Network("Offline"))
                    2 -> ApiResult.Failure(
                        ApiError.Http(
                            statusCode = 409,
                            code = ApiErrorCodes.IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_PAYLOAD,
                            title = "Conflict",
                            detail = "Key reused"
                        )
                    )
                    else -> ApiResult.Success(
                        ProjectComment(
                            id = "c-1",
                            projectId = "p-1",
                            authorId = worker.id,
                            content = content,
                            createdAt = "2026-01-01T00:00:00Z"
                        )
                    )
                }
            }
        )

        val holder = ProjectDetailsStateHolder(
            projectId = "p-1",
            projectsRepository = FakeProjectsRepository(),
            materialsAndCommentsRepository = fakeRepo,
            attachmentsRepository = FakeAttachmentsRepository(),
            idempotencyKeyGenerator = keySeq,
            currentUserProvider = { worker }
        )

        holder.updateCommentDraft("Primer applied")
        assertIs<ApiResult.Failure>(holder.submitComment())
        assertEquals("ck-1", holder.state.value.commentDraft.pendingIdempotencyKey)

        // Retry gets 409 IDEMPOTENCY_KEY_REUSED -> clears pendingIdempotencyKey so next retry uses ck-2
        assertIs<ApiResult.Failure>(holder.submitComment())
        assertNull(holder.state.value.commentDraft.pendingIdempotencyKey)
        assertEquals("Primer applied", holder.state.value.commentDraft.content)

        // Next retry succeeds with ck-2
        assertIs<ApiResult.Success<*>>(holder.submitComment())
        assertEquals(listOf<String?>("ck-1", "ck-1", "ck-2"), receivedKeys)
        assertNotEquals(receivedKeys[1], receivedKeys[2])
        assertEquals("", holder.state.value.commentDraft.content)
        assertEquals(listOf("c-1"), holder.state.value.comments.map { it.id })
    }

    @Test
    fun loadAllSkipsParticipantTabsOnPoolProjectAndLoadsThemAfterClaimAndProtectsClosedFromStaleRefresh() = runTest {
        var currentProject = sampleProjectDetails(
            status = ProjectStatus.PLANNED,
            stageStatus = StageStatus.PENDING,
            assignments = emptyList()
        )
        var failNextClaimWith409 = true
        var materialListCalls = 0
        var commentListCalls = 0
        var attachmentListCalls = 0
        val staleRefreshGate = CompletableDeferred<Unit>()
        var blockNextDetailsCall = false

        val fakeProjectsRepo = FakeProjectsRepository(
            detailsHandler = {
                if (blockNextDetailsCall) {
                    blockNextDetailsCall = false
                    val staleSnapshot = currentProject
                    staleRefreshGate.await()
                    ApiResult.Success(staleSnapshot)
                } else {
                    ApiResult.Success(currentProject)
                }
            },
            claimHandler = { _, stageId ->
                if (failNextClaimWith409) {
                    failNextClaimWith409 = false
                    ApiResult.Failure(
                        ApiError.Http(
                            statusCode = 409,
                            code = ApiErrorCodes.STAGE_ALREADY_CLAIMED,
                            title = "Conflict",
                            detail = "Stage already claimed by another worker"
                        )
                    )
                } else {
                    val assignment = StageAssignment(
                        id = "a-1",
                        stageId = stageId,
                        userId = worker.id,
                        assignmentSource = AssignmentSource.SELF_CLAIMED
                    )
                    currentProject = currentProject.copy(
                        stages = currentProject.stages.map { it.copy(assignments = listOf(assignment)) },
                        counters = currentProject.counters.copy(activeAssignmentsCount = 1)
                    )
                    ApiResult.Success(assignment)
                }
            },
            startHandler = { _, _ ->
                val startedStage = currentProject.stages.first().copy(status = StageStatus.IN_PROGRESS)
                currentProject = currentProject.copy(
                    status = ProjectStatus.IN_PROGRESS,
                    stages = listOf(startedStage)
                )
                ApiResult.Success(startedStage)
            },
            completeHandler = { _, _, summary ->
                val doneStage = currentProject.stages.first().copy(
                    status = StageStatus.COMPLETED,
                    completionSummary = summary
                )
                currentProject = currentProject.copy(
                    status = ProjectStatus.COMPLETED,
                    stages = listOf(doneStage),
                    counters = currentProject.counters.copy(completedStages = 1)
                )
                ApiResult.Success(doneStage)
            },
            closeHandler = { _, reason ->
                currentProject = currentProject.copy(
                    status = ProjectStatus.CLOSED,
                    closureReason = reason,
                    closedById = supervisor.id
                )
                ApiResult.Success(currentProject)
            }
        )

        var currentUser = worker
        val holder = ProjectDetailsStateHolder(
            projectId = "p-1",
            projectsRepository = fakeProjectsRepo,
            materialsAndCommentsRepository = FakeMaterialsAndCommentsRepository(
                listMaterialsHandler = {
                    materialListCalls++
                    ApiResult.Success(PageResponse(emptyList(), 0, 50, 0, 0))
                },
                listCommentsHandler = {
                    commentListCalls++
                    ApiResult.Success(PageResponse(emptyList(), 0, 50, 0, 0))
                }
            ),
            attachmentsRepository = FakeAttachmentsRepository(
                listAttachmentsHandler = {
                    attachmentListCalls++
                    ApiResult.Success(PageResponse(emptyList(), 0, 50, 0, 0))
                }
            ),
            currentUserProvider = { currentUser }
        )

        // Load POOL project as unassigned worker -> ZERO calls to participant-only tabs (no 403 spam!)
        assertIs<ApiResult.Success<*>>(holder.loadAll())
        assertTrue(holder.state.value.permissions.forStage("s-1").canClaim)
        assertFalse(holder.state.value.permissions.canViewProjectResources)
        assertEquals(0, materialListCalls)
        assertEquals(0, commentListCalls)
        assertEquals(0, attachmentListCalls)

        // 409 Conflict on claim preserves loaded project and surfaces actionError
        val conflict = assertIs<ApiResult.Failure>(holder.claimStage("s-1"))
        assertEquals(ApiErrorCodes.STAGE_ALREADY_CLAIMED, assertIs<ApiError.Http>(conflict.error).code)
        assertEquals("p-1", holder.state.value.project?.id)
        assertEquals(conflict.error, holder.state.value.actionError)

        // Successful claim reloads project AND loads all 3 resource tabs!
        assertIs<ApiResult.Success<*>>(holder.claimStage("s-1"))
        assertNull(holder.state.value.actionError)
        assertFalse(holder.state.value.permissions.forStage("s-1").canClaim)
        assertTrue(holder.state.value.permissions.forStage("s-1").canStart)
        assertTrue(holder.state.value.permissions.canViewProjectResources)
        assertEquals(1, materialListCalls)
        assertEquals(1, commentListCalls)
        assertEquals(1, attachmentListCalls)

        // Start & Complete
        assertIs<ApiResult.Success<*>>(holder.startStage("s-1"))
        assertEquals(ProjectStatus.IN_PROGRESS, holder.state.value.project?.status)
        assertTrue(holder.state.value.permissions.forStage("s-1").canComplete)

        assertIs<ApiResult.Success<*>>(holder.completeStage("s-1", "Done cleanly"))
        assertEquals(ProjectStatus.COMPLETED, holder.state.value.project?.status)

        // Switch actor to supervisor, start a slow stale refresh, then closeProject -> stale refresh must NOT revert CLOSED!
        currentUser = supervisor
        holder.syncPermissions()
        holder.updateCommentDraft("Unsent draft before close")

        blockNextDetailsCall = true
        val staleRefreshJob = async { holder.refreshProject() }
        testScheduler.runCurrent()

        assertIs<ApiResult.Success<*>>(holder.closeProject("Client accepted work"))
        assertEquals(ProjectStatus.CLOSED, holder.state.value.project?.status)
        assertTrue(holder.state.value.permissions.isReadOnly)
        assertEquals("", holder.state.value.commentDraft.content)

        // Complete stale refresh -> CLOSED state MUST remain untouched!
        staleRefreshGate.complete(Unit)
        staleRefreshJob.await()
        assertEquals(ProjectStatus.CLOSED, holder.state.value.project?.status)
        assertTrue(holder.state.value.permissions.isReadOnly)

        // Local fast-fail on closed project mutations
        val blockedSubmit = assertIs<ApiResult.Failure>(holder.submitComment())
        assertEquals(ApiErrorCodes.PROJECT_CLOSED, assertIs<ApiError.Http>(blockedSubmit.error).code)
    }

    @Test
    fun projectDetailsStateHolderHandlesDelayedResumeReopenMaterialsAttachmentsAndTabErrors() = runTest {
        var currentProject = sampleProjectDetails(
            status = ProjectStatus.PLANNED,
            stageStatus = StageStatus.PENDING,
            assignments = emptyList()
        )
        val statusTransitions = mutableListOf<ProjectStatus>()
        var failMaterialsLoad = false
        val matItem = MaterialRequest(
            id = "m-1",
            projectId = "p-1",
            requestedById = worker.id,
            targetSupervisorId = supervisor.id,
            itemName = "Primer",
            status = MaterialRequestStatus.OPEN,
            createdAt = "2026-01-01T00:00:00Z"
        )
        val attItem = AttachmentItem(
            id = "att-1",
            projectId = "p-1",
            type = AttachmentType.PLAN_PDF,
            fileName = "plan.pdf",
            mimeType = "application/pdf",
            fileSizeBytes = 128,
            uploadedById = supervisor.id,
            createdAt = "2026-01-01T00:00:00Z"
        )

        val holder = ProjectDetailsStateHolder(
            projectId = "p-1",
            projectsRepository = FakeProjectsRepository(
                detailsHandler = { ApiResult.Success(currentProject) },
                changeStatusHandler = { _, req ->
                    statusTransitions += req.status
                    currentProject = currentProject.copy(status = req.status)
                    ApiResult.Success(currentProject)
                }
            ),
            materialsAndCommentsRepository = FakeMaterialsAndCommentsRepository(
                listMaterialsHandler = {
                    if (failMaterialsLoad) {
                        ApiResult.Failure(ApiError.Network("Offline"))
                    } else {
                        ApiResult.Success(PageResponse(listOf(matItem), 0, 50, 1, 1))
                    }
                },
                updateMaterialStatusHandler = { _, _, status ->
                    ApiResult.Success(matItem.copy(status = status))
                }
            ),
            attachmentsRepository = FakeAttachmentsRepository(
                uploadHandler = { _, _, _, _ -> ApiResult.Success(attItem) },
                downloadHandler = { _, _ ->
                    ApiResult.Success(DownloadedAttachment("plan.pdf", "application/pdf", byteArrayOf(1, 2, 3)))
                },
                deleteHandler = { _, _ -> ApiResult.Success(Unit) }
            ),
            currentUserProvider = { supervisor }
        )

        // Load project (PENDING stage) -> DELAYED -> resumeFromDelayed chooses PLANNED
        assertIs<ApiResult.Success<*>>(holder.loadAll())
        assertIs<ApiResult.Success<*>>(holder.markDelayed("Waiting for tiles"))
        assertEquals(ProjectStatus.DELAYED, holder.state.value.project?.status)
        assertIs<ApiResult.Success<*>>(holder.resumeFromDelayed("Tiles arrived"))
        assertEquals(ProjectStatus.PLANNED, holder.state.value.project?.status)

        // COMPLETED -> reopenCompleted transitions to IN_PROGRESS
        currentProject = currentProject.copy(
            status = ProjectStatus.COMPLETED,
            stages = currentProject.stages.map { it.copy(status = StageStatus.COMPLETED) }
        )
        assertIs<ApiResult.Success<*>>(holder.refreshProject())
        assertIs<ApiResult.Success<*>>(holder.reopenCompleted("Fix grout"))
        assertEquals(ProjectStatus.IN_PROGRESS, holder.state.value.project?.status)
        assertEquals(listOf(ProjectStatus.DELAYED, ProjectStatus.PLANNED, ProjectStatus.IN_PROGRESS), statusTransitions)

        // Material status update updates item in list
        assertIs<ApiResult.Success<*>>(holder.updateMaterialRequestStatus("m-1", MaterialRequestStatus.PREPARED))
        assertEquals(MaterialRequestStatus.PREPARED, holder.state.value.materialRequests.single().status)

        // Upload, download, delete attachment keep list & total count accurate
        assertIs<ApiResult.Success<*>>(
            holder.uploadAttachment(AttachmentType.PLAN_PDF, AttachmentUploadPayload("plan.pdf", "application/pdf", byteArrayOf(1)))
        )
        assertEquals(1L, holder.state.value.attachmentsTotalCount)
        assertIs<ApiResult.Success<DownloadedAttachment>>(holder.downloadAttachment("att-1"))
        assertIs<ApiResult.Success<Unit>>(holder.deleteAttachment("att-1"))
        assertEquals(0L, holder.state.value.attachmentsTotalCount)
        assertTrue(holder.state.value.attachments.isEmpty())

        // Tab refresh error populates materialsError without wiping loaded project
        failMaterialsLoad = true
        assertIs<ApiResult.Failure>(holder.refreshMaterialRequests())
        assertIs<ApiError.Network>(holder.state.value.materialsError)
        assertEquals("p-1", holder.state.value.project?.id)
    }

    @Test
    fun projectsListStateHolderCreatesProjectAppliesSupervisorSortFiltersAndBlocksDoubleSubmit() = runTest {
        val createGate = CompletableDeferred<Unit>()
        val capturedFilters = mutableListOf<Pair<String?, String?>>()
        val createdDetails = sampleProjectDetails(
            status = ProjectStatus.PLANNED,
            stageStatus = StageStatus.PENDING,
            assignments = emptyList()
        )
        val fakeRepo = FakeProjectsRepository(
            listHandler = { _, _, supervisorId, _, _ ->
                capturedFilters += supervisorId to null
                ApiResult.Success(PageResponse(emptyList(), 0, 20, 0, 0))
            },
            createHandler = {
                createGate.await()
                ApiResult.Success(createdDetails)
            }
        )
        val holder = ProjectsListStateHolder(fakeRepo, currentUserProvider = { supervisor })

        holder.setSupervisorId("  u-sup  ")
        assertEquals("u-sup", holder.state.value.supervisorId)
        holder.setSort("plannedEndDate,asc")
        assertEquals("plannedEndDate,asc", holder.state.value.sort)
        assertEquals("u-sup", capturedFilters.last().first)

        val req = CreateProjectRequest("New", "Addr 1", "Desc", supervisor.id)
        val firstJob = async { holder.createProject(req) }
        testScheduler.runCurrent()
        assertTrue(holder.state.value.isCreatingProject)

        // Concurrent second createProject is blocked atomically
        assertIs<ApiResult.Failure>(holder.createProject(req))

        createGate.complete(Unit)
        assertIs<ApiResult.Success<ProjectDetails>>(firstJob.await())
        assertFalse(holder.state.value.isCreatingProject)
    }

    @Test
    fun notificationsStateHolderUpdatesUnreadCountPaginationAndIgnoresStaleMutationsAfterReset() = runTest {
        val n1 = NotificationItem(
            id = "n-1",
            type = NotificationType.MATERIAL_REQUEST_CREATED,
            title = "Grout missing",
            body = "Need 2 bags",
            projectId = "p-1",
            isRead = false,
            createdAt = "2026-01-01T00:00:00Z"
        )
        val n2 = NotificationItem(
            id = "n-2",
            type = NotificationType.STAGE_ASSIGNED,
            title = "Assigned",
            body = "You were assigned",
            projectId = "p-2",
            isRead = false,
            createdAt = "2026-01-01T01:00:00Z"
        )
        val slowMarkAllGate = CompletableDeferred<Unit>()
        var blockMarkAll = false

        val fakeRepo = FakeNotificationsRepository(
            listHandler = { unreadOnly, page, _ ->
                val list = if (page == 0) listOf(n1) else listOf(n2)
                ApiResult.Success(
                    NotificationListResponse(
                        items = if (unreadOnly == true) list.filter { !it.isRead } else list,
                        unreadCount = 2,
                        page = page,
                        size = 1,
                        totalElements = 2,
                        totalPages = 2
                    )
                )
            },
            markAsReadHandler = { id ->
                val target = if (id == "n-1") n1 else n2
                ApiResult.Success(target.copy(isRead = true, readAt = "2026-01-01T02:00:00Z"))
            },
            markAllHandler = {
                if (blockMarkAll) {
                    blockMarkAll = false
                    slowMarkAllGate.await()
                }
                ApiResult.Success(Unit)
            }
        )

        val holder = NotificationsStateHolder(fakeRepo, pageSize = 1)
        assertIs<ApiResult.Success<*>>(holder.refresh())
        assertEquals(listOf("n-1"), holder.state.value.items.map { it.id })
        assertTrue(holder.state.value.hasMore)

        // Pagination appends page 1
        assertIs<ApiResult.Success<*>>(holder.loadNextPage())
        assertEquals(listOf("n-1", "n-2"), holder.state.value.items.map { it.id })
        assertFalse(holder.state.value.hasMore)

        // Marking n-1 read decrements unreadCount 2 -> 1, second call is idempotent
        assertIs<ApiResult.Success<*>>(holder.markAsRead("n-1"))
        assertEquals(1L, holder.state.value.unreadCount)
        assertIs<ApiResult.Success<*>>(holder.markAsRead("n-1"))
        assertEquals(1L, holder.state.value.unreadCount)

        // Stale markAllAsRead finishing after reset() + new refresh() must NOT wipe the new user's notifications
        blockMarkAll = true
        val staleMarkAllJob = async { holder.markAllAsRead() }
        testScheduler.runCurrent()

        holder.reset()
        assertIs<ApiResult.Success<*>>(holder.refresh())
        assertEquals(2L, holder.state.value.unreadCount)

        slowMarkAllGate.complete(Unit)
        staleMarkAllJob.await()
        assertEquals(2L, holder.state.value.unreadCount)
        assertEquals(listOf("n-1"), holder.state.value.items.map { it.id })
    }

    private fun summary(id: String, status: ProjectStatus) = ProjectSummary(
        id = id,
        title = "Project $id",
        address = "Addr $id",
        status = status,
        supervisorId = supervisor.id,
        createdAt = "2026-01-01T00:00:00Z",
        updatedAt = "2026-01-01T00:00:00Z"
    )

    private fun sampleProjectDetails(
        status: ProjectStatus,
        stageStatus: StageStatus,
        assignments: List<StageAssignment>
    ) = ProjectDetails(
        id = "p-1",
        title = "Bathroom",
        address = "Main 1",
        description = "Renovation",
        status = status,
        supervisorId = supervisor.id,
        createdById = "u-admin",
        createdAt = "2026-01-01T00:00:00Z",
        updatedAt = "2026-01-01T00:00:00Z",
        stages = listOf(
            StageDetails(
                id = "s-1",
                projectId = "p-1",
                title = "Main stage",
                status = stageStatus,
                sortOrder = 1,
                assignments = assignments
            )
        ),
        counters = ProjectCounters(1, 0, assignments.size)
    )
}

private class SequentialIdempotencyKeyGenerator(vararg keys: String) : IdempotencyKeyGenerator {
    private val queue = ArrayDeque(keys.toList())
    override fun generate(): String = queue.removeFirst()
}

private class FakeProjectsRepository(
    private val listHandler: suspend (ProjectView, Boolean?, String?, String?, Int) -> ApiResult<PageResponse<ProjectSummary>> =
        { _, _, _, _, _ -> ApiResult.Success(PageResponse(emptyList(), 0, 20, 0, 0)) },
    private val createHandler: suspend (CreateProjectRequest) -> ApiResult<ProjectDetails> = {
        error("createHandler not configured")
    },
    private val detailsHandler: suspend (String) -> ApiResult<ProjectDetails> = {
        ApiResult.Failure(ApiError.Http(404, ApiErrorCodes.NOT_FOUND, "Not Found", null))
    },
    private val changeStatusHandler: suspend (String, ChangeProjectStatusRequest) -> ApiResult<ProjectDetails> = { _, _ ->
        error("changeStatusHandler not configured")
    },
    private val claimHandler: suspend (String, String) -> ApiResult<StageAssignment> = { _, _ ->
        error("claimHandler not configured")
    },
    private val startHandler: suspend (String, String) -> ApiResult<StageDetails> = { _, _ ->
        error("startHandler not configured")
    },
    private val completeHandler: suspend (String, String, String?) -> ApiResult<StageDetails> = { _, _, _ ->
        error("completeHandler not configured")
    },
    private val closeHandler: suspend (String, String) -> ApiResult<ProjectDetails> = { _, _ ->
        error("closeHandler not configured")
    }
) : ProjectsRepository {
    override suspend fun listProjects(
        view: ProjectView,
        assignedToMe: Boolean?,
        supervisorId: String?,
        search: String?,
        page: Int,
        size: Int,
        sort: String?
    ) = listHandler(view, assignedToMe, supervisorId, search, page)

    override suspend fun createProject(request: CreateProjectRequest): ApiResult<ProjectDetails> =
        createHandler(request)

    override suspend fun getProjectDetails(projectId: String) = detailsHandler(projectId)
    override suspend fun updateProject(projectId: String, request: UpdateProjectRequest) = error("not used")
    override suspend fun changeProjectStatus(projectId: String, request: ChangeProjectStatusRequest) =
        changeStatusHandler(projectId, request)
    override suspend fun closeProject(projectId: String, closureReason: String) = closeHandler(projectId, closureReason)
    override suspend fun updateStage(projectId: String, stageId: String, request: UpdateStageRequest) = error("not used")
    override suspend fun claimStage(projectId: String, stageId: String) = claimHandler(projectId, stageId)
    override suspend fun assignUsers(projectId: String, stageId: String, userIds: List<String>) = error("not used")
    override suspend fun unassignUser(projectId: String, stageId: String, userId: String) = error("not used")
    override suspend fun startStage(projectId: String, stageId: String) = startHandler(projectId, stageId)
    override suspend fun completeStage(projectId: String, stageId: String, completionSummary: String?) =
        completeHandler(projectId, stageId, completionSummary)
}

private class FakeMaterialsAndCommentsRepository(
    private val listMaterialsHandler: suspend () -> ApiResult<PageResponse<MaterialRequest>> = {
        ApiResult.Success(PageResponse(emptyList(), 0, 50, 0, 0))
    },
    private val listCommentsHandler: suspend () -> ApiResult<PageResponse<ProjectComment>> = {
        ApiResult.Success(PageResponse(emptyList(), 0, 50, 0, 0))
    },
    private val createMaterialHandler: suspend (String, String, String?, String?, String?) -> ApiResult<MaterialRequest> =
        { _, _, _, _, _ -> error("createMaterialHandler not configured") },
    private val updateMaterialStatusHandler: suspend (String, String, MaterialRequestStatus) -> ApiResult<MaterialRequest> =
        { _, _, _ -> error("updateMaterialStatusHandler not configured") },
    private val createCommentHandler: suspend (String, String, String?) -> ApiResult<ProjectComment> =
        { _, _, _ -> error("createCommentHandler not configured") }
) : MaterialsAndCommentsRepository {
    override suspend fun listMaterialRequests(
        projectId: String,
        status: MaterialRequestStatus?,
        page: Int,
        size: Int,
        sort: String?
    ): ApiResult<PageResponse<MaterialRequest>> = listMaterialsHandler()

    override suspend fun createMaterialRequest(
        projectId: String,
        itemName: String,
        quantityNote: String?,
        stageId: String?,
        idempotencyKey: String?
    ) = createMaterialHandler(projectId, itemName, quantityNote, stageId, idempotencyKey)

    override suspend fun updateMaterialRequestStatus(
        projectId: String,
        requestId: String,
        status: MaterialRequestStatus
    ): ApiResult<MaterialRequest> = updateMaterialStatusHandler(projectId, requestId, status)

    override suspend fun listComments(
        projectId: String,
        page: Int,
        size: Int,
        sort: String?
    ): ApiResult<PageResponse<ProjectComment>> = listCommentsHandler()

    override suspend fun createComment(
        projectId: String,
        content: String,
        idempotencyKey: String?
    ) = createCommentHandler(projectId, content, idempotencyKey)
}

private class FakeAttachmentsRepository(
    private val listAttachmentsHandler: suspend () -> ApiResult<PageResponse<AttachmentItem>> = {
        ApiResult.Success(PageResponse(emptyList(), 0, 50, 0, 0))
    },
    private val uploadHandler: suspend (String, AttachmentType, AttachmentUploadPayload, String?) -> ApiResult<AttachmentItem> =
        { _, _, _, _ -> error("uploadHandler not configured") },
    private val downloadHandler: suspend (String, String) -> ApiResult<DownloadedAttachment> =
        { _, _ -> error("downloadHandler not configured") },
    private val deleteHandler: suspend (String, String) -> ApiResult<Unit> =
        { _, _ -> error("deleteHandler not configured") }
) : AttachmentsRepository {
    override suspend fun listAttachments(
        projectId: String,
        type: AttachmentType?,
        page: Int,
        size: Int,
        sort: String?
    ): ApiResult<PageResponse<AttachmentItem>> = listAttachmentsHandler()

    override suspend fun uploadAttachment(
        projectId: String,
        type: AttachmentType,
        payload: AttachmentUploadPayload,
        stageId: String?
    ): ApiResult<AttachmentItem> = uploadHandler(projectId, type, payload, stageId)

    override suspend fun downloadAttachment(
        projectId: String,
        attachmentId: String
    ): ApiResult<DownloadedAttachment> = downloadHandler(projectId, attachmentId)

    override suspend fun deleteAttachment(
        projectId: String,
        attachmentId: String
    ): ApiResult<Unit> = deleteHandler(projectId, attachmentId)
}

private class FakeNotificationsRepository(
    private val listHandler: suspend (Boolean?, Int, Int) -> ApiResult<NotificationListResponse>,
    private val markAsReadHandler: suspend (String) -> ApiResult<NotificationItem>,
    private val markAllHandler: suspend () -> ApiResult<Unit> = { ApiResult.Success(Unit) }
) : NotificationsRepository {
    override suspend fun listNotifications(
        unreadOnly: Boolean?,
        page: Int,
        size: Int,
        sort: String?
    ) = listHandler(unreadOnly, page, size)

    override suspend fun markAsRead(notificationId: String) = markAsReadHandler(notificationId)
    override suspend fun markAllAsRead() = markAllHandler()
}

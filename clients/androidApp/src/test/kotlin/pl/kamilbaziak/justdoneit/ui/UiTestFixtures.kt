/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui

import pl.kamilbaziak.justdoneit.domain.MaterialRequestDraftState
import pl.kamilbaziak.justdoneit.domain.ProjectDetailsUiState
import pl.kamilbaziak.justdoneit.domain.ProjectPermissions
import pl.kamilbaziak.justdoneit.domain.StagePermissions
import pl.kamilbaziak.justdoneit.model.AssignmentSource
import pl.kamilbaziak.justdoneit.model.MaterialRequest
import pl.kamilbaziak.justdoneit.model.MaterialRequestStatus
import pl.kamilbaziak.justdoneit.model.ProjectComment
import pl.kamilbaziak.justdoneit.model.ProjectCounters
import pl.kamilbaziak.justdoneit.model.ProjectDetails
import pl.kamilbaziak.justdoneit.model.ProjectStatus
import pl.kamilbaziak.justdoneit.model.ProjectSummary
import pl.kamilbaziak.justdoneit.model.StageAssignment
import pl.kamilbaziak.justdoneit.model.StageDetails
import pl.kamilbaziak.justdoneit.model.StageStatus
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectDetailScreenUiState

internal object UiTestFixtures {
    val superAdminUser = UserProfile(
        id = "user-super-admin",
        username = "superadmin",
        fullName = "Platform Super Admin",
        email = "superadmin@justdoneit.pl",
        specialization = "Platform",
        role = UserRole.SUPER_ADMIN,
        mustChangePassword = false,
        isActive = true
    )

    val adminUser = UserProfile(
        id = "user-admin",
        username = "k.baziak",
        fullName = "Kamil Baziak",
        email = "kamil@justdoneit.pl",
        phone = "+48601200100",
        specialization = "Właściciel / Nadzór",
        role = UserRole.ADMIN,
        mustChangePassword = false,
        isActive = true,
        companyId = "company-jdi",
        companySlug = "justdoneit",
        companyName = "JustDoneIt Wykończenia"
    )

    val activeProjectSummary = ProjectSummary(
        id = "project-active-1",
        title = "Wykończenie łazienki Mokotowska",
        address = "ul. Mokotowska 12/4, Warszawa",
        status = ProjectStatus.IN_PROGRESS,
        startDate = "2026-12-10",
        plannedEndDate = "2027-01-20",
        supervisorId = "user-supervisor",
        supervisorFullName = "Marek Kowalski",
        mainStageId = "stage-1",
        activeAssignmentsCount = 2,
        openMaterialRequestsCount = 1,
        createdAt = "2026-12-08T08:00:00Z",
        updatedAt = "2026-12-28T10:15:00Z"
    )

    val poolProjectSummary = ProjectSummary(
        id = "project-pool-1",
        title = "Zabudowa kuchni ul. Prosta",
        address = "ul. Prosta 18, Warszawa",
        status = ProjectStatus.PLANNED,
        startDate = "2027-01-05",
        plannedEndDate = "2027-01-28",
        supervisorId = "user-supervisor",
        supervisorFullName = "Marek Kowalski",
        mainStageId = "stage-pool-1",
        activeAssignmentsCount = 0,
        openMaterialRequestsCount = 0,
        createdAt = "2026-12-20T09:00:00Z",
        updatedAt = "2026-12-28T09:00:00Z"
    )

    private val activeStage = StageDetails(
        id = "stage-1",
        projectId = "project-active-1",
        title = "Hydroizolacja i płytki",
        description = "Układanie gresu wielkoformatowego i spoinowanie.",
        toolsToBring = listOf("Poziomica laserowa", "Przecinarka do gresu"),
        status = StageStatus.IN_PROGRESS,
        startedAt = "2026-12-12T08:00:00Z",
        sortOrder = 1,
        assignments = listOf(
            StageAssignment(
                id = "assignment-1",
                stageId = "stage-1",
                userId = "user-worker",
                userFullName = "Tomasz Nowak",
                userSpecialization = "Glazurnik",
                assignedById = "user-supervisor",
                assignedByFullName = "Marek Kowalski",
                assignmentSource = AssignmentSource.ASSIGNED,
                startedAt = "2026-12-12T08:00:00Z"
            )
        )
    )

    val activeProjectDetails = ProjectDetails(
        id = "project-active-1",
        title = "Wykończenie łazienki Mokotowska",
        address = "ul. Mokotowska 12/4, Warszawa",
        description = "Kompleksowy remont łazienki pod klucz.",
        status = ProjectStatus.IN_PROGRESS,
        startDate = "2026-12-10",
        plannedEndDate = "2027-01-20",
        supervisorId = "user-supervisor",
        supervisorFullName = "Marek Kowalski",
        createdById = "user-admin",
        createdByFullName = "Kamil Baziak",
        createdAt = "2026-12-08T08:00:00Z",
        updatedAt = "2026-12-28T10:15:00Z",
        stages = listOf(activeStage),
        counters = ProjectCounters(totalStages = 1, completedStages = 0, activeAssignmentsCount = 1)
    )

    val closedProjectDetails = activeProjectDetails.copy(
        id = "project-closed-1",
        title = "Remont biura Marszałkowska",
        status = ProjectStatus.CLOSED,
        closureReason = "Odbiór końcowy bez uwag.",
        closedAt = "2026-12-27T15:30:00Z",
        closedById = "user-admin",
        closedByFullName = "Kamil Baziak"
    )

    val sampleMaterialRequest = MaterialRequest(
        id = "material-1",
        projectId = activeProjectDetails.id,
        stageId = activeStage.id,
        requestedById = "user-worker",
        requestedByFullName = "Tomasz Nowak",
        targetSupervisorId = "user-supervisor",
        targetSupervisorFullName = "Marek Kowalski",
        itemName = "Klej do płytek C2TE",
        quantityNote = "4 worki po 25 kg",
        status = MaterialRequestStatus.OPEN,
        createdAt = "2026-12-23T11:20:00Z"
    )

    private val sampleComment = ProjectComment(
        id = "comment-1",
        projectId = activeProjectDetails.id,
        authorId = "user-supervisor",
        authorFullName = "Marek Kowalski",
        content = "Inwestor zaakceptował jasnoszarą fugę.",
        createdAt = "2026-12-23T16:05:00Z"
    )

    val managerPermissions = ProjectPermissions(
        isReadOnly = false,
        isManager = true,
        isAssignedToProject = false,
        canViewProjectResources = true,
        canEditProject = true,
        canChangeSupervisor = true,
        canMarkDelayed = true,
        canCloseProject = true,
        canReportMaterialRequest = true,
        canUpdateMaterialRequestStatus = true,
        canUploadPlanPdf = true,
        canUploadPhoto = true,
        canAddComment = true,
        stagePermissionsById = mapOf(
            activeStage.id to StagePermissions(
                isInPool = false,
                isAssignedToCurrentUser = false,
                canEditStage = true,
                canManageAssignments = true,
                canClaim = false,
                canStart = false,
                canComplete = true
            )
        ),
        projectId = activeProjectDetails.id,
        currentUserId = adminUser.id
    )

    val closedReadOnlyPermissions = ProjectPermissions(
        isReadOnly = true,
        isManager = true,
        isAssignedToProject = false,
        canViewProjectResources = true,
        projectId = closedProjectDetails.id,
        currentUserId = adminUser.id
    )

    val activeProjectDetailUiState = ProjectDetailScreenUiState(
        details = ProjectDetailsUiState(
            projectId = activeProjectDetails.id,
            project = activeProjectDetails,
            permissions = managerPermissions,
            materialRequests = listOf(sampleMaterialRequest),
            materialsTotalCount = 1L,
            comments = listOf(sampleComment),
            commentsTotalCount = 1L,
            attachments = emptyList(),
            attachmentsTotalCount = 0L
        ),
        isFilePickerSupported = true
    )

    val closedProjectDetailUiState = ProjectDetailScreenUiState(
        details = ProjectDetailsUiState(
            projectId = closedProjectDetails.id,
            project = closedProjectDetails,
            permissions = closedReadOnlyPermissions,
            materialRequests = listOf(sampleMaterialRequest.copy(status = MaterialRequestStatus.RESOLVED)),
            materialsTotalCount = 1L,
            comments = listOf(sampleComment),
            commentsTotalCount = 1L,
            attachments = emptyList(),
            attachmentsTotalCount = 0L
        ),
        isFilePickerSupported = true
    )

    val workerRestrictedPermissions = ProjectPermissions(
        isReadOnly = false,
        isManager = false,
        isAssignedToProject = true,
        canViewProjectResources = true,
        canReportMaterialRequest = true,
        canUploadPhoto = true,
        canAddComment = true,
        stagePermissionsById = mapOf(
            activeStage.id to StagePermissions(
                isInPool = false,
                isAssignedToCurrentUser = true,
                canStart = true
            )
        ),
        projectId = activeProjectDetails.id,
        currentUserId = "user-worker"
    )

    val retryMaterialDraftState = MaterialRequestDraftState(
        itemName = "Fuga elastyczna",
        quantityNote = "3 worki",
        error = ApiError.Network("Timeout")
    )
}

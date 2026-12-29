/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.projectdetail

import pl.kamilbaziak.justdoneit.domain.ProjectDetailsUiState
import pl.kamilbaziak.justdoneit.domain.ProjectPermissions
import pl.kamilbaziak.justdoneit.domain.StagePermissions
import pl.kamilbaziak.justdoneit.model.AssignmentSource
import pl.kamilbaziak.justdoneit.model.AttachmentItem
import pl.kamilbaziak.justdoneit.model.AttachmentType
import pl.kamilbaziak.justdoneit.model.MaterialRequest
import pl.kamilbaziak.justdoneit.model.MaterialRequestStatus
import pl.kamilbaziak.justdoneit.model.ProjectComment
import pl.kamilbaziak.justdoneit.model.ProjectCounters
import pl.kamilbaziak.justdoneit.model.ProjectDetails
import pl.kamilbaziak.justdoneit.model.ProjectStatus
import pl.kamilbaziak.justdoneit.model.StageAssignment
import pl.kamilbaziak.justdoneit.model.StageDetails
import pl.kamilbaziak.justdoneit.model.StageStatus
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model.ProjectDetailScreenUiState

internal object ProjectDetailPreviewFixtures {
    val sampleSupervisor = UserProfile(
        id = "supervisor-1",
        username = "m.kowalski",
        fullName = "Marek Kowalski",
        specialization = "Brygadzista",
        role = UserRole.SUPERVISOR,
        mustChangePassword = false,
        isActive = true
    )

    val sampleWorker = UserProfile(
        id = "worker-1",
        username = "t.nowak",
        fullName = "Tomasz Nowak",
        specialization = "Glazurnik",
        role = UserRole.WORKER,
        mustChangePassword = false,
        isActive = true
    )

    val sampleAssignment = StageAssignment(
        id = "assignment-1",
        stageId = "stage-1",
        userId = sampleWorker.id,
        userFullName = sampleWorker.fullName,
        userSpecialization = sampleWorker.specialization,
        assignedById = sampleSupervisor.id,
        assignedByFullName = sampleSupervisor.fullName,
        assignmentSource = AssignmentSource.ASSIGNED,
        startedAt = "2026-12-21T08:00:00Z"
    )

    val sampleStage = StageDetails(
        id = "stage-1",
        projectId = "project-1",
        title = "Wykończenie łazienki",
        description = "Hydroizolacja, układanie płytek wielkoformatowych i biały montaż.",
        toolsToBring = listOf("Poziomica laserowa", "Przecinarka do gresu", "Mieszadło"),
        status = StageStatus.IN_PROGRESS,
        startedAt = "2026-12-21T08:00:00Z",
        sortOrder = 1,
        assignments = listOf(sampleAssignment)
    )

    val sampleProject = ProjectDetails(
        id = "project-1",
        title = "Apartament Mokotowska 12",
        address = "ul. Mokotowska 12/4, Warszawa",
        description = "Kompleksowe wykończenie łazienki i kuchni pod klucz.",
        status = ProjectStatus.IN_PROGRESS,
        startDate = "2026-12-20",
        plannedEndDate = "2027-01-15",
        supervisorId = sampleSupervisor.id,
        supervisorFullName = sampleSupervisor.fullName,
        createdById = "admin-1",
        createdByFullName = "Kamil Baziak",
        createdAt = "2026-12-18T10:00:00Z",
        updatedAt = "2026-12-22T09:15:00Z",
        stages = listOf(sampleStage),
        counters = ProjectCounters(totalStages = 1, completedStages = 0, activeAssignmentsCount = 1)
    )

    val sampleClosedProject = sampleProject.copy(
        status = ProjectStatus.CLOSED,
        closureReason = "Odbiór końcowy bez zastrzeżeń.",
        closedAt = "2026-12-27T15:30:00Z",
        closedById = "admin-1",
        closedByFullName = "Kamil Baziak"
    )

    val sampleMaterialRequest = MaterialRequest(
        id = "material-1",
        projectId = sampleProject.id,
        stageId = sampleStage.id,
        requestedById = sampleWorker.id,
        requestedByFullName = sampleWorker.fullName,
        targetSupervisorId = sampleSupervisor.id,
        targetSupervisorFullName = sampleSupervisor.fullName,
        itemName = "Klej do płytek C2TE",
        quantityNote = "4 worki po 25 kg",
        status = MaterialRequestStatus.OPEN,
        createdAt = "2026-12-23T11:20:00Z"
    )

    val samplePdfAttachment = AttachmentItem(
        id = "pdf-1",
        projectId = sampleProject.id,
        stageId = sampleStage.id,
        type = AttachmentType.PLAN_PDF,
        fileName = "rzut_lazienki_v2.pdf",
        mimeType = "application/pdf",
        fileSizeBytes = 2_450_000L,
        uploadedById = sampleSupervisor.id,
        uploadedByFullName = sampleSupervisor.fullName,
        createdAt = "2026-12-19T09:00:00Z"
    )

    val samplePhotoAttachment = AttachmentItem(
        id = "photo-1",
        projectId = sampleProject.id,
        stageId = sampleStage.id,
        type = AttachmentType.SITE_PHOTO,
        fileName = "hydroizolacja_01.jpg",
        mimeType = "image/jpeg",
        fileSizeBytes = 1_120_000L,
        uploadedById = sampleWorker.id,
        uploadedByFullName = sampleWorker.fullName,
        createdAt = "2026-12-22T14:40:00Z"
    )

    val sampleComment = ProjectComment(
        id = "comment-1",
        projectId = sampleProject.id,
        authorId = sampleSupervisor.id,
        authorFullName = sampleSupervisor.fullName,
        content = "Inwestor zaakceptował fugę w kolorze jasnoszarym. Zaczynamy spoinowanie w poniedziałek.",
        createdAt = "2026-12-23T16:05:00Z"
    )

    val sampleManagerPermissions = ProjectPermissions(
        isReadOnly = false,
        isManager = true,
        isAssignedToProject = false,
        canViewProjectResources = true,
        canEditProject = true,
        canChangeSupervisor = false,
        canMarkDelayed = true,
        canCloseProject = true,
        canReportMaterialRequest = true,
        canUpdateMaterialRequestStatus = true,
        canUploadPlanPdf = true,
        canUploadPhoto = true,
        canAddComment = true,
        stagePermissionsById = mapOf(
            sampleStage.id to StagePermissions(
                isInPool = false,
                isAssignedToCurrentUser = false,
                canEditStage = true,
                canManageAssignments = true,
                canClaim = false,
                canStart = false,
                canComplete = true
            )
        ),
        projectId = sampleProject.id,
        currentUserId = sampleSupervisor.id
    )

    val sampleScreenUiState = ProjectDetailScreenUiState(
        details = ProjectDetailsUiState(
            projectId = sampleProject.id,
            project = sampleProject,
            permissions = sampleManagerPermissions,
            materialRequests = listOf(sampleMaterialRequest),
            materialsTotalCount = 1L,
            comments = listOf(sampleComment),
            commentsTotalCount = 1L,
            attachments = listOf(samplePdfAttachment, samplePhotoAttachment),
            attachmentsTotalCount = 2L
        ),
        isFilePickerSupported = true
    )
}

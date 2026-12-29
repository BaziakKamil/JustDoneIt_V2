/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import pl.kamilbaziak.justdoneit.model.AssignmentSource
import pl.kamilbaziak.justdoneit.model.AttachmentItem
import pl.kamilbaziak.justdoneit.model.AttachmentType
import pl.kamilbaziak.justdoneit.model.ProjectCounters
import pl.kamilbaziak.justdoneit.model.ProjectDetails
import pl.kamilbaziak.justdoneit.model.ProjectStatus
import pl.kamilbaziak.justdoneit.model.StageAssignment
import pl.kamilbaziak.justdoneit.model.StageDetails
import pl.kamilbaziak.justdoneit.model.StageStatus
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole

class ProjectPermissionsTest {

    private val admin = user("u-admin", UserRole.ADMIN)
    private val assignedSupervisor = user("u-sup-1", UserRole.SUPERVISOR)
    private val otherSupervisor = user("u-sup-2", UserRole.SUPERVISOR)
    private val worker = user("u-worker-1", UserRole.WORKER)

    @Test
    fun rolePermissionsMatchRbacMatrix() {
        val adminPerms = RolePermissions.evaluate(admin)
        assertTrue(adminPerms.canCreateProject)
        assertTrue(adminPerms.canViewTeam)
        assertTrue(adminPerms.canManageTeam)

        val supPerms = RolePermissions.evaluate(assignedSupervisor)
        assertTrue(supPerms.canCreateProject)
        assertTrue(supPerms.canViewTeam)
        assertFalse(supPerms.canManageTeam)

        val workerPerms = RolePermissions.evaluate(worker)
        assertFalse(workerPerms.canCreateProject)
        assertFalse(workerPerms.canViewTeam)
        assertFalse(workerPerms.canManageTeam)

        val inactiveAdmin = RolePermissions.evaluate(admin.copy(isActive = false))
        assertFalse(inactiveAdmin.canCreateProject)
        assertFalse(inactiveAdmin.canManageTeam)

        val mustChangeAdmin = RolePermissions.evaluate(admin.copy(mustChangePassword = true))
        assertFalse(mustChangeAdmin.canCreateProject)
        assertFalse(mustChangeAdmin.canViewTeam)
        assertFalse(mustChangeAdmin.canManageTeam)
    }

    @Test
    fun mustChangePasswordUserGetsReadOnlyProjectPermissions() {
        val activeProject = project(
            status = ProjectStatus.IN_PROGRESS,
            stageStatus = StageStatus.IN_PROGRESS,
            assignments = listOf(activeAssignment(admin.id))
        )
        val perms = ProjectPermissions.evaluate(admin.copy(mustChangePassword = true), activeProject)
        assertTrue(perms.isReadOnly)
        assertFalse(perms.canViewProjectResources)
        assertFalse(perms.canEditProject)
        assertFalse(perms.canCloseProject)
        assertFalse(perms.forStage("s-1").canComplete)
    }

    @Test
    fun completedStageDisallowsAssignmentManagementAndMultiStagePoolChecksProjectWideAssignments() {
        val completedProject = project(
            status = ProjectStatus.COMPLETED,
            stageStatus = StageStatus.COMPLETED,
            assignments = listOf(activeAssignment(worker.id))
        )
        val completedPerms = ProjectPermissions.evaluate(assignedSupervisor, completedProject)
        assertFalse(completedPerms.forStage("s-1").canManageAssignments)
        assertFalse(completedPerms.forStage("s-1").canClaim)

        // Multi-stage IN_PROGRESS project with active assignment on s-1 means sibling s-2 is NOT in POOL
        val multiStage = ProjectDetails(
            id = "p-1",
            title = "Multi",
            address = "Oak 1",
            description = "Two stages",
            status = ProjectStatus.IN_PROGRESS,
            supervisorId = assignedSupervisor.id,
            createdById = admin.id,
            createdAt = "2026-01-01T00:00:00Z",
            updatedAt = "2026-01-01T00:00:00Z",
            stages = listOf(
                StageDetails(
                    id = "s-1",
                    projectId = "p-1",
                    title = "Stage 1",
                    status = StageStatus.IN_PROGRESS,
                    sortOrder = 1,
                    assignments = listOf(activeAssignment(worker.id))
                ),
                StageDetails(
                    id = "s-2",
                    projectId = "p-1",
                    title = "Stage 2",
                    status = StageStatus.PENDING,
                    sortOrder = 2,
                    assignments = emptyList()
                )
            ),
            counters = ProjectCounters(totalStages = 2, completedStages = 0, activeAssignmentsCount = 1)
        )
        val multiPerms = ProjectPermissions.evaluate(worker, multiStage)
        assertFalse(multiPerms.forStage("s-2").isInPool)
        assertFalse(multiPerms.forStage("s-2").canClaim)
    }

    @Test
    fun unassignedWorkerCannotViewResourcesOrDeletePreviouslyUploadedAttachment() {
        val poolProject = project(
            status = ProjectStatus.PLANNED,
            stageStatus = StageStatus.PENDING,
            assignments = listOf(
                activeAssignment(worker.id).copy(finishedAt = "2026-01-02T00:00:00Z")
            )
        )
        val perms = ProjectPermissions.evaluate(worker, poolProject)
        assertFalse(perms.canViewProjectResources)
        assertFalse(perms.canDeleteAttachment(attachment(uploadedById = worker.id)))
        assertTrue(perms.forStage("s-1").isInPool)

        val assignedPerms = ProjectPermissions.evaluate(
            worker,
            project(
                status = ProjectStatus.IN_PROGRESS,
                stageStatus = StageStatus.IN_PROGRESS,
                assignments = listOf(activeAssignment(worker.id))
            )
        )
        assertTrue(assignedPerms.canViewProjectResources)
        assertFalse(
            assignedPerms.canDeleteAttachment(
                attachment(uploadedById = worker.id).copy(projectId = "other-project")
            )
        )
    }

    @Test
    fun allowedMaterialRequestTransitionsMatchBackendWorkflow() {
        val activeProject = project(
            status = ProjectStatus.IN_PROGRESS,
            stageStatus = StageStatus.IN_PROGRESS,
            assignments = listOf(activeAssignment(worker.id))
        )
        val supPerms = ProjectPermissions.evaluate(assignedSupervisor, activeProject)
        val workerPerms = ProjectPermissions.evaluate(worker, activeProject)

        val openReq = pl.kamilbaziak.justdoneit.model.MaterialRequest(
            id = "m-1",
            projectId = "p-1",
            requestedById = worker.id,
            targetSupervisorId = assignedSupervisor.id,
            itemName = "Grout",
            status = pl.kamilbaziak.justdoneit.model.MaterialRequestStatus.OPEN,
            createdAt = "2026-01-01T00:00:00Z"
        )
        assertEquals(
            listOf(
                pl.kamilbaziak.justdoneit.model.MaterialRequestStatus.PREPARED,
                pl.kamilbaziak.justdoneit.model.MaterialRequestStatus.RESOLVED
            ),
            supPerms.allowedMaterialRequestTransitions(openReq)
        )
        assertEquals(
            listOf(pl.kamilbaziak.justdoneit.model.MaterialRequestStatus.RESOLVED),
            supPerms.allowedMaterialRequestTransitions(
                openReq.copy(status = pl.kamilbaziak.justdoneit.model.MaterialRequestStatus.PREPARED)
            )
        )
        assertTrue(
            supPerms.allowedMaterialRequestTransitions(
                openReq.copy(status = pl.kamilbaziak.justdoneit.model.MaterialRequestStatus.RESOLVED)
            ).isEmpty()
        )
        assertTrue(workerPerms.allowedMaterialRequestTransitions(openReq).isEmpty())
    }

    @Test
    fun unassignedWorkerViewingPoolProjectCanOnlyClaim() {
        val poolProject = project(
            status = ProjectStatus.PLANNED,
            stageStatus = StageStatus.PENDING,
            assignments = emptyList()
        )
        val perms = ProjectPermissions.evaluate(worker, poolProject)
        val stagePerms = perms.forStage("s-1")

        assertFalse(perms.isReadOnly)
        assertFalse(perms.isManager)
        assertFalse(perms.isAssignedToProject)
        assertTrue(stagePerms.isInPool)
        assertTrue(stagePerms.canClaim)
        assertFalse(stagePerms.canStart)
        assertFalse(stagePerms.canComplete)
        assertFalse(perms.canReportMaterialRequest)
        assertFalse(perms.canUploadPhoto)
        assertFalse(perms.canUploadPlanPdf)
        assertFalse(perms.canAddComment)
        assertFalse(perms.canCloseProject)
    }

    @Test
    fun assignedWorkerCanExecuteReportAndDeleteOnlyOwnAttachments() {
        val activeProject = project(
            status = ProjectStatus.IN_PROGRESS,
            stageStatus = StageStatus.IN_PROGRESS,
            assignments = listOf(activeAssignment(worker.id))
        )
        val perms = ProjectPermissions.evaluate(worker, activeProject)
        val stagePerms = perms.forStage("s-1")

        assertFalse(perms.isManager)
        assertTrue(perms.isAssignedToProject)
        assertFalse(stagePerms.isInPool)
        assertFalse(stagePerms.canClaim)
        assertFalse(stagePerms.canStart)
        assertTrue(stagePerms.canComplete)
        assertTrue(perms.canReportMaterialRequest)
        assertFalse(perms.canUpdateMaterialRequestStatus)
        assertFalse(perms.canUploadPlanPdf)
        assertTrue(perms.canUploadPhoto)
        assertTrue(perms.canAddComment)
        assertFalse(perms.canEditProject)
        assertFalse(perms.canCloseProject)

        val ownPhoto = attachment(uploadedById = worker.id)
        val supervisorPlan = attachment(uploadedById = assignedSupervisor.id)
        assertTrue(perms.canDeleteAttachment(ownPhoto))
        assertFalse(perms.canDeleteAttachment(supervisorPlan))
    }

    @Test
    fun assignedSupervisorHasManagerRightsExceptChangingSupervisor() {
        val project = project(
            status = ProjectStatus.IN_PROGRESS,
            stageStatus = StageStatus.IN_PROGRESS,
            assignments = listOf(activeAssignment(worker.id))
        )
        val supPerms = ProjectPermissions.evaluate(assignedSupervisor, project)
        assertTrue(supPerms.isManager)
        assertTrue(supPerms.canEditProject)
        assertFalse(supPerms.canChangeSupervisor)
        assertTrue(supPerms.canMarkDelayed)
        assertTrue(supPerms.canCloseProject)
        assertTrue(supPerms.canUpdateMaterialRequestStatus)
        assertTrue(supPerms.canUploadPlanPdf)
        assertTrue(supPerms.canDeleteAttachment(attachment(uploadedById = worker.id)))

        val adminPerms = ProjectPermissions.evaluate(admin, project)
        assertTrue(adminPerms.canChangeSupervisor)

        val nonAssignedSupPerms = ProjectPermissions.evaluate(otherSupervisor, project)
        assertFalse(nonAssignedSupPerms.isManager)
        assertFalse(nonAssignedSupPerms.canEditProject)
        assertFalse(nonAssignedSupPerms.canCloseProject)
    }

    @Test
    fun delayedAndCompletedTransitionsMatchBackendWorkflowRules() {
        val delayedBeforeStart = project(
            status = ProjectStatus.DELAYED,
            stageStatus = StageStatus.PENDING,
            assignments = emptyList()
        )
        val permsBeforeStart = ProjectPermissions.evaluate(assignedSupervisor, delayedBeforeStart)
        assertFalse(permsBeforeStart.canMarkDelayed)
        assertTrue(permsBeforeStart.canResumeFromDelayed)
        assertEquals(ProjectStatus.PLANNED, permsBeforeStart.resumeStatusFromDelayed)
        // DELAYED project is NOT in POOL
        assertFalse(permsBeforeStart.forStage("s-1").isInPool)
        assertFalse(permsBeforeStart.forStage("s-1").canClaim)

        val delayedAfterStart = project(
            status = ProjectStatus.DELAYED,
            stageStatus = StageStatus.IN_PROGRESS,
            assignments = listOf(activeAssignment(worker.id))
        )
        val permsAfterStart = ProjectPermissions.evaluate(assignedSupervisor, delayedAfterStart)
        assertEquals(ProjectStatus.IN_PROGRESS, permsAfterStart.resumeStatusFromDelayed)

        val completed = project(
            status = ProjectStatus.COMPLETED,
            stageStatus = StageStatus.COMPLETED,
            assignments = listOf(activeAssignment(worker.id))
        )
        val completedPerms = ProjectPermissions.evaluate(assignedSupervisor, completed)
        assertFalse(completedPerms.canMarkDelayed)
        assertNull(completedPerms.resumeStatusFromDelayed)
        assertTrue(completedPerms.canReopenCompleted)
        assertTrue(completedPerms.canCloseProject)
    }

    @Test
    fun closedProjectIsStrictlyReadOnlyEvenForAdmin() {
        val closedProject = project(
            status = ProjectStatus.CLOSED,
            stageStatus = StageStatus.COMPLETED,
            assignments = listOf(activeAssignment(admin.id)),
            closureReason = "Handed over to client"
        )
        val perms = ProjectPermissions.evaluate(admin, closedProject)
        val stagePerms = perms.forStage("s-1")

        assertTrue(perms.isReadOnly)
        assertFalse(perms.canEditProject)
        assertFalse(perms.canChangeSupervisor)
        assertFalse(perms.canMarkDelayed)
        assertFalse(perms.canResumeFromDelayed)
        assertFalse(perms.canReopenCompleted)
        assertFalse(perms.canCloseProject)
        assertFalse(perms.canReportMaterialRequest)
        assertFalse(perms.canUpdateMaterialRequestStatus)
        assertFalse(perms.canUploadPlanPdf)
        assertFalse(perms.canUploadPhoto)
        assertFalse(perms.canAddComment)
        assertFalse(perms.canDeleteAttachment(attachment(uploadedById = admin.id)))

        assertFalse(stagePerms.isInPool)
        assertFalse(stagePerms.canEditStage)
        assertFalse(stagePerms.canManageAssignments)
        assertFalse(stagePerms.canClaim)
        assertFalse(stagePerms.canStart)
        assertFalse(stagePerms.canComplete)
    }

    @Test
    fun superAdminIsDeniedAllCompanyRoleAndProjectPermissions() {
        val superAdmin = user("sa-1", UserRole.SUPER_ADMIN)
        val rolePerms = RolePermissions.evaluate(superAdmin)
        assertFalse(rolePerms.canCreateProject)
        assertFalse(rolePerms.canViewTeam)
        assertFalse(rolePerms.canManageTeam)

        val proj = project(
            status = ProjectStatus.PLANNED,
            stageStatus = StageStatus.PENDING,
            assignments = emptyList()
        )
        val perms = ProjectPermissions.evaluate(superAdmin, proj)
        val stagePerms = perms.forStage("s-1")
        assertFalse(perms.isManager)
        assertFalse(perms.canEditProject)
        assertFalse(perms.canCloseProject)
        assertFalse(perms.canUploadPlanPdf)
        assertFalse(perms.canReportMaterialRequest)
        assertFalse(perms.canAddComment)
        assertFalse(stagePerms.canClaim)
        assertFalse(stagePerms.canStart)
        assertFalse(stagePerms.canComplete)
    }

    private fun user(id: String, role: UserRole) = UserProfile(
        id = id,
        username = id,
        fullName = id,
        specialization = "Spec",
        role = role,
        mustChangePassword = false,
        isActive = true
    )

    private fun activeAssignment(userId: String) = StageAssignment(
        id = "a-$userId",
        stageId = "s-1",
        userId = userId,
        assignmentSource = AssignmentSource.ASSIGNED,
        finishedAt = null
    )

    private fun project(
        status: ProjectStatus,
        stageStatus: StageStatus,
        assignments: List<StageAssignment>,
        closureReason: String? = null
    ) = ProjectDetails(
        id = "p-1",
        title = "Kitchen",
        address = "Oak 10",
        description = "Kitchen fit-out",
        status = status,
        closureReason = closureReason,
        supervisorId = assignedSupervisor.id,
        createdById = admin.id,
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
        counters = ProjectCounters(
            totalStages = 1,
            completedStages = if (stageStatus == StageStatus.COMPLETED) 1 else 0,
            activeAssignmentsCount = assignments.count { it.isActive }
        )
    )

    private fun attachment(uploadedById: String) = AttachmentItem(
        id = "att-1",
        projectId = "p-1",
        type = AttachmentType.SITE_PHOTO,
        fileName = "photo.jpg",
        mimeType = "image/jpeg",
        fileSizeBytes = 1024,
        uploadedById = uploadedById,
        createdAt = "2026-01-01T00:00:00Z"
    )
}

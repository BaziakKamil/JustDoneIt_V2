package pl.kamilbaziak.justdoneit.domain

import pl.kamilbaziak.justdoneit.model.AttachmentItem
import pl.kamilbaziak.justdoneit.model.MaterialRequest
import pl.kamilbaziak.justdoneit.model.MaterialRequestStatus
import pl.kamilbaziak.justdoneit.model.ProjectDetails
import pl.kamilbaziak.justdoneit.model.ProjectStatus
import pl.kamilbaziak.justdoneit.model.StageDetails
import pl.kamilbaziak.justdoneit.model.StageStatus
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole

/**
 * Global role-based UI capabilities independent of a specific project.
 */
data class RolePermissions(
    val canCreateProject: Boolean = false,
    val canViewTeam: Boolean = false,
    val canManageTeam: Boolean = false
) {
    companion object {
        fun evaluate(user: UserProfile?): RolePermissions {
            if (user == null || !user.isActive || user.mustChangePassword) return RolePermissions()
            return RolePermissions(
                canCreateProject = user.role == UserRole.ADMIN || user.role == UserRole.SUPERVISOR,
                canViewTeam = user.role == UserRole.ADMIN || user.role == UserRole.SUPERVISOR,
                canManageTeam = user.role == UserRole.ADMIN
            )
        }
    }
}

/**
 * Stage-level UI capabilities derived from [UserProfile], parent [ProjectDetails], and [StageDetails].
 * Always strictly read-only when the parent project is [ProjectStatus.CLOSED].
 */
data class StagePermissions(
    val isInPool: Boolean = false,
    val isAssignedToCurrentUser: Boolean = false,
    val canEditStage: Boolean = false,
    val canManageAssignments: Boolean = false,
    val canClaim: Boolean = false,
    val canStart: Boolean = false,
    val canComplete: Boolean = false
)

/**
 * Project-level UI capabilities derived from [UserProfile] and [ProjectDetails].
 * Mirrors backend RBAC and the irreversible `CLOSED` read-only invariant so all KMP clients
 * (Android, iOS, Web) render identical allowed actions.
 */
data class ProjectPermissions(
    val isReadOnly: Boolean = true,
    val isManager: Boolean = false,
    val isAssignedToProject: Boolean = false,
    val canViewProjectResources: Boolean = false,
    val canEditProject: Boolean = false,
    val canChangeSupervisor: Boolean = false,
    val canMarkDelayed: Boolean = false,
    /**
     * Target status when resuming a [ProjectStatus.DELAYED] project (`PLANNED` if no stage has
     * started yet, `IN_PROGRESS` once any stage is no longer `PENDING`), or `null` if resuming
     * is not allowed.
     */
    val resumeStatusFromDelayed: ProjectStatus? = null,
    val canReopenCompleted: Boolean = false,
    val canCloseProject: Boolean = false,
    val canReportMaterialRequest: Boolean = false,
    val canUpdateMaterialRequestStatus: Boolean = false,
    val canUploadPlanPdf: Boolean = false,
    val canUploadPhoto: Boolean = false,
    val canAddComment: Boolean = false,
    val stagePermissionsById: Map<String, StagePermissions> = emptyMap(),
    private val projectId: String? = null,
    private val currentUserId: String? = null
) {
    val canResumeFromDelayed: Boolean
        get() = resumeStatusFromDelayed != null

    fun forStage(stageId: String): StagePermissions =
        stagePermissionsById[stageId] ?: StagePermissions()

    fun canDeleteAttachment(attachment: AttachmentItem): Boolean {
        if (isReadOnly || currentUserId == null || projectId == null) return false
        if (attachment.projectId != projectId) return false
        return isManager || (isAssignedToProject && attachment.uploadedById == currentUserId)
    }

    fun allowedMaterialRequestTransitions(request: MaterialRequest): List<MaterialRequestStatus> {
        if (!canUpdateMaterialRequestStatus) return emptyList()
        if (projectId != null && request.projectId != projectId) return emptyList()
        return when (request.status) {
            MaterialRequestStatus.OPEN -> listOf(
                MaterialRequestStatus.PREPARED,
                MaterialRequestStatus.RESOLVED
            )
            MaterialRequestStatus.PREPARED -> listOf(MaterialRequestStatus.RESOLVED)
            MaterialRequestStatus.RESOLVED -> emptyList()
        }
    }

    companion object {
        fun evaluate(user: UserProfile?, project: ProjectDetails?): ProjectPermissions {
            if (user == null || !user.isActive || user.mustChangePassword || project == null) {
                return ProjectPermissions()
            }

            val isClosed = project.status == ProjectStatus.CLOSED
            val isAdmin = user.role == UserRole.ADMIN
            val isAssignedSupervisor =
                user.role == UserRole.SUPERVISOR && project.supervisorId == user.id
            val isManager = isAdmin || isAssignedSupervisor
            val projectHasAnyActiveAssignment =
                project.stages.any { stage -> stage.assignments.any { it.isActive } }

            val stagePermissions = project.stages.associate { stage ->
                stage.id to evaluateStage(
                    userId = user.id,
                    isManager = isManager,
                    projectStatus = project.status,
                    projectHasAnyActiveAssignment = projectHasAnyActiveAssignment,
                    stage = stage
                )
            }
            val isAssignedToProject = stagePermissions.values.any { it.isAssignedToCurrentUser }
            val isExecutorOrManager = isManager || isAssignedToProject

            val resumeStatusFromDelayed = if (!isClosed && isManager && project.status == ProjectStatus.DELAYED) {
                val anyStageStarted = project.stages.any { it.status != StageStatus.PENDING }
                if (anyStageStarted) ProjectStatus.IN_PROGRESS else ProjectStatus.PLANNED
            } else {
                null
            }

            return ProjectPermissions(
                isReadOnly = isClosed,
                isManager = isManager,
                isAssignedToProject = isAssignedToProject,
                canViewProjectResources = isExecutorOrManager,
                canEditProject = !isClosed && isManager,
                canChangeSupervisor = !isClosed && isAdmin,
                canMarkDelayed = !isClosed && isManager &&
                    (project.status == ProjectStatus.PLANNED || project.status == ProjectStatus.IN_PROGRESS),
                resumeStatusFromDelayed = resumeStatusFromDelayed,
                canReopenCompleted = !isClosed && isManager && project.status == ProjectStatus.COMPLETED,
                canCloseProject = !isClosed && isManager,
                canReportMaterialRequest = !isClosed && isExecutorOrManager,
                canUpdateMaterialRequestStatus = !isClosed && isManager,
                canUploadPlanPdf = !isClosed && isManager,
                canUploadPhoto = !isClosed && isExecutorOrManager,
                canAddComment = !isClosed && isExecutorOrManager,
                stagePermissionsById = stagePermissions,
                projectId = project.id,
                currentUserId = user.id
            )
        }

        private fun evaluateStage(
            userId: String,
            isManager: Boolean,
            projectStatus: ProjectStatus,
            projectHasAnyActiveAssignment: Boolean,
            stage: StageDetails
        ): StagePermissions {
            val isClosed = projectStatus == ProjectStatus.CLOSED
            val activeAssignments = stage.assignments.filter { it.isActive }
            val isAssignedToCurrentUser = activeAssignments.any { it.userId == userId }
            val isInPool = !isClosed &&
                (projectStatus == ProjectStatus.PLANNED || projectStatus == ProjectStatus.IN_PROGRESS) &&
                stage.status != StageStatus.COMPLETED &&
                !projectHasAnyActiveAssignment
            val canExecute = isManager || isAssignedToCurrentUser

            return StagePermissions(
                isInPool = isInPool,
                isAssignedToCurrentUser = isAssignedToCurrentUser,
                canEditStage = !isClosed && isManager,
                canManageAssignments = !isClosed && isManager && stage.status != StageStatus.COMPLETED,
                canClaim = isInPool,
                canStart = !isClosed && canExecute && stage.status == StageStatus.PENDING,
                canComplete = !isClosed && canExecute && stage.status == StageStatus.IN_PROGRESS
            )
        }
    }
}

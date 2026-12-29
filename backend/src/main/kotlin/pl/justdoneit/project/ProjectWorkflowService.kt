package pl.justdoneit.project

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import pl.justdoneit.notification.NotificationPublisher
import pl.justdoneit.notification.NotificationType
import pl.justdoneit.project.stage.StageAssignmentEntity
import pl.justdoneit.project.stage.StageAssignmentRepository
import pl.justdoneit.project.stage.StageEntity
import pl.justdoneit.project.stage.StageRepository
import pl.justdoneit.project.stage.StageStatus
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.BadRequestException
import pl.justdoneit.shared.ConflictException
import pl.justdoneit.shared.ForbiddenException
import pl.justdoneit.shared.InputValidation
import pl.justdoneit.shared.ResourceNotFoundException
import pl.justdoneit.shared.UserDisplayLookup
import pl.justdoneit.shared.ValidationException
import java.time.Clock
import java.time.Instant
import java.util.UUID

@Service
class ProjectWorkflowService(
    private val projectRepository: ProjectRepository,
    private val projectStatusHistoryRepository: ProjectStatusHistoryRepository,
    private val stageRepository: StageRepository,
    private val stageAssignmentRepository: StageAssignmentRepository,
    private val projectAccessGuard: ProjectAccessGuard,
    private val projectDetailsAssembler: ProjectDetailsAssembler,
    private val userDisplayLookup: UserDisplayLookup,
    private val notificationPublisher: NotificationPublisher,
    private val clock: Clock
) {
    @Transactional
    fun startStage(actor: AuthenticatedUser, projectId: UUID, stageId: UUID): StageResponse {
        val project = projectAccessGuard.requireVisibleProjectForUpdate(actor, projectId)
        projectAccessGuard.assertNotClosed(project)

        val stage = stageRepository.findByIdAndProjectIdForUpdate(stageId, projectId)
            ?: throw ResourceNotFoundException("Stage not found", ProjectErrorCodes.STAGE_NOT_FOUND)

        val activeAssignment = requireStageExecutorOrManager(actor, project, stage)

        if (stage.status == StageStatus.COMPLETED) {
            throw ConflictException(
                code = ProjectErrorCodes.STAGE_ALREADY_COMPLETED,
                message = "Completed stage cannot be started"
            )
        }

        val now = clock.instant()
        var changed = false
        if (stage.status == StageStatus.PENDING) {
            stage.status = StageStatus.IN_PROGRESS
            stage.startedAt = stage.startedAt ?: now
            stageRepository.save(stage)
            changed = true
        }

        if (activeAssignment != null && activeAssignment.startedAt == null) {
            activeAssignment.startedAt = now
            stageAssignmentRepository.save(activeAssignment)
            changed = true
        }

        // First stage start moves project PLANNED -> IN_PROGRESS; DELAYED stays DELAYED
        if (project.status == ProjectStatus.PLANNED) {
            transitionProjectStatus(project, ProjectStatus.IN_PROGRESS, actor.userId, "Stage started", now)
        } else if (changed) {
            project.updatedAt = now
            projectRepository.save(project)
        }

        val activeAssignments = stageAssignmentRepository.findAllByStageIdAndFinishedAtIsNullOrderByIdAsc(stage.id)
        val usersById = userDisplayLookup.findByIds(
            activeAssignments.flatMap { listOfNotNull(it.userId, it.assignedById) }
        )
        return stage.toResponse(activeAssignments, usersById)
    }

    @Transactional
    fun completeStage(
        actor: AuthenticatedUser,
        projectId: UUID,
        stageId: UUID,
        request: CompleteStageRequest?
    ): StageResponse {
        val project = projectAccessGuard.requireVisibleProjectForUpdate(actor, projectId)
        projectAccessGuard.assertNotClosed(project)

        val stage = stageRepository.findByIdAndProjectIdForUpdate(stageId, projectId)
            ?: throw ResourceNotFoundException("Stage not found", ProjectErrorCodes.STAGE_NOT_FOUND)

        requireStageExecutorOrManager(actor, project, stage)

        when (stage.status) {
            StageStatus.PENDING -> throw ConflictException(
                code = ProjectErrorCodes.INVALID_STAGE_TRANSITION,
                message = "Stage must be started before it can be completed"
            )
            StageStatus.COMPLETED -> throw ConflictException(
                code = ProjectErrorCodes.STAGE_ALREADY_COMPLETED,
                message = "Stage is already completed"
            )
            StageStatus.IN_PROGRESS -> Unit
        }

        val errors = mutableMapOf<String, String>()
        val summary = request?.completionSummary?.let {
            InputValidation.validateOptionalText("completionSummary", it, "Completion summary", errors)
        }
        if (errors.isNotEmpty()) {
            throw ValidationException(errors)
        }

        val now = clock.instant()
        stage.status = StageStatus.COMPLETED
        stage.completedAt = now
        stage.completionSummary = summary
        stageRepository.saveAndFlush(stage)

        val allStagesCompleted = !stageRepository.existsByProjectIdAndStatusNot(project.id, StageStatus.COMPLETED)
        if (allStagesCompleted && project.status != ProjectStatus.COMPLETED) {
            transitionProjectStatus(project, ProjectStatus.COMPLETED, actor.userId, "All stages completed", now)
        } else {
            project.updatedAt = now
            projectRepository.save(project)
        }

        val activeAssignments = stageAssignmentRepository.findAllByStageIdAndFinishedAtIsNullOrderByIdAsc(stage.id)
        val usersById = userDisplayLookup.findByIds(
            activeAssignments.flatMap { listOfNotNull(it.userId, it.assignedById) }
        )
        return stage.toResponse(activeAssignments, usersById)
    }

    @Transactional
    fun changeProjectStatus(
        actor: AuthenticatedUser,
        projectId: UUID,
        request: ChangeProjectStatusRequest
    ): ProjectDetailsResponse {
        val project = projectAccessGuard.requireEditableProjectForUpdate(actor, projectId)
        val now = clock.instant()

        when (request.status) {
            ProjectStatus.DELAYED -> handleTransitionToDelayed(project, actor, request, now)
            ProjectStatus.IN_PROGRESS -> handleTransitionToInProgress(project, actor, request, now)
            ProjectStatus.PLANNED -> handleTransitionToPlanned(project, actor, request, now)
            ProjectStatus.CLOSED -> handleTransitionToClosed(project, actor, request, now)
            ProjectStatus.COMPLETED -> throw ConflictException(
                code = ProjectErrorCodes.INVALID_STATUS_TRANSITION,
                message = "Cannot manually transition project from ${project.status} to ${request.status}"
            )
        }

        return projectDetailsAssembler.buildDetailsResponse(project)
    }

    private fun handleTransitionToDelayed(
        project: ProjectEntity,
        actor: AuthenticatedUser,
        request: ChangeProjectStatusRequest,
        now: Instant
    ) {
        if (project.status !in setOf(ProjectStatus.PLANNED, ProjectStatus.IN_PROGRESS)) {
            throw ConflictException(
                code = ProjectErrorCodes.INVALID_STATUS_TRANSITION,
                message = "Cannot transition project from ${project.status} to DELAYED"
            )
        }
        val cleanReason = validateOptionalReason(request.reason)
        transitionProjectStatus(project, ProjectStatus.DELAYED, actor.userId, cleanReason, now)
    }

    private fun handleTransitionToPlanned(
        project: ProjectEntity,
        actor: AuthenticatedUser,
        request: ChangeProjectStatusRequest,
        now: Instant
    ) {
        if (project.status != ProjectStatus.DELAYED ||
            stageRepository.existsByProjectIdAndStatusNot(project.id, StageStatus.PENDING)
        ) {
            throw ConflictException(
                code = ProjectErrorCodes.INVALID_STATUS_TRANSITION,
                message = "Cannot transition project from ${project.status} to PLANNED"
            )
        }
        val cleanReason = validateOptionalReason(request.reason)
        transitionProjectStatus(project, ProjectStatus.PLANNED, actor.userId, cleanReason, now)
    }

    private fun handleTransitionToInProgress(
        project: ProjectEntity,
        actor: AuthenticatedUser,
        request: ChangeProjectStatusRequest,
        now: Instant
    ) {
        when (project.status) {
            ProjectStatus.DELAYED -> {
                if (!stageRepository.existsByProjectIdAndStatusNot(project.id, StageStatus.PENDING)) {
                    throw ConflictException(
                        code = ProjectErrorCodes.INVALID_STATUS_TRANSITION,
                        message = "Cannot resume DELAYED project to IN_PROGRESS before any stage has started"
                    )
                }
                val cleanReason = validateOptionalReason(request.reason)
                transitionProjectStatus(project, ProjectStatus.IN_PROGRESS, actor.userId, cleanReason, now)
            }
            ProjectStatus.COMPLETED -> {
                val cleanReason = validateOptionalReason(request.reason)
                val stageToReopen = resolveStageToReopen(project.id, request.stageId)
                stageToReopen.status = StageStatus.IN_PROGRESS
                stageToReopen.completedAt = null
                stageRepository.save(stageToReopen)
                transitionProjectStatus(project, ProjectStatus.IN_PROGRESS, actor.userId, cleanReason, now)
            }
            else -> throw ConflictException(
                code = ProjectErrorCodes.INVALID_STATUS_TRANSITION,
                message = "Cannot transition project from ${project.status} to IN_PROGRESS"
            )
        }
    }

    private fun handleTransitionToClosed(
        project: ProjectEntity,
        actor: AuthenticatedUser,
        request: ChangeProjectStatusRequest,
        now: Instant
    ) {
        val rawClosureReason = request.closureReason
        if (rawClosureReason == null || rawClosureReason.isBlank()) {
            throw BadRequestException(
                code = ProjectErrorCodes.CLOSURE_REASON_REQUIRED,
                message = "Closure reason is required when closing a project",
                fieldErrors = mapOf("closureReason" to "Closure reason is required")
            )
        }
        if (rawClosureReason.contains('\u0000')) {
            throw ValidationException(mapOf("closureReason" to "Closure reason contains invalid characters"))
        }
        val cleanClosureReason = rawClosureReason.trim()
        project.closureReason = cleanClosureReason
        project.closedAt = now
        project.closedById = actor.userId
        transitionProjectStatus(project, ProjectStatus.CLOSED, actor.userId, cleanClosureReason, now)

        val stageIds = stageRepository.findAllByProjectIdOrderBySortOrderAsc(project.id).map { it.id }
        val activeWorkerIds = if (stageIds.isEmpty()) {
            emptyList()
        } else {
            stageAssignmentRepository.findAllByStageIdInAndFinishedAtIsNullOrderByIdAsc(stageIds).map { it.userId }
        }
        (activeWorkerIds + project.supervisorId)
            .distinct()
            .filter { it != actor.userId }
            .forEach { recipientId ->
                notificationPublisher.publish(
                    companyId = project.companyId,
                    recipientUserId = recipientId,
                    type = NotificationType.PROJECT_CLOSED,
                    title = "Project closed: ${project.title}",
                    body = "Project '${project.title}' has been closed: $cleanClosureReason",
                    projectId = project.id,
                    createdAt = now
                )
            }
    }

    private fun resolveStageToReopen(projectId: UUID, requestedStageId: UUID?): StageEntity {
        if (requestedStageId != null) {
            val stage = stageRepository.findByIdAndProjectIdForUpdate(requestedStageId, projectId)
                ?: throw ResourceNotFoundException("Stage not found", ProjectErrorCodes.STAGE_NOT_FOUND)
            if (stage.status != StageStatus.COMPLETED) {
                throw ConflictException(
                    code = ProjectErrorCodes.INVALID_STAGE_TRANSITION,
                    message = "Only a completed stage can be reopened"
                )
            }
            return stage
        }

        val stages = stageRepository.findAllByProjectIdOrderBySortOrderAsc(projectId)
        if (stages.size != 1) {
            throw ValidationException(mapOf("stageId" to "stageId is required when reopening a multi-stage project"))
        }
        val mainStage = stageRepository.findByIdAndProjectIdForUpdate(stages[0].id, projectId)
            ?: throw ResourceNotFoundException("Stage not found", ProjectErrorCodes.STAGE_NOT_FOUND)
        if (mainStage.status != StageStatus.COMPLETED) {
            throw ConflictException(
                code = ProjectErrorCodes.INVALID_STAGE_TRANSITION,
                message = "Only a completed stage can be reopened"
            )
        }
        return mainStage
    }

    private fun requireStageExecutorOrManager(
        actor: AuthenticatedUser,
        project: ProjectEntity,
        stage: StageEntity
    ): StageAssignmentEntity? {
        val activeAssignment = stageAssignmentRepository.findByStageIdAndUserIdAndFinishedAtIsNull(stage.id, actor.userId)
        if (!projectAccessGuard.isManager(actor, project) && activeAssignment == null) {
            throw ForbiddenException("Only ADMIN, project SUPERVISOR, or assigned worker can perform this stage action")
        }
        return activeAssignment
    }

    private fun transitionProjectStatus(
        project: ProjectEntity,
        targetStatus: ProjectStatus,
        changedById: UUID,
        reason: String?,
        now: Instant
    ) {
        val previousStatus = project.status
        project.status = targetStatus
        project.updatedAt = now
        projectRepository.save(project)

        projectStatusHistoryRepository.save(
            ProjectStatusHistoryEntity(
                projectId = project.id,
                fromStatus = previousStatus,
                toStatus = targetStatus,
                changedById = changedById,
                reason = reason,
                createdAt = now
            )
        )
    }

    private fun validateOptionalReason(rawReason: String?): String? {
        if (rawReason == null) return null
        val errors = mutableMapOf<String, String>()
        val clean = InputValidation.validateOptionalText("reason", rawReason, "Reason", errors)
        if (errors.isNotEmpty()) {
            throw ValidationException(errors)
        }
        return clean
    }
}

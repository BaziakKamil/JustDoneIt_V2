package pl.justdoneit.project

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import pl.justdoneit.notification.NotificationPublisher
import pl.justdoneit.notification.NotificationType
import pl.justdoneit.project.stage.AssignmentSource
import pl.justdoneit.project.stage.StageAssignmentEntity
import pl.justdoneit.project.stage.StageAssignmentRepository
import pl.justdoneit.project.stage.StageEntity
import pl.justdoneit.project.stage.StageRepository
import pl.justdoneit.project.stage.StageStatus
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.ConflictException
import pl.justdoneit.shared.ResourceNotFoundException
import pl.justdoneit.shared.UserDisplayLookup
import pl.justdoneit.shared.ValidationException
import pl.justdoneit.user.UserRepository
import java.time.Clock
import java.util.UUID

@Service
class StageAssignmentService(
    private val projectRepository: ProjectRepository,
    private val stageRepository: StageRepository,
    private val stageAssignmentRepository: StageAssignmentRepository,
    private val userRepository: UserRepository,
    private val projectAccessGuard: ProjectAccessGuard,
    private val userDisplayLookup: UserDisplayLookup,
    private val notificationPublisher: NotificationPublisher,
    private val clock: Clock
) {
    @Transactional
    fun claimStage(actor: AuthenticatedUser, projectId: UUID, stageId: UUID): StageAssignmentResponse {
        val project = projectAccessGuard.requireVisibleProjectForUpdate(actor, projectId)
        projectAccessGuard.assertNotClosed(project)

        val stage = requireMutableStageForUpdate(projectId, stageId, "Completed stage cannot be claimed")

        if (project.status !in ProjectAccessGuard.POOL_ELIGIBLE_STATUSES) {
            throw ConflictException(
                code = ProjectErrorCodes.PROJECT_NOT_IN_POOL,
                message = "Project is not eligible for pool claim"
            )
        }
        if (stageAssignmentRepository.existsAnyActiveAssignmentInOtherStages(project.id, stage.id)) {
            throw ConflictException(
                code = ProjectErrorCodes.PROJECT_NOT_IN_POOL,
                message = "Project is not in the free pool"
            )
        }

        val activeAssignments = stageAssignmentRepository.findAllByStageIdAndFinishedAtIsNullOrderByIdAsc(stage.id)
        if (activeAssignments.size == 1 && activeAssignments[0].userId == actor.userId) {
            val usersById = userDisplayLookup.findByIds(
                listOfNotNull(activeAssignments[0].userId, activeAssignments[0].assignedById)
            )
            return activeAssignments[0].toResponse(usersById)
        }
        if (activeAssignments.isNotEmpty()) {
            throw ConflictException(
                code = ProjectErrorCodes.STAGE_ALREADY_CLAIMED,
                message = "Stage is already claimed or assigned"
            )
        }

        val existingHistorical = stageAssignmentRepository.findByStageIdAndUserId(stage.id, actor.userId)
        val assignment = if (existingHistorical != null) {
            existingHistorical.reactivate(assignedById = null, assignmentSource = AssignmentSource.SELF_CLAIMED)
            stageAssignmentRepository.save(existingHistorical)
        } else {
            stageAssignmentRepository.save(
                StageAssignmentEntity(
                    stageId = stage.id,
                    userId = actor.userId,
                    assignedById = null,
                    assignmentSource = AssignmentSource.SELF_CLAIMED
                )
            )
        }

        project.updatedAt = clock.instant()
        projectRepository.saveAndFlush(project)

        val usersById = userDisplayLookup.findByIds(listOfNotNull(assignment.userId, assignment.assignedById))
        return assignment.toResponse(usersById)
    }

    @Transactional
    fun assignUsers(
        actor: AuthenticatedUser,
        projectId: UUID,
        stageId: UUID,
        request: AssignUsersRequest
    ): List<StageAssignmentResponse> {
        val project = projectAccessGuard.requireEditableProjectForUpdate(actor, projectId)
        val stage = requireMutableStageForUpdate(projectId, stageId, "Cannot assign users to a completed stage")

        val uniqueUserIds = request.userIds.distinct()
        val foundUsers = userRepository.findAllByIdInAndCompanyId(uniqueUserIds, project.companyId).associateBy { it.id }
        val invalidUserIds = uniqueUserIds.filter { id ->
            val user = foundUsers[id]
            user == null || !user.isActive
        }
        if (invalidUserIds.isNotEmpty()) {
            throw ValidationException(
                mapOf("userIds" to "All assigned users must exist and be active")
            )
        }

        val existingByUserId = stageAssignmentRepository
            .findAllByStageIdAndUserIdIn(stage.id, uniqueUserIds)
            .associateBy { it.userId }

        val newlyAssignedUserIds = mutableListOf<UUID>()
        uniqueUserIds.forEach { userId ->
            val existing = existingByUserId[userId]
            when {
                existing == null -> {
                    stageAssignmentRepository.save(
                        StageAssignmentEntity(
                            stageId = stage.id,
                            userId = userId,
                            assignedById = actor.userId,
                            assignmentSource = AssignmentSource.ASSIGNED
                        )
                    )
                    newlyAssignedUserIds.add(userId)
                }
                existing.finishedAt != null -> {
                    existing.reactivate(assignedById = actor.userId, assignmentSource = AssignmentSource.ASSIGNED)
                    stageAssignmentRepository.save(existing)
                    newlyAssignedUserIds.add(userId)
                }
            }
        }

        if (newlyAssignedUserIds.isNotEmpty()) {
            val now = clock.instant()
            project.updatedAt = now
            projectRepository.saveAndFlush(project)

            newlyAssignedUserIds
                .filter { it != actor.userId }
                .forEach { recipientId ->
                    notificationPublisher.publish(
                        companyId = project.companyId,
                        recipientUserId = recipientId,
                        type = NotificationType.STAGE_ASSIGNED,
                        title = "Assigned to project: ${project.title}",
                        body = "You were assigned to stage '${stage.title}' in project '${project.title}'",
                        projectId = project.id,
                        createdAt = now
                    )
                }
        }

        val currentAssignments =
            stageAssignmentRepository.findAllByStageIdAndFinishedAtIsNullOrderByIdAsc(stage.id)
        val usersById = userDisplayLookup.findByIds(
            currentAssignments.flatMap { listOfNotNull(it.userId, it.assignedById) }
        )
        return currentAssignments.map { it.toResponse(usersById) }
    }

    @Transactional
    fun unassignUser(actor: AuthenticatedUser, projectId: UUID, stageId: UUID, userId: UUID) {
        val project = projectAccessGuard.requireEditableProjectForUpdate(actor, projectId)
        val stage = requireMutableStageForUpdate(projectId, stageId, "Cannot unassign users from a completed stage")

        val activeAssignment = stageAssignmentRepository.findByStageIdAndUserIdAndFinishedAtIsNull(stage.id, userId)
            ?: throw ResourceNotFoundException(
                message = "Active stage assignment not found",
                code = ProjectErrorCodes.ASSIGNMENT_NOT_FOUND
            )

        val now = clock.instant()
        activeAssignment.finishedAt = now
        stageAssignmentRepository.save(activeAssignment)

        project.updatedAt = now
        projectRepository.saveAndFlush(project)
    }

    private fun requireMutableStageForUpdate(projectId: UUID, stageId: UUID, completedMessage: String): StageEntity {
        val stage = stageRepository.findByIdAndProjectIdForUpdate(stageId, projectId)
            ?: throw ResourceNotFoundException("Stage not found", ProjectErrorCodes.STAGE_NOT_FOUND)
        if (stage.status == StageStatus.COMPLETED) {
            throw ConflictException(
                code = ProjectErrorCodes.STAGE_ALREADY_COMPLETED,
                message = completedMessage
            )
        }
        return stage
    }
}

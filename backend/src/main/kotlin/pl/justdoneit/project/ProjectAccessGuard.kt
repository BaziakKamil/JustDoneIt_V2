package pl.justdoneit.project

import org.springframework.stereotype.Component
import pl.justdoneit.project.stage.StageAssignmentRepository
import pl.justdoneit.project.stage.StageRepository
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.ConflictException
import pl.justdoneit.shared.ForbiddenException
import pl.justdoneit.shared.ResourceNotFoundException
import pl.justdoneit.shared.UserRole
import java.time.Instant
import java.util.UUID

@Component
class ProjectAccessGuard(
    private val projectRepository: ProjectRepository,
    private val stageRepository: StageRepository,
    private val stageAssignmentRepository: StageAssignmentRepository
) {
    fun requireVisibleProject(actor: AuthenticatedUser, projectId: UUID): ProjectEntity {
        val companyId = actor.requireCompanyId()
        val project = projectRepository.findByIdAndCompanyId(projectId, companyId)
            ?: throw ResourceNotFoundException("Project not found")
        return ensureVisible(actor, project)
    }

    fun requireVisibleProjectForUpdate(actor: AuthenticatedUser, projectId: UUID): ProjectEntity {
        val companyId = actor.requireCompanyId()
        val project = projectRepository.findByIdAndCompanyIdForUpdate(projectId, companyId)
            ?: throw ResourceNotFoundException("Project not found")
        return ensureVisible(actor, project)
    }

    fun requireEditableProjectForUpdate(actor: AuthenticatedUser, projectId: UUID): ProjectEntity =
        ensureEditable(actor, requireVisibleProjectForUpdate(actor, projectId))

    fun isManager(actor: AuthenticatedUser, project: ProjectEntity): Boolean =
        actor.companyId == project.companyId &&
            (actor.role == UserRole.ADMIN ||
                (actor.role == UserRole.SUPERVISOR && project.supervisorId == actor.userId))

    fun requireParticipantOrManager(actor: AuthenticatedUser, project: ProjectEntity) {
        if (isManager(actor, project)) return
        if (stageAssignmentRepository.existsActiveAssignmentForUserInProject(project.id, actor.userId)) return
        throw ForbiddenException("Only ADMIN, project SUPERVISOR, or assigned workers can access this project resource")
    }

    fun requireStageInProject(projectId: UUID, stageId: UUID) {
        if (!stageRepository.existsByIdAndProjectId(stageId, projectId)) {
            throw ResourceNotFoundException("Stage not found", ProjectErrorCodes.STAGE_NOT_FOUND)
        }
    }

    fun assertNotClosed(project: ProjectEntity) {
        if (project.status == ProjectStatus.CLOSED) {
            throw ConflictException(
                code = ProjectErrorCodes.PROJECT_CLOSED,
                message = "Closed project cannot be modified"
            )
        }
    }

    fun touchProject(project: ProjectEntity, now: Instant) {
        // Advance monotonically past PostgreSQL microsecond truncation so Hibernate bumps @Version/ETag.
        project.updatedAt = if (!now.isAfter(project.updatedAt)) {
            project.updatedAt.plusNanos(1_000L)
        } else {
            now
        }
        projectRepository.save(project)
    }

    fun isInPool(project: ProjectEntity): Boolean =
        project.status in POOL_ELIGIBLE_STATUSES &&
            !stageAssignmentRepository.existsAnyActiveAssignmentInProject(project.id)

    private fun ensureVisible(actor: AuthenticatedUser, project: ProjectEntity): ProjectEntity {
        if (!isVisibleTo(actor, project)) {
            throw ResourceNotFoundException("Project not found")
        }
        return project
    }

    private fun ensureEditable(actor: AuthenticatedUser, project: ProjectEntity): ProjectEntity {
        if (!isManager(actor, project)) {
            throw ForbiddenException("Only ADMIN or the assigned SUPERVISOR can modify this project")
        }
        assertNotClosed(project)
        return project
    }

    private fun isVisibleTo(actor: AuthenticatedUser, project: ProjectEntity): Boolean {
        if (actor.companyId != project.companyId) return false
        if (actor.role == UserRole.ADMIN) return true
        if (actor.role == UserRole.SUPERVISOR && project.supervisorId == actor.userId) return true
        if (stageAssignmentRepository.existsActiveAssignmentForUserInProject(project.id, actor.userId)) return true
        return isInPool(project)
    }

    companion object {
        val POOL_ELIGIBLE_STATUSES: Set<ProjectStatus> = setOf(ProjectStatus.PLANNED, ProjectStatus.IN_PROGRESS)
    }
}

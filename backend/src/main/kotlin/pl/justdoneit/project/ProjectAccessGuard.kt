package pl.justdoneit.project

import org.springframework.stereotype.Component
import pl.justdoneit.project.stage.StageAssignmentRepository
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.ConflictException
import pl.justdoneit.shared.ForbiddenException
import pl.justdoneit.shared.ResourceNotFoundException
import pl.justdoneit.shared.UserRole
import java.util.UUID

@Component
class ProjectAccessGuard(
    private val projectRepository: ProjectRepository,
    private val stageAssignmentRepository: StageAssignmentRepository
) {
    fun requireVisibleProject(actor: AuthenticatedUser, projectId: UUID): ProjectEntity {
        val project = projectRepository.findById(projectId)
            .orElseThrow { ResourceNotFoundException("Project not found") }

        if (!isVisibleTo(actor, project)) {
            throw ResourceNotFoundException("Project not found")
        }
        return project
    }

    fun requireEditableProject(actor: AuthenticatedUser, projectId: UUID): ProjectEntity {
        val project = requireVisibleProject(actor, projectId)
        val canManage = actor.role == UserRole.ADMIN ||
            (actor.role == UserRole.SUPERVISOR && project.supervisorId == actor.userId)
        if (!canManage) {
            throw ForbiddenException("Only ADMIN or the assigned SUPERVISOR can modify this project")
        }
        assertNotClosed(project)
        return project
    }

    fun assertNotClosed(project: ProjectEntity) {
        if (project.status == ProjectStatus.CLOSED) {
            throw ConflictException(
                code = ProjectErrorCodes.PROJECT_CLOSED,
                message = "Closed project cannot be modified"
            )
        }
    }

    fun isInPool(project: ProjectEntity): Boolean =
        project.status in POOL_ELIGIBLE_STATUSES &&
            !stageAssignmentRepository.existsAnyActiveAssignmentInProject(project.id)

    private fun isVisibleTo(actor: AuthenticatedUser, project: ProjectEntity): Boolean {
        if (actor.role == UserRole.ADMIN) return true
        if (project.supervisorId == actor.userId) return true
        if (stageAssignmentRepository.existsActiveAssignmentForUserInProject(project.id, actor.userId)) return true
        return isInPool(project)
    }

    companion object {
        val POOL_ELIGIBLE_STATUSES: Set<ProjectStatus> = setOf(ProjectStatus.PLANNED, ProjectStatus.IN_PROGRESS)
    }
}

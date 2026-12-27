package pl.justdoneit.project

import org.springframework.stereotype.Component
import pl.justdoneit.project.stage.StageAssignmentRepository
import pl.justdoneit.project.stage.StageRepository
import pl.justdoneit.project.stage.StageStatus
import pl.justdoneit.shared.UserDisplayLookup

@Component
class ProjectDetailsAssembler(
    private val stageRepository: StageRepository,
    private val stageAssignmentRepository: StageAssignmentRepository,
    private val userDisplayLookup: UserDisplayLookup
) {
    fun buildDetailsResponse(project: ProjectEntity): ProjectDetailsResponse {
        val stages = stageRepository.findAllByProjectIdOrderBySortOrderAsc(project.id)
        val stageIds = stages.map { it.id }
        val activeAssignments = if (stageIds.isEmpty()) {
            emptyList()
        } else {
            stageAssignmentRepository.findAllByStageIdInAndFinishedAtIsNullOrderByIdAsc(stageIds)
        }
        val activeAssignmentsByStage = activeAssignments.groupBy { it.stageId }

        val userIds = buildList {
            add(project.supervisorId)
            add(project.createdById)
            project.closedById?.let { add(it) }
            activeAssignments.forEach { assignment ->
                add(assignment.userId)
                assignment.assignedById?.let { add(it) }
            }
        }
        val usersById = userDisplayLookup.findByIds(userIds)

        val stageResponses = stages.map { stage ->
            stage.toResponse(activeAssignmentsByStage[stage.id].orEmpty(), usersById)
        }
        return project.toDetailsResponse(
            stages = stageResponses,
            counters = ProjectCountersResponse(
                totalStages = stages.size,
                completedStages = stages.count { it.status == StageStatus.COMPLETED },
                activeAssignmentsCount = activeAssignments.size
            ),
            usersById = usersById
        )
    }
}

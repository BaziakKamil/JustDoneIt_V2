package pl.justdoneit.project

import org.springframework.stereotype.Component
import pl.justdoneit.project.stage.StageAssignmentRepository
import pl.justdoneit.project.stage.StageRepository
import pl.justdoneit.project.stage.StageStatus

@Component
class ProjectDetailsAssembler(
    private val stageRepository: StageRepository,
    private val stageAssignmentRepository: StageAssignmentRepository
) {
    fun buildDetailsResponse(project: ProjectEntity): ProjectDetailsResponse {
        val stages = stageRepository.findAllByProjectIdOrderBySortOrderAsc(project.id)
        val stageIds = stages.map { it.id }
        val activeAssignmentsByStage = if (stageIds.isEmpty()) {
            emptyMap()
        } else {
            stageAssignmentRepository
                .findAllByStageIdInAndFinishedAtIsNullOrderByIdAsc(stageIds)
                .groupBy { it.stageId }
        }
        val stageResponses = stages.map { stage ->
            stage.toResponse(activeAssignmentsByStage[stage.id].orEmpty())
        }
        return project.toDetailsResponse(
            stages = stageResponses,
            counters = ProjectCountersResponse(
                totalStages = stages.size,
                completedStages = stages.count { it.status == StageStatus.COMPLETED },
                activeAssignmentsCount = activeAssignmentsByStage.values.sumOf { it.size }
            )
        )
    }
}

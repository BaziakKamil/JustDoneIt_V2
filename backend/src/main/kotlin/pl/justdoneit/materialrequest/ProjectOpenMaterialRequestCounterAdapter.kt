package pl.justdoneit.materialrequest

import org.springframework.stereotype.Component
import pl.justdoneit.shared.ProjectOpenMaterialRequestCounter
import java.util.UUID

@Component
class ProjectOpenMaterialRequestCounterAdapter(
    private val materialRequestRepository: MaterialRequestRepository
) : ProjectOpenMaterialRequestCounter {
    override fun countOpenByProjectIds(projectIds: Collection<UUID>): Map<UUID, Int> {
        val uniqueIds = projectIds.distinct()
        if (uniqueIds.isEmpty()) return emptyMap()
        return materialRequestRepository
            .countByProjectIdInAndStatusNot(uniqueIds, MaterialRequestStatus.RESOLVED)
            .associate { row ->
                (row[0] as UUID) to (row[1] as Number).toInt()
            }
    }
}

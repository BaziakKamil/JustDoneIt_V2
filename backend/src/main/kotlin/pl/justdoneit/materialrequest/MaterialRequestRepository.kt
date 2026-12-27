package pl.justdoneit.materialrequest

import jakarta.persistence.LockModeType
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface MaterialRequestRepository : JpaRepository<MaterialRequestEntity, UUID> {
    fun findAllByProjectId(projectId: UUID, pageable: Pageable): Page<MaterialRequestEntity>

    fun findAllByProjectIdAndStatus(
        projectId: UUID,
        status: MaterialRequestStatus,
        pageable: Pageable
    ): Page<MaterialRequestEntity>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT mr FROM MaterialRequestEntity mr WHERE mr.id = :id AND mr.projectId = :projectId")
    fun findByIdAndProjectIdForUpdate(id: UUID, projectId: UUID): MaterialRequestEntity?

    @Query(
        """
        SELECT mr.projectId, COUNT(mr)
        FROM MaterialRequestEntity mr
        WHERE mr.projectId IN :projectIds
          AND mr.status <> :resolvedStatus
        GROUP BY mr.projectId
        """
    )
    fun countByProjectIdInAndStatusNot(
        projectIds: Collection<UUID>,
        resolvedStatus: MaterialRequestStatus
    ): List<Array<Any>>
}

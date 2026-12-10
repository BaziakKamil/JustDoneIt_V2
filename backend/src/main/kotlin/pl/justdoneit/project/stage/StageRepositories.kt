package pl.justdoneit.project.stage

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface StageRepository : JpaRepository<StageEntity, UUID> {
    @EntityGraph(attributePaths = ["toolsToBring"])
    fun findAllByProjectIdOrderBySortOrderAsc(projectId: UUID): List<StageEntity>

    @EntityGraph(attributePaths = ["toolsToBring"])
    fun findByIdAndProjectId(id: UUID, projectId: UUID): StageEntity?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM StageEntity s WHERE s.id = :id AND s.projectId = :projectId")
    fun findByIdAndProjectIdForUpdate(id: UUID, projectId: UUID): StageEntity?
}

interface StageAssignmentRepository : JpaRepository<StageAssignmentEntity, UUID> {
    fun findAllByStageIdInAndFinishedAtIsNull(stageIds: Collection<UUID>): List<StageAssignmentEntity>
    fun findAllByStageIdAndFinishedAtIsNullOrderByIdAsc(stageId: UUID): List<StageAssignmentEntity>
    fun findByStageIdAndUserId(stageId: UUID, userId: UUID): StageAssignmentEntity?
    fun findByStageIdAndUserIdAndFinishedAtIsNull(stageId: UUID, userId: UUID): StageAssignmentEntity?
    fun findAllByStageIdAndUserIdIn(stageId: UUID, userIds: Collection<UUID>): List<StageAssignmentEntity>

    @Query(
        """
        SELECT COUNT(a) > 0 FROM StageAssignmentEntity a
        JOIN StageEntity s ON a.stageId = s.id
        WHERE s.projectId = :projectId
          AND a.userId = :userId
          AND a.finishedAt IS NULL
        """
    )
    fun existsActiveAssignmentForUserInProject(projectId: UUID, userId: UUID): Boolean

    @Query(
        """
        SELECT COUNT(a) > 0 FROM StageAssignmentEntity a
        JOIN StageEntity s ON a.stageId = s.id
        WHERE s.projectId = :projectId
          AND a.finishedAt IS NULL
        """
    )
    fun existsAnyActiveAssignmentInProject(projectId: UUID): Boolean

    @Query(
        """
        SELECT COUNT(a) > 0 FROM StageAssignmentEntity a
        JOIN StageEntity s ON a.stageId = s.id
        WHERE s.projectId = :projectId
          AND s.id <> :excludedStageId
          AND a.finishedAt IS NULL
        """
    )
    fun existsAnyActiveAssignmentInOtherStages(projectId: UUID, excludedStageId: UUID): Boolean
}

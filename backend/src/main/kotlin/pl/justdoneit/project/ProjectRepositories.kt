package pl.justdoneit.project

import jakarta.persistence.LockModeType
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface ProjectRepository : JpaRepository<ProjectEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM ProjectEntity p WHERE p.id = :id")
    fun findByIdForUpdate(id: UUID): ProjectEntity?

    @Query(
        """
        SELECT p FROM ProjectEntity p
        WHERE (
            :isAdmin = TRUE
            OR (:isSupervisor = TRUE AND p.supervisorId = :actorId)
            OR EXISTS (
                SELECT 1 FROM StageEntity s
                JOIN StageAssignmentEntity a ON a.stageId = s.id
                WHERE s.projectId = p.id
                  AND a.userId = :actorId
                  AND a.finishedAt IS NULL
            )
            OR (
                p.status IN (pl.justdoneit.project.ProjectStatus.PLANNED, pl.justdoneit.project.ProjectStatus.IN_PROGRESS)
                AND NOT EXISTS (
                    SELECT 1 FROM StageEntity s
                    JOIN StageAssignmentEntity a ON a.stageId = s.id
                    WHERE s.projectId = p.id
                      AND a.finishedAt IS NULL
                )
            )
        )
        AND (:poolOnly = FALSE OR (
            p.status IN (pl.justdoneit.project.ProjectStatus.PLANNED, pl.justdoneit.project.ProjectStatus.IN_PROGRESS)
            AND NOT EXISTS (
                SELECT 1 FROM StageEntity s
                JOIN StageAssignmentEntity a ON a.stageId = s.id
                WHERE s.projectId = p.id
                  AND a.finishedAt IS NULL
            )
        ))
        AND (:filterStatuses = FALSE OR p.status IN :statuses)
        AND (:assignedToMe = FALSE OR EXISTS (
            SELECT 1 FROM StageEntity s
            JOIN StageAssignmentEntity a ON a.stageId = s.id
            WHERE s.projectId = p.id
              AND a.userId = :actorId
              AND a.finishedAt IS NULL
        ))
        AND (:supervisorId IS NULL OR p.supervisorId = :supervisorId)
        AND (
            :hasSearch = FALSE
            OR LOWER(p.title) LIKE :searchPattern ESCAPE '\'
            OR LOWER(p.address) LIKE :searchPattern ESCAPE '\'
            OR LOWER(p.description) LIKE :searchPattern ESCAPE '\'
        )
        """
    )
    fun searchVisibleProjects(
        isAdmin: Boolean,
        isSupervisor: Boolean,
        actorId: UUID,
        poolOnly: Boolean,
        filterStatuses: Boolean,
        statuses: Collection<ProjectStatus>,
        assignedToMe: Boolean,
        supervisorId: UUID?,
        hasSearch: Boolean,
        searchPattern: String,
        pageable: Pageable
    ): Page<ProjectEntity>
}

interface ProjectStatusHistoryRepository : JpaRepository<ProjectStatusHistoryEntity, UUID> {
    fun findAllByProjectIdOrderByCreatedAtDesc(projectId: UUID): List<ProjectStatusHistoryEntity>
}

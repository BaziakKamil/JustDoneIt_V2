package pl.justdoneit.project

import jakarta.persistence.LockModeType
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import java.time.Instant
import java.util.UUID

interface ProjectRepository : JpaRepository<ProjectEntity, UUID> {

    fun findByIdAndCompanyId(id: UUID, companyId: UUID): ProjectEntity?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM ProjectEntity p WHERE p.id = :id AND p.companyId = :companyId")
    fun findByIdAndCompanyIdForUpdate(id: UUID, companyId: UUID): ProjectEntity?

    fun countByCompanyId(companyId: UUID): Long

    @Query(
        """
        SELECT p.companyId, COUNT(p)
        FROM ProjectEntity p
        WHERE p.companyId IN :companyIds
        GROUP BY p.companyId
        """
    )
    fun countProjectsByCompanyIds(companyIds: Collection<UUID>): List<Array<Any>>

    @Query(
        """
        SELECT p FROM ProjectEntity p
        WHERE p.companyId = :companyId
        AND (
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
        AND (:hasUpdatedSince = FALSE OR p.updatedAt >= :updatedSince)
        """
    )
    fun searchVisibleProjects(
        companyId: UUID,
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
        hasUpdatedSince: Boolean,
        updatedSince: Instant,
        pageable: Pageable
    ): Page<ProjectEntity>
}

interface ProjectStatusHistoryRepository : JpaRepository<ProjectStatusHistoryEntity, UUID> {
    fun findAllByProjectIdOrderByCreatedAtDesc(projectId: UUID): List<ProjectStatusHistoryEntity>
}

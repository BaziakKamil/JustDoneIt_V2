package pl.justdoneit.attachment

import jakarta.persistence.LockModeType
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface AttachmentRepository : JpaRepository<AttachmentEntity, UUID> {
    fun findAllByProjectId(projectId: UUID, pageable: Pageable): Page<AttachmentEntity>

    fun findAllByProjectIdAndType(
        projectId: UUID,
        type: AttachmentType,
        pageable: Pageable
    ): Page<AttachmentEntity>

    fun findByIdAndProjectId(id: UUID, projectId: UUID): AttachmentEntity?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM AttachmentEntity a WHERE a.id = :id AND a.projectId = :projectId")
    fun findByIdAndProjectIdForUpdate(id: UUID, projectId: UUID): AttachmentEntity?

    fun countByProjectId(projectId: UUID): Long

    @Query("SELECT COALESCE(SUM(a.fileSizeBytes), 0) FROM AttachmentEntity a WHERE a.projectId = :projectId")
    fun sumFileSizeBytesByProjectId(projectId: UUID): Long
}

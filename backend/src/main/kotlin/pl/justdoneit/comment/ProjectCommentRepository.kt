package pl.justdoneit.comment

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface ProjectCommentRepository : JpaRepository<ProjectCommentEntity, UUID> {
    fun findAllByProjectId(projectId: UUID, pageable: Pageable): Page<ProjectCommentEntity>
}

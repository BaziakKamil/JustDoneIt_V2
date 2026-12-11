package pl.justdoneit.comment

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Table
import pl.justdoneit.shared.BaseUuidEntity
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "project_comments")
class ProjectCommentEntity(
    id: UUID = UUID.randomUUID(),

    @Column(name = "project_id", nullable = false, updatable = false)
    val projectId: UUID,

    @Column(name = "author_id", nullable = false, updatable = false)
    val authorId: UUID,

    @Column(name = "content", nullable = false, updatable = false, columnDefinition = "TEXT")
    val content: String,

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now()
) : BaseUuidEntity(id)

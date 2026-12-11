package pl.justdoneit.comment

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.time.Instant
import java.util.UUID

data class CreateProjectCommentRequest(
    @field:NotBlank(message = "Comment content is required")
    @field:Size(max = 5000, message = "Comment content is too long")
    val content: String
)

data class ProjectCommentResponse(
    val id: UUID,
    val projectId: UUID,
    val authorId: UUID,
    val content: String,
    val createdAt: Instant
)

fun ProjectCommentEntity.toResponse(): ProjectCommentResponse = ProjectCommentResponse(
    id = id,
    projectId = projectId,
    authorId = authorId,
    content = content,
    createdAt = createdAt
)

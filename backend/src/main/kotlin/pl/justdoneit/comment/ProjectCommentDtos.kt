package pl.justdoneit.comment

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import pl.justdoneit.shared.UserDisplayInfo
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
    val authorFullName: String? = null,
    val content: String,
    val createdAt: Instant,
    val updatedAt: Instant = createdAt
)

fun ProjectCommentEntity.toResponse(
    usersById: Map<UUID, UserDisplayInfo> = emptyMap()
): ProjectCommentResponse = ProjectCommentResponse(
    id = id,
    projectId = projectId,
    authorId = authorId,
    authorFullName = usersById[authorId]?.fullName,
    content = content,
    createdAt = createdAt,
    updatedAt = createdAt
)

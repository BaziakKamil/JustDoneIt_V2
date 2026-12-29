package pl.justdoneit.attachment

import org.springframework.core.io.Resource
import pl.justdoneit.shared.UserDisplayInfo
import java.time.Instant
import java.util.UUID

data class AttachmentResponse(
    val id: UUID,
    val projectId: UUID,
    val stageId: UUID?,
    val type: AttachmentType,
    val fileName: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val contentSha256: String? = null,
    val uploadedById: UUID,
    val uploadedByFullName: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant = createdAt
)

data class AttachmentContent(
    val fileName: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val resource: Resource
)

data class AttachmentDownloadResult(
    val etag: String,
    val content: AttachmentContent?
)

fun AttachmentEntity.toResponse(
    usersById: Map<UUID, UserDisplayInfo> = emptyMap()
): AttachmentResponse = AttachmentResponse(
    id = id,
    projectId = projectId,
    stageId = stageId,
    type = type,
    fileName = fileName,
    mimeType = mimeType,
    fileSizeBytes = fileSizeBytes,
    contentSha256 = contentSha256,
    uploadedById = uploadedById,
    uploadedByFullName = usersById[uploadedById]?.fullName,
    createdAt = createdAt,
    updatedAt = createdAt
)

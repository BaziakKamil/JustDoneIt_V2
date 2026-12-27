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
    val uploadedById: UUID,
    val uploadedByFullName: String? = null,
    val createdAt: Instant
)

data class AttachmentContent(
    val fileName: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val resource: Resource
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
    uploadedById = uploadedById,
    uploadedByFullName = usersById[uploadedById]?.fullName,
    createdAt = createdAt
)

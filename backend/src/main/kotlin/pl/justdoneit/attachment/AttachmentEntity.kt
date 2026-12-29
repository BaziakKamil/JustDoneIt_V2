package pl.justdoneit.attachment

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table
import pl.justdoneit.shared.BaseUuidEntity
import java.time.Instant
import java.util.UUID

enum class AttachmentType {
    PLAN_PDF,
    SITE_PHOTO,
    STAGE_PHOTO,
    OTHER
}

object AttachmentErrorCodes {
    const val ATTACHMENT_NOT_FOUND = "ATTACHMENT_NOT_FOUND"
    const val UNSUPPORTED_FILE_TYPE = "UNSUPPORTED_FILE_TYPE"
    const val ATTACHMENT_QUOTA_EXCEEDED = "ATTACHMENT_QUOTA_EXCEEDED"
}

@Entity
@Table(name = "attachments")
class AttachmentEntity(
    id: UUID = UUID.randomUUID(),

    @Column(name = "project_id", nullable = false, updatable = false)
    val projectId: UUID,

    @Column(name = "stage_id", updatable = false)
    val stageId: UUID? = null,

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, updatable = false, length = 32)
    val type: AttachmentType,

    @Column(name = "file_name", nullable = false, updatable = false, length = 255)
    val fileName: String,

    @Column(name = "mime_type", nullable = false, updatable = false, length = 128)
    val mimeType: String,

    @Column(name = "file_size_bytes", nullable = false, updatable = false)
    val fileSizeBytes: Long,

    @Column(name = "storage_key", nullable = false, unique = true, updatable = false, length = 512)
    val storageKey: String,

    @Column(name = "content_sha256", updatable = false, length = 64)
    val contentSha256: String? = null,

    @Column(name = "uploaded_by_id", nullable = false, updatable = false)
    val uploadedById: UUID,

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now()
) : BaseUuidEntity(id)

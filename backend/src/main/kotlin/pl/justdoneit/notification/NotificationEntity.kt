package pl.justdoneit.notification

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table
import pl.justdoneit.shared.BaseUuidEntity
import java.time.Instant
import java.util.UUID

enum class NotificationType {
    MATERIAL_REQUEST_CREATED,
    MATERIAL_REQUEST_STATUS_CHANGED,
    STAGE_ASSIGNED,
    PROJECT_CLOSED,
    SUPERVISOR_CHANGED
}

@Entity
@Table(name = "notifications")
class NotificationEntity(
    id: UUID = UUID.randomUUID(),

    @Column(name = "company_id", nullable = false, updatable = false)
    val companyId: UUID,

    @Column(name = "recipient_user_id", nullable = false, updatable = false)
    val recipientUserId: UUID,

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, updatable = false, length = 64)
    val type: NotificationType,

    @Column(name = "title", nullable = false, updatable = false, length = 255)
    val title: String,

    @Column(name = "body", nullable = false, updatable = false, columnDefinition = "TEXT")
    val body: String,

    @Column(name = "project_id", updatable = false)
    val projectId: UUID? = null,

    @Column(name = "is_read", nullable = false)
    var isRead: Boolean = false,

    @Column(name = "read_at")
    var readAt: Instant? = null,

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now(),

    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = readAt ?: createdAt
) : BaseUuidEntity(id)

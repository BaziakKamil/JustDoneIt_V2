package pl.justdoneit.notification

import java.time.Instant
import java.util.UUID

object NotificationErrorCodes {
    const val NOTIFICATION_NOT_FOUND = "NOTIFICATION_NOT_FOUND"
}

data class NotificationResponse(
    val id: UUID,
    val type: NotificationType,
    val title: String,
    val body: String,
    val projectId: UUID?,
    val isRead: Boolean,
    val readAt: Instant?,
    val createdAt: Instant,
    val updatedAt: Instant = createdAt
)

data class NotificationListResponse(
    val items: List<NotificationResponse>,
    val unreadCount: Long,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int,
    val serverTime: Instant? = null
)

fun NotificationEntity.toResponse(): NotificationResponse = NotificationResponse(
    id = id,
    type = type,
    title = title,
    body = body,
    projectId = projectId,
    isRead = isRead,
    readAt = readAt,
    createdAt = createdAt,
    updatedAt = updatedAt
)

package pl.justdoneit.notification

import org.springframework.stereotype.Service
import java.time.Clock
import java.time.Instant
import java.util.UUID

@Service
class NotificationPublisher(
    private val notificationRepository: NotificationRepository,
    private val clock: Clock
) {
    fun publish(
        companyId: UUID,
        recipientUserId: UUID,
        type: NotificationType,
        title: String,
        body: String,
        projectId: UUID? = null,
        createdAt: Instant? = null
    ): NotificationEntity = notificationRepository.save(
        NotificationEntity(
            companyId = companyId,
            recipientUserId = recipientUserId,
            type = type,
            title = truncateSafe(title, MAX_TITLE_LENGTH),
            body = body,
            projectId = projectId,
            createdAt = createdAt ?: clock.instant()
        )
    )

    private fun truncateSafe(value: String, maxLength: Int): String {
        if (value.length <= maxLength) return value
        val end = if (Character.isHighSurrogate(value[maxLength - 1])) maxLength - 1 else maxLength
        return value.substring(0, end)
    }

    companion object {
        private const val MAX_TITLE_LENGTH = 255
    }
}

package pl.justdoneit.notification

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.time.Instant
import java.util.UUID

interface NotificationRepository : JpaRepository<NotificationEntity, UUID> {
    fun findAllByRecipientUserIdOrderByCreatedAtDesc(recipientUserId: UUID): List<NotificationEntity>

    fun findAllByRecipientUserId(recipientUserId: UUID, pageable: Pageable): Page<NotificationEntity>

    fun findAllByRecipientUserIdAndIsReadFalse(recipientUserId: UUID, pageable: Pageable): Page<NotificationEntity>

    fun countByRecipientUserIdAndIsReadFalse(recipientUserId: UUID): Long

    fun findByIdAndRecipientUserId(id: UUID, recipientUserId: UUID): NotificationEntity?

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
        """
        UPDATE NotificationEntity n
        SET n.isRead = TRUE, n.readAt = :readAt
        WHERE n.recipientUserId = :recipientUserId AND n.isRead = FALSE
        """
    )
    fun markAllAsReadByRecipientUserId(recipientUserId: UUID, readAt: Instant): Int
}

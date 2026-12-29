package pl.justdoneit.notification

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.time.Instant
import java.util.UUID

interface NotificationRepository : JpaRepository<NotificationEntity, UUID> {
    fun findAllByCompanyIdAndRecipientUserIdOrderByCreatedAtDesc(
        companyId: UUID,
        recipientUserId: UUID
    ): List<NotificationEntity>

    @Query(
        """
        SELECT n FROM NotificationEntity n
        WHERE n.companyId = :companyId
          AND n.recipientUserId = :recipientUserId
          AND (:unreadOnly = FALSE OR n.isRead = FALSE)
          AND (:hasUpdatedSince = FALSE OR n.updatedAt >= :updatedSince)
        """
    )
    fun findVisibleNotifications(
        companyId: UUID,
        recipientUserId: UUID,
        unreadOnly: Boolean,
        hasUpdatedSince: Boolean,
        updatedSince: Instant,
        pageable: Pageable
    ): Page<NotificationEntity>

    fun countByCompanyIdAndRecipientUserIdAndIsReadFalse(
        companyId: UUID,
        recipientUserId: UUID
    ): Long

    fun findByIdAndCompanyIdAndRecipientUserId(
        id: UUID,
        companyId: UUID,
        recipientUserId: UUID
    ): NotificationEntity?

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
        """
        UPDATE NotificationEntity n
        SET n.isRead = TRUE, n.readAt = :readAt, n.updatedAt = :readAt
        WHERE n.companyId = :companyId AND n.recipientUserId = :recipientUserId AND n.isRead = FALSE
        """
    )
    fun markAllAsReadByCompanyIdAndRecipientUserId(
        companyId: UUID,
        recipientUserId: UUID,
        readAt: Instant
    ): Int
}

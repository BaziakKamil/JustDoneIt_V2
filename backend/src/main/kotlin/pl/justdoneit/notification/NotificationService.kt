package pl.justdoneit.notification

import org.springframework.data.domain.Sort
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.PageRequestFactory
import pl.justdoneit.shared.ResourceNotFoundException
import java.time.Clock
import java.util.UUID

@Service
class NotificationService(
    private val notificationRepository: NotificationRepository,
    private val clock: Clock
) {
    @Transactional(readOnly = true)
    fun listNotifications(
        actor: AuthenticatedUser,
        unreadOnly: Boolean?,
        page: Int?,
        size: Int?,
        sort: String?
    ): NotificationListResponse {
        val companyId = actor.requireCompanyId()
        val pageable = PageRequestFactory.create(
            page = page,
            size = size,
            sort = sort,
            defaultSort = DEFAULT_SORT,
            allowedSortFields = ALLOWED_SORT_FIELDS
        )

        val resultPage = if (unreadOnly == true) {
            notificationRepository.findAllByCompanyIdAndRecipientUserIdAndIsReadFalse(
                companyId,
                actor.userId,
                pageable
            )
        } else {
            notificationRepository.findAllByCompanyIdAndRecipientUserId(
                companyId,
                actor.userId,
                pageable
            )
        }
        val unreadCount = if (unreadOnly == true) {
            resultPage.totalElements
        } else {
            notificationRepository.countByCompanyIdAndRecipientUserIdAndIsReadFalse(companyId, actor.userId)
        }

        return NotificationListResponse(
            items = resultPage.content.map { it.toResponse() },
            unreadCount = unreadCount,
            page = resultPage.number,
            size = resultPage.size,
            totalElements = resultPage.totalElements,
            totalPages = resultPage.totalPages
        )
    }

    @Transactional
    fun markAsRead(actor: AuthenticatedUser, notificationId: UUID): NotificationResponse {
        val companyId = actor.requireCompanyId()
        val notification = notificationRepository.findByIdAndCompanyIdAndRecipientUserId(
            notificationId,
            companyId,
            actor.userId
        ) ?: throw ResourceNotFoundException("Notification not found", NotificationErrorCodes.NOTIFICATION_NOT_FOUND)

        if (!notification.isRead) {
            notification.isRead = true
            notification.readAt = clock.instant()
            notificationRepository.save(notification)
        }
        return notification.toResponse()
    }

    @Transactional
    fun markAllAsRead(actor: AuthenticatedUser) {
        val companyId = actor.requireCompanyId()
        notificationRepository.markAllAsReadByCompanyIdAndRecipientUserId(companyId, actor.userId, clock.instant())
    }

    companion object {
        private val DEFAULT_SORT: Sort = Sort.by(Sort.Order.desc("createdAt"))
        private val ALLOWED_SORT_FIELDS: Set<String> = setOf("createdAt")
    }
}

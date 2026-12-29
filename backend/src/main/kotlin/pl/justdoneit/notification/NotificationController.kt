package pl.justdoneit.notification

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.HttpPreconditions
import java.time.Instant
import java.util.UUID

@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Notifications", description = "In-app notifications for the authenticated user")
class NotificationController(
    private val notificationService: NotificationService
) {
    @GetMapping
    @Operation(summary = "List own notifications with unreadCount, delta sync, and pagination")
    fun listNotifications(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @RequestParam(required = false) unreadOnly: Boolean?,
        @Parameter(description = "Optional ISO-8601 Instant cursor for delta sync (inclusive on updatedAt; clients should subtract a small overlap window such as 5s and deduplicate by ID)")
        @RequestParam(required = false) updatedSince: Instant?,
        @Parameter(description = "Zero-based page index (default 0)")
        @RequestParam(required = false) page: Int?,
        @Parameter(description = "Page size between 1 and 100 (default 20)")
        @RequestParam(required = false) size: Int?,
        @Parameter(description = "Sort format 'field,asc|desc' (default createdAt,desc). Allowed: createdAt, updatedAt")
        @RequestParam(required = false) sort: String?
    ): ResponseEntity<NotificationListResponse> {
        val response = notificationService.listNotifications(
            actor = principal,
            unreadOnly = unreadOnly,
            updatedSince = updatedSince,
            page = page,
            size = size,
            sort = sort
        )
        val builder = ResponseEntity.ok()
        response.serverTime?.let { builder.header(HttpPreconditions.SERVER_TIME_HEADER, it.toString()) }
        return builder.body(response)
    }

    @PostMapping("/{notificationId}/read")
    @Operation(summary = "Mark a single notification as read (idempotent)")
    fun markAsRead(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable notificationId: UUID
    ): NotificationResponse = notificationService.markAsRead(principal, notificationId)

    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Mark all unread notifications as read")
    fun markAllAsRead(@AuthenticationPrincipal principal: AuthenticatedUser) {
        notificationService.markAllAsRead(principal)
    }
}

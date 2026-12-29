/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.model

import kotlinx.serialization.Serializable

@Serializable
data class NotificationItem(
    val id: String,
    val type: NotificationType,
    val title: String,
    val body: String,
    val projectId: String? = null,
    val isRead: Boolean,
    val readAt: String? = null,
    val createdAt: String
)

@Serializable
data class NotificationListResponse(
    val items: List<NotificationItem>,
    val unreadCount: Long,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int
)

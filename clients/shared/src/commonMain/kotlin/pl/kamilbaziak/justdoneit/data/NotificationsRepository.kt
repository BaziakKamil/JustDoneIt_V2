/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.data

import pl.kamilbaziak.justdoneit.model.NotificationItem
import pl.kamilbaziak.justdoneit.model.NotificationListResponse
import pl.kamilbaziak.justdoneit.network.ApiResult

interface NotificationsRepository {
    suspend fun listNotifications(
        unreadOnly: Boolean? = null,
        page: Int = 0,
        size: Int = DEFAULT_PAGE_SIZE,
        sort: String? = null
    ): ApiResult<NotificationListResponse>

    suspend fun markAsRead(notificationId: String): ApiResult<NotificationItem>

    suspend fun markAllAsRead(): ApiResult<Unit>

    companion object {
        const val DEFAULT_PAGE_SIZE = DEFAULT_API_PAGE_SIZE
    }
}

class DefaultNotificationsRepository(
    private val api: NotificationsApi
) : NotificationsRepository {

    override suspend fun listNotifications(
        unreadOnly: Boolean?,
        page: Int,
        size: Int,
        sort: String?
    ): ApiResult<NotificationListResponse> = api.listNotifications(
        unreadOnly = unreadOnly,
        page = page,
        size = size,
        sort = sort
    )

    override suspend fun markAsRead(notificationId: String): ApiResult<NotificationItem> =
        api.markAsRead(notificationId)

    override suspend fun markAllAsRead(): ApiResult<Unit> = api.markAllAsRead()
}

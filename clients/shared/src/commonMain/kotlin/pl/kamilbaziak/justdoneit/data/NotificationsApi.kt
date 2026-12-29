/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.data

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import kotlinx.serialization.json.Json
import pl.kamilbaziak.justdoneit.model.NotificationItem
import pl.kamilbaziak.justdoneit.model.NotificationListResponse
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.network.DefaultApiJson
import pl.kamilbaziak.justdoneit.network.safeApiCall

interface NotificationsApi {
    suspend fun listNotifications(
        unreadOnly: Boolean? = null,
        page: Int? = null,
        size: Int? = null,
        sort: String? = null
    ): ApiResult<NotificationListResponse>

    suspend fun markAsRead(notificationId: String): ApiResult<NotificationItem>

    suspend fun markAllAsRead(): ApiResult<Unit>
}

class KtorNotificationsApi(
    private val httpClient: HttpClient,
    private val json: Json = DefaultApiJson
) : NotificationsApi {

    override suspend fun listNotifications(
        unreadOnly: Boolean?,
        page: Int?,
        size: Int?,
        sort: String?
    ): ApiResult<NotificationListResponse> = httpClient.safeApiCall(json) {
        get {
            url { appendValidatedSegments("notifications") }
            unreadOnly?.let { parameter("unreadOnly", it) }
            applyPagination(page, size, sort)
        }
    }

    override suspend fun markAsRead(notificationId: String): ApiResult<NotificationItem> =
        httpClient.safeApiCall(json) {
            post {
                url { appendValidatedSegments("notifications", notificationId, "read") }
            }
        }

    override suspend fun markAllAsRead(): ApiResult<Unit> =
        httpClient.safeApiCall(json) {
            post {
                url { appendValidatedSegments("notifications", "read-all") }
            }
        }
}

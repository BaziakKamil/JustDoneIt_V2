/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.data

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import pl.kamilbaziak.justdoneit.model.CreateMaterialRequest
import pl.kamilbaziak.justdoneit.model.CreateProjectCommentRequest
import pl.kamilbaziak.justdoneit.model.MaterialRequest
import pl.kamilbaziak.justdoneit.model.MaterialRequestStatus
import pl.kamilbaziak.justdoneit.model.PageResponse
import pl.kamilbaziak.justdoneit.model.ProjectComment
import pl.kamilbaziak.justdoneit.model.UpdateMaterialRequestStatusRequest
import pl.kamilbaziak.justdoneit.network.ApiHeaders
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.network.DefaultApiJson
import pl.kamilbaziak.justdoneit.network.safeApiCall

interface MaterialsAndCommentsApi {
    suspend fun listMaterialRequests(
        projectId: String,
        status: MaterialRequestStatus? = null,
        page: Int? = null,
        size: Int? = null,
        sort: String? = null
    ): ApiResult<PageResponse<MaterialRequest>>

    suspend fun createMaterialRequest(
        projectId: String,
        request: CreateMaterialRequest,
        idempotencyKey: String? = null
    ): ApiResult<MaterialRequest>

    suspend fun updateMaterialRequestStatus(
        projectId: String,
        requestId: String,
        request: UpdateMaterialRequestStatusRequest
    ): ApiResult<MaterialRequest>

    suspend fun listComments(
        projectId: String,
        page: Int? = null,
        size: Int? = null,
        sort: String? = null
    ): ApiResult<PageResponse<ProjectComment>>

    suspend fun createComment(
        projectId: String,
        request: CreateProjectCommentRequest,
        idempotencyKey: String? = null
    ): ApiResult<ProjectComment>
}

class KtorMaterialsAndCommentsApi(
    private val httpClient: HttpClient,
    private val json: Json = DefaultApiJson
) : MaterialsAndCommentsApi {

    override suspend fun listMaterialRequests(
        projectId: String,
        status: MaterialRequestStatus?,
        page: Int?,
        size: Int?,
        sort: String?
    ): ApiResult<PageResponse<MaterialRequest>> = httpClient.safeApiCall(json) {
        get {
            url { appendValidatedSegments("projects", projectId, "material-requests") }
            status?.let { parameter("status", it.name) }
            applyPagination(page, size, sort)
        }
    }

    override suspend fun createMaterialRequest(
        projectId: String,
        request: CreateMaterialRequest,
        idempotencyKey: String?
    ): ApiResult<MaterialRequest> = httpClient.safeApiCall(json) {
        post {
            url { appendValidatedSegments("projects", projectId, "material-requests") }
            idempotencyKey.normalizedHeaderValue()?.let { key ->
                header(ApiHeaders.IDEMPOTENCY_KEY, key)
            }
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    override suspend fun updateMaterialRequestStatus(
        projectId: String,
        requestId: String,
        request: UpdateMaterialRequestStatusRequest
    ): ApiResult<MaterialRequest> = httpClient.safeApiCall(json) {
        patch {
            url {
                appendValidatedSegments(
                    "projects",
                    projectId,
                    "material-requests",
                    requestId,
                    "status"
                )
            }
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    override suspend fun listComments(
        projectId: String,
        page: Int?,
        size: Int?,
        sort: String?
    ): ApiResult<PageResponse<ProjectComment>> = httpClient.safeApiCall(json) {
        get {
            url { appendValidatedSegments("projects", projectId, "comments") }
            applyPagination(page, size, sort)
        }
    }

    override suspend fun createComment(
        projectId: String,
        request: CreateProjectCommentRequest,
        idempotencyKey: String?
    ): ApiResult<ProjectComment> = httpClient.safeApiCall(json) {
        post {
            url { appendValidatedSegments("projects", projectId, "comments") }
            idempotencyKey.normalizedHeaderValue()?.let { key ->
                header(ApiHeaders.IDEMPOTENCY_KEY, key)
            }
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }
}

/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.data

import pl.kamilbaziak.justdoneit.model.CreateMaterialRequest
import pl.kamilbaziak.justdoneit.model.CreateProjectCommentRequest
import pl.kamilbaziak.justdoneit.model.MaterialRequest
import pl.kamilbaziak.justdoneit.model.MaterialRequestStatus
import pl.kamilbaziak.justdoneit.model.PageResponse
import pl.kamilbaziak.justdoneit.model.ProjectComment
import pl.kamilbaziak.justdoneit.model.UpdateMaterialRequestStatusRequest
import pl.kamilbaziak.justdoneit.network.ApiResult

interface MaterialsAndCommentsRepository {
    suspend fun listMaterialRequests(
        projectId: String,
        status: MaterialRequestStatus? = null,
        page: Int = 0,
        size: Int = DEFAULT_PAGE_SIZE,
        sort: String? = null
    ): ApiResult<PageResponse<MaterialRequest>>

    suspend fun createMaterialRequest(
        projectId: String,
        itemName: String,
        quantityNote: String? = null,
        stageId: String? = null,
        idempotencyKey: String? = null
    ): ApiResult<MaterialRequest>

    suspend fun updateMaterialRequestStatus(
        projectId: String,
        requestId: String,
        status: MaterialRequestStatus
    ): ApiResult<MaterialRequest>

    suspend fun listComments(
        projectId: String,
        page: Int = 0,
        size: Int = DEFAULT_PAGE_SIZE,
        sort: String? = null
    ): ApiResult<PageResponse<ProjectComment>>

    suspend fun createComment(
        projectId: String,
        content: String,
        idempotencyKey: String? = null
    ): ApiResult<ProjectComment>

    companion object {
        const val DEFAULT_PAGE_SIZE = DEFAULT_API_PAGE_SIZE
    }
}

class DefaultMaterialsAndCommentsRepository(
    private val api: MaterialsAndCommentsApi
) : MaterialsAndCommentsRepository {

    override suspend fun listMaterialRequests(
        projectId: String,
        status: MaterialRequestStatus?,
        page: Int,
        size: Int,
        sort: String?
    ): ApiResult<PageResponse<MaterialRequest>> = api.listMaterialRequests(
        projectId = projectId,
        status = status,
        page = page,
        size = size,
        sort = sort
    )

    override suspend fun createMaterialRequest(
        projectId: String,
        itemName: String,
        quantityNote: String?,
        stageId: String?,
        idempotencyKey: String?
    ): ApiResult<MaterialRequest> {
        val cleanItemName = itemName.trim()
        if (cleanItemName.isEmpty()) {
            return validationFailure(field = "itemName", message = "Item name is required")
        }
        return api.createMaterialRequest(
            projectId = projectId,
            request = CreateMaterialRequest(
                itemName = cleanItemName,
                quantityNote = quantityNote?.trim()?.takeIf { it.isNotEmpty() },
                stageId = stageId?.trim()?.takeIf { it.isNotEmpty() }
            ),
            idempotencyKey = idempotencyKey
        )
    }

    override suspend fun updateMaterialRequestStatus(
        projectId: String,
        requestId: String,
        status: MaterialRequestStatus
    ): ApiResult<MaterialRequest> = api.updateMaterialRequestStatus(
        projectId = projectId,
        requestId = requestId,
        request = UpdateMaterialRequestStatusRequest(status = status)
    )

    override suspend fun listComments(
        projectId: String,
        page: Int,
        size: Int,
        sort: String?
    ): ApiResult<PageResponse<ProjectComment>> = api.listComments(
        projectId = projectId,
        page = page,
        size = size,
        sort = sort
    )

    override suspend fun createComment(
        projectId: String,
        content: String,
        idempotencyKey: String?
    ): ApiResult<ProjectComment> {
        val cleanContent = content.trim()
        if (cleanContent.isEmpty()) {
            return validationFailure(field = "content", message = "Comment content is required")
        }
        return api.createComment(
            projectId = projectId,
            request = CreateProjectCommentRequest(content = cleanContent),
            idempotencyKey = idempotencyKey
        )
    }
}

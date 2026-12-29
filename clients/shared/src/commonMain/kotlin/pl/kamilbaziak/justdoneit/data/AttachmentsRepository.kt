/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.data

import pl.kamilbaziak.justdoneit.model.AttachmentItem
import pl.kamilbaziak.justdoneit.model.AttachmentType
import pl.kamilbaziak.justdoneit.model.AttachmentUploadPayload
import pl.kamilbaziak.justdoneit.model.DownloadedAttachment
import pl.kamilbaziak.justdoneit.model.MAX_ATTACHMENT_SIZE_BYTES as MODEL_MAX_ATTACHMENT_SIZE_BYTES
import pl.kamilbaziak.justdoneit.model.PageResponse
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiErrorCodes
import pl.kamilbaziak.justdoneit.network.ApiResult

interface AttachmentsRepository {
    suspend fun listAttachments(
        projectId: String,
        type: AttachmentType? = null,
        page: Int = 0,
        size: Int = DEFAULT_PAGE_SIZE,
        sort: String? = null
    ): ApiResult<PageResponse<AttachmentItem>>

    suspend fun uploadAttachment(
        projectId: String,
        type: AttachmentType,
        payload: AttachmentUploadPayload,
        stageId: String? = null
    ): ApiResult<AttachmentItem>

    suspend fun downloadAttachment(
        projectId: String,
        attachmentId: String
    ): ApiResult<DownloadedAttachment>

    suspend fun deleteAttachment(
        projectId: String,
        attachmentId: String
    ): ApiResult<Unit>

    companion object {
        const val DEFAULT_PAGE_SIZE = DEFAULT_API_PAGE_SIZE
        const val MAX_ATTACHMENT_SIZE_BYTES: Long = MODEL_MAX_ATTACHMENT_SIZE_BYTES
    }
}

class DefaultAttachmentsRepository(
    private val api: AttachmentsApi
) : AttachmentsRepository {

    override suspend fun listAttachments(
        projectId: String,
        type: AttachmentType?,
        page: Int,
        size: Int,
        sort: String?
    ): ApiResult<PageResponse<AttachmentItem>> = api.listAttachments(
        projectId = projectId,
        type = type,
        page = page,
        size = size,
        sort = sort
    )

    override suspend fun uploadAttachment(
        projectId: String,
        type: AttachmentType,
        payload: AttachmentUploadPayload,
        stageId: String?
    ): ApiResult<AttachmentItem> {
        if (payload.bytes.isEmpty()) {
            return validationFailure(
                field = "file",
                message = "File must not be empty",
                detail = "Attachment file must not be empty"
            )
        }
        if (payload.bytes.size.toLong() > AttachmentsRepository.MAX_ATTACHMENT_SIZE_BYTES) {
            return ApiResult.Failure(
                ApiError.Http(
                    statusCode = HTTP_PAYLOAD_TOO_LARGE,
                    code = ApiErrorCodes.FILE_TOO_LARGE,
                    title = "Payload Too Large",
                    detail = "Attachment exceeds the 15 MB size limit"
                )
            )
        }
        return api.uploadAttachment(
            projectId = projectId,
            type = type,
            payload = payload,
            stageId = stageId
        )
    }

    override suspend fun downloadAttachment(
        projectId: String,
        attachmentId: String
    ): ApiResult<DownloadedAttachment> = api.downloadAttachment(projectId, attachmentId)

    override suspend fun deleteAttachment(
        projectId: String,
        attachmentId: String
    ): ApiResult<Unit> = api.deleteAttachment(projectId, attachmentId)
}

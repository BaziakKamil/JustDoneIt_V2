/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.data

import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.accept
import io.ktor.client.request.delete
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentLength
import io.ktor.http.decodeURLPart
import io.ktor.http.isSuccess
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readAvailable
import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import kotlinx.serialization.json.Json
import pl.kamilbaziak.justdoneit.model.AttachmentItem
import pl.kamilbaziak.justdoneit.model.AttachmentType
import pl.kamilbaziak.justdoneit.model.AttachmentUploadPayload
import pl.kamilbaziak.justdoneit.model.DownloadedAttachment
import pl.kamilbaziak.justdoneit.model.PageResponse
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiErrorCodes
import pl.kamilbaziak.justdoneit.network.ApiErrorMapper
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.network.DefaultApiJson
import pl.kamilbaziak.justdoneit.network.safeApiCall

interface AttachmentsApi {
    suspend fun listAttachments(
        projectId: String,
        type: AttachmentType? = null,
        page: Int? = null,
        size: Int? = null,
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
}

class KtorAttachmentsApi(
    private val httpClient: HttpClient,
    private val json: Json = DefaultApiJson,
    private val maxDownloadSizeBytes: Long = AttachmentsRepository.MAX_ATTACHMENT_SIZE_BYTES
) : AttachmentsApi {

    override suspend fun listAttachments(
        projectId: String,
        type: AttachmentType?,
        page: Int?,
        size: Int?,
        sort: String?
    ): ApiResult<PageResponse<AttachmentItem>> = httpClient.safeApiCall(json) {
        get {
            url { appendValidatedSegments("projects", projectId, "attachments") }
            type?.let { parameter("type", it.name) }
            applyPagination(page, size, sort)
        }
    }

    override suspend fun uploadAttachment(
        projectId: String,
        type: AttachmentType,
        payload: AttachmentUploadPayload,
        stageId: String?
    ): ApiResult<AttachmentItem> = httpClient.safeApiCall(json) {
        val safeFilename = sanitizeHeaderFilename(payload.fileName)
        val safeMimeType = sanitizeMimeType(payload.mimeType)
        post {
            url { appendValidatedSegments("projects", projectId, "attachments") }
            timeout { requestTimeoutMillis = TRANSFER_REQUEST_TIMEOUT_MS }
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append("type", type.name)
                        stageId?.trim()?.takeIf { it.isNotEmpty() }?.let { append("stageId", it) }
                        append(
                            key = "file",
                            value = payload.bytes,
                            headers = Headers.build {
                                append(HttpHeaders.ContentType, safeMimeType)
                                append(
                                    HttpHeaders.ContentDisposition,
                                    "filename=\"$safeFilename\""
                                )
                            }
                        )
                    }
                )
            )
        }
    }

    override suspend fun downloadAttachment(
        projectId: String,
        attachmentId: String
    ): ApiResult<DownloadedAttachment> = try {
        httpClient.prepareGet {
            url {
                appendValidatedSegments(
                    "projects",
                    projectId,
                    "attachments",
                    attachmentId,
                    "content"
                )
            }
            timeout { requestTimeoutMillis = TRANSFER_REQUEST_TIMEOUT_MS }
            headers.remove(HttpHeaders.Accept)
            accept(ContentType.Any)
        }.execute { response ->
            if (!response.status.isSuccess()) {
                return@execute ApiResult.Failure(ApiErrorMapper.fromHttpResponse(response, json))
            }

            val declaredLength = response.contentLength()
            if (declaredLength != null && declaredLength > maxDownloadSizeBytes) {
                response.bodyAsChannel().cancel()
                return@execute fileTooLargeFailure()
            }

            val channel = response.bodyAsChannel()
            val buffer = Buffer()
            val chunk = ByteArray(DOWNLOAD_CHUNK_SIZE_BYTES)
            var totalBytes = 0L

            while (!channel.isClosedForRead) {
                val read = channel.readAvailable(chunk, 0, chunk.size)
                if (read <= 0) break
                totalBytes += read
                if (totalBytes > maxDownloadSizeBytes) {
                    channel.cancel()
                    return@execute fileTooLargeFailure()
                }
                buffer.write(chunk, 0, read)
            }

            val bytes = buffer.readByteArray()
            val fileName = parseContentDispositionFileName(
                response.headers[HttpHeaders.ContentDisposition]
            )
            val mimeType = response.headers[HttpHeaders.ContentType]
                ?.substringBefore(';')
                ?.trim()
                ?.takeIf { it.isNotEmpty() }

            ApiResult.Success(
                DownloadedAttachment(
                    fileName = fileName,
                    mimeType = mimeType,
                    bytes = bytes
                )
            )
        }
    } catch (throwable: Throwable) {
        ApiResult.Failure(ApiErrorMapper.fromThrowable(throwable))
    }

    override suspend fun deleteAttachment(
        projectId: String,
        attachmentId: String
    ): ApiResult<Unit> = httpClient.safeApiCall(json) {
        delete {
            url { appendValidatedSegments("projects", projectId, "attachments", attachmentId) }
        }
    }

    private fun fileTooLargeFailure(): ApiResult.Failure = ApiResult.Failure(
        ApiError.Http(
            statusCode = HTTP_PAYLOAD_TOO_LARGE,
            code = ApiErrorCodes.FILE_TOO_LARGE,
            title = "Payload Too Large",
            detail = "Attachment exceeds the 15 MB size limit"
        )
    )

    internal companion object {
        const val TRANSFER_REQUEST_TIMEOUT_MS: Long = 120_000L
        private const val DOWNLOAD_CHUNK_SIZE_BYTES = 16 * 1024

        fun sanitizeHeaderFilename(raw: String): String =
            raw.substringAfterLast('/')
                .substringAfterLast('\\')
                .filterNot { it.isISOControl() || it == '"' || it == '\\' || it == '/' }
                .trim()
                .takeIf { it.isNotEmpty() && it != "." && it != ".." }
                ?: "attachment"

        fun sanitizeMimeType(raw: String): String {
            val cleaned = raw.filterNot { it.isISOControl() }.trim()
            val parsed = runCatching { ContentType.parse(cleaned) }.getOrNull()
            return if (parsed != null && parsed.contentType.isNotBlank() && parsed.contentSubtype.isNotBlank()) {
                "${parsed.contentType}/${parsed.contentSubtype}"
            } else {
                ContentType.Application.OctetStream.toString()
            }
        }

        fun parseContentDispositionFileName(header: String?): String? {
            if (header.isNullOrBlank()) return null
            val params = splitHeaderParameters(header)
            var extendedValue: String? = null
            var basicValue: String? = null

            for (part in params) {
                val eqIndex = part.indexOf('=')
                if (eqIndex <= 0) continue
                val key = part.substring(0, eqIndex).trim().lowercase()
                val rawValue = part.substring(eqIndex + 1).trim()
                when (key) {
                    "filename*" -> {
                        val encoded = rawValue.substringAfter("''", missingDelimiterValue = rawValue)
                        extendedValue = runCatching { encoded.decodeURLPart() }.getOrNull()
                    }
                    "filename" -> {
                        basicValue = rawValue.removeSurrounding("\"")
                    }
                }
            }

            return sanitizeDownloadedFileName(extendedValue)
                ?: sanitizeDownloadedFileName(basicValue)
        }

        private fun sanitizeDownloadedFileName(raw: String?): String? {
            if (raw.isNullOrBlank()) return null
            val baseName = raw.substringAfterLast('/')
                .substringAfterLast('\\')
                .filterNot { it.isISOControl() }
                .trim()
            if (baseName.isEmpty() || baseName == "." || baseName == "..") {
                return null
            }
            return baseName
        }

        private fun splitHeaderParameters(header: String): List<String> {
            val result = mutableListOf<String>()
            val current = StringBuilder()
            var inQuotes = false
            var escaped = false

            for (ch in header) {
                when {
                    escaped -> {
                        current.append(ch)
                        escaped = false
                    }
                    ch == '\\' && inQuotes -> escaped = true
                    ch == '"' -> {
                        inQuotes = !inQuotes
                        current.append(ch)
                    }
                    ch == ';' && !inQuotes -> {
                        result += current.toString().trim()
                        current.clear()
                    }
                    else -> current.append(ch)
                }
            }
            if (current.isNotEmpty()) {
                result += current.toString().trim()
            }
            return result
        }
    }
}

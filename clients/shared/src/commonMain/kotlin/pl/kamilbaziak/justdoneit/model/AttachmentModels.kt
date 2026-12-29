/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.model

import kotlinx.serialization.Serializable

const val MAX_ATTACHMENT_SIZE_BYTES: Long = 15L * 1024L * 1024L

@Serializable
data class AttachmentItem(
    val id: String,
    val projectId: String,
    val stageId: String? = null,
    val type: AttachmentType,
    val fileName: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val uploadedById: String,
    val uploadedByFullName: String? = null,
    val createdAt: String
)

class AttachmentUploadPayload(
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AttachmentUploadPayload) return false
        return fileName == other.fileName &&
            mimeType == other.mimeType &&
            bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = fileName.hashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + bytes.contentHashCode()
        return result
    }

    override fun toString(): String =
        "AttachmentUploadPayload(fileName=$fileName, mimeType=$mimeType, sizeBytes=${bytes.size})"
}

class DownloadedAttachment(
    val fileName: String?,
    val mimeType: String?,
    val bytes: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DownloadedAttachment) return false
        return fileName == other.fileName &&
            mimeType == other.mimeType &&
            bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = fileName?.hashCode() ?: 0
        result = 31 * result + (mimeType?.hashCode() ?: 0)
        result = 31 * result + bytes.contentHashCode()
        return result
    }

    override fun toString(): String =
        "DownloadedAttachment(fileName=$fileName, mimeType=$mimeType, sizeBytes=${bytes.size})"
}

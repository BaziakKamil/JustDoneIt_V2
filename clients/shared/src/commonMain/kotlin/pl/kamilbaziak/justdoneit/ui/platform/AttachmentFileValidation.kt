package pl.kamilbaziak.justdoneit.ui.platform

import pl.kamilbaziak.justdoneit.model.AttachmentType
import pl.kamilbaziak.justdoneit.model.AttachmentUploadPayload
import pl.kamilbaziak.justdoneit.model.MAX_ATTACHMENT_SIZE_BYTES as MODEL_MAX_ATTACHMENT_SIZE_BYTES

val ALLOWED_PDF_MIME_TYPES: Set<String> = setOf("application/pdf")

val ALLOWED_IMAGE_MIME_TYPES: Set<String> = setOf(
    "image/jpeg",
    "image/png",
    "image/webp"
)

val ALL_ALLOWED_ATTACHMENT_MIME_TYPES: Set<String> =
    ALLOWED_PDF_MIME_TYPES + ALLOWED_IMAGE_MIME_TYPES

const val MAX_ATTACHMENT_SIZE_BYTES: Long = MODEL_MAX_ATTACHMENT_SIZE_BYTES

enum class AttachmentValidationFailure {
    EMPTY_FILE,
    FILE_TOO_LARGE,
    UNSUPPORTED_MIME_TYPE,
    INVALID_FILE_SIGNATURE
}

fun allowedMimeTypesFor(type: AttachmentType): List<String> = when (type) {
    AttachmentType.PLAN_PDF -> ALLOWED_PDF_MIME_TYPES.toList()
    AttachmentType.SITE_PHOTO,
    AttachmentType.STAGE_PHOTO,
    AttachmentType.OTHER -> ALLOWED_IMAGE_MIME_TYPES.toList()
}

fun normalizeAttachmentMimeType(rawMimeType: String?): String =
    rawMimeType?.substringBefore(';')?.trim()?.lowercase().orEmpty()

fun validateAttachmentPayload(
    type: AttachmentType,
    payload: AttachmentUploadPayload,
    maxBytes: Long = MAX_ATTACHMENT_SIZE_BYTES
): AttachmentValidationFailure? {
    if (payload.bytes.isEmpty()) {
        return AttachmentValidationFailure.EMPTY_FILE
    }
    if (payload.bytes.size.toLong() > maxBytes) {
        return AttachmentValidationFailure.FILE_TOO_LARGE
    }
    val normalizedMime = normalizeAttachmentMimeType(payload.mimeType)
    val allowedMimes = when (type) {
        AttachmentType.PLAN_PDF -> ALLOWED_PDF_MIME_TYPES
        AttachmentType.SITE_PHOTO,
        AttachmentType.STAGE_PHOTO,
        AttachmentType.OTHER -> ALLOWED_IMAGE_MIME_TYPES
    }
    if (normalizedMime !in allowedMimes) {
        return AttachmentValidationFailure.UNSUPPORTED_MIME_TYPE
    }
    if (!matchesMagicBytes(normalizedMime, payload.bytes)) {
        return AttachmentValidationFailure.INVALID_FILE_SIGNATURE
    }
    return null
}

private fun matchesMagicBytes(mimeType: String, bytes: ByteArray): Boolean = when (mimeType) {
    "application/pdf" ->
        bytes.size >= 5 &&
            bytes[0] == 0x25.toByte() && // %
            bytes[1] == 0x50.toByte() && // P
            bytes[2] == 0x44.toByte() && // D
            bytes[3] == 0x46.toByte() && // F
            bytes[4] == 0x2D.toByte()    // -

    "image/jpeg" ->
        bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()

    "image/png" ->
        bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() &&
            bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() &&
            bytes[7] == 0x0A.toByte()

    "image/webp" ->
        bytes.size >= 12 &&
            bytes[0] == 0x52.toByte() && // R
            bytes[1] == 0x49.toByte() && // I
            bytes[2] == 0x46.toByte() && // F
            bytes[3] == 0x46.toByte() && // F
            bytes[8] == 0x57.toByte() && // W
            bytes[9] == 0x45.toByte() && // E
            bytes[10] == 0x42.toByte() && // B
            bytes[11] == 0x50.toByte()    // P

    else -> false
}

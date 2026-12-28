package pl.justdoneit.attachment

import org.springframework.stereotype.Component
import org.springframework.web.multipart.MultipartFile
import pl.justdoneit.shared.PayloadTooLargeException
import pl.justdoneit.shared.UnsupportedMediaTypeException
import pl.justdoneit.shared.ValidationException
import java.util.Locale

data class ValidatedAttachmentFile(
    val sanitizedFileName: String,
    val detectedMimeType: String,
    val fileSizeBytes: Long
)

@Component
class AttachmentFileValidator {

    fun validateAndInspect(file: MultipartFile, type: AttachmentType): ValidatedAttachmentFile {
        val size = file.size
        if (file.isEmpty || size <= 0L) {
            throw ValidationException(mapOf("file" to "Uploaded file must not be empty"))
        }
        if (size > MAX_FILE_SIZE_BYTES) {
            throw PayloadTooLargeException(
                message = "Uploaded file exceeds the maximum allowed size of 15 MB"
            )
        }

        val header = file.inputStream.use { it.readNBytes(HEADER_READ_BYTES) }
        val detectedMime = detectMimeType(header)
            ?: throw UnsupportedMediaTypeException(
                code = AttachmentErrorCodes.UNSUPPORTED_FILE_TYPE,
                message = "Unsupported file format. Allowed formats: PDF, JPEG, PNG, WebP"
            )

        validateMimeMatchesType(type, detectedMime)
        val sanitizedName = sanitizeFileName(file.originalFilename, detectedMime)

        return ValidatedAttachmentFile(
            sanitizedFileName = sanitizedName,
            detectedMimeType = detectedMime,
            fileSizeBytes = size
        )
    }

    internal fun detectMimeType(header: ByteArray): String? {
        if (isPdf(header)) return MIME_PDF
        if (isJpeg(header)) return MIME_JPEG
        if (startsWith(header, PNG_MAGIC)) return MIME_PNG
        if (isWebp(header)) return MIME_WEBP
        return null
    }

    internal fun sanitizeFileName(rawName: String?, detectedMime: String): String {
        val canonicalExt = canonicalExtensionForMime(detectedMime)
        val allowedExts = allowedExtensionsForMime(detectedMime)

        val cleaned = rawName
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.filterNot { it.isISOControl() }
            ?.replace(UNSAFE_FILENAME_CHARS, "_")
            ?.replace(CONSECUTIVE_DOTS, ".")
            ?.trim { it.isWhitespace() || it == '.' }
            .orEmpty()

        val withValidExtension = if (cleaned.isBlank()) {
            "attachment.$canonicalExt"
        } else {
            val dotIndex = cleaned.lastIndexOf('.')
            val existingExt = if (dotIndex in 1 until cleaned.length - 1) {
                cleaned.substring(dotIndex + 1).lowercase(Locale.ROOT)
            } else {
                null
            }
            when {
                existingExt != null && existingExt in allowedExts -> cleaned
                existingExt != null -> "${cleaned.substring(0, dotIndex)}.$canonicalExt"
                else -> "$cleaned.$canonicalExt"
            }
        }

        if (withValidExtension.length <= MAX_FILENAME_LENGTH) {
            return withValidExtension
        }
        val dotIndex = withValidExtension.lastIndexOf('.')
        val ext = withValidExtension.substring(dotIndex)
        return withValidExtension.substring(0, MAX_FILENAME_LENGTH - ext.length) + ext
    }

    private fun validateMimeMatchesType(type: AttachmentType, detectedMime: String) {
        when (type) {
            AttachmentType.PLAN_PDF -> {
                if (detectedMime != MIME_PDF) {
                    throw UnsupportedMediaTypeException(
                        code = AttachmentErrorCodes.UNSUPPORTED_FILE_TYPE,
                        message = "PLAN_PDF attachments must be valid PDF documents"
                    )
                }
            }
            AttachmentType.SITE_PHOTO, AttachmentType.STAGE_PHOTO, AttachmentType.OTHER -> {
                if (detectedMime !in IMAGE_MIME_TYPES) {
                    throw UnsupportedMediaTypeException(
                        code = AttachmentErrorCodes.UNSUPPORTED_FILE_TYPE,
                        message = "$type attachments must be valid JPEG, PNG, or WebP images"
                    )
                }
            }
        }
    }

    private fun isPdf(header: ByteArray): Boolean =
        header.size >= PDF_HEADER_MIN_BYTES &&
            startsWith(header, PDF_MAGIC) &&
            (header[5] == '1'.code.toByte() || header[5] == '2'.code.toByte()) &&
            header[6] == '.'.code.toByte() &&
            header[7] in '0'.code.toByte()..'9'.code.toByte()

    private fun isJpeg(header: ByteArray): Boolean {
        if (header.size < JPEG_HEADER_MIN_BYTES || !startsWith(header, JPEG_MAGIC)) return false
        val marker = header[3].toInt() and 0xFF
        return marker in 0xE0..0xEF || marker in 0xC0..0xC3 || marker == 0xDB || marker == 0xFE
    }

    private fun isWebp(header: ByteArray): Boolean =
        header.size >= WEBP_HEADER_MIN_BYTES &&
            startsWith(header, RIFF_MAGIC) &&
            matchesAt(header, WEBP_MAGIC, WEBP_MAGIC_OFFSET) &&
            WEBP_CHUNK_MAGICS.any { matchesAt(header, it, WEBP_CHUNK_OFFSET) }

    private fun startsWith(data: ByteArray, prefix: ByteArray): Boolean =
        matchesAt(data, prefix, 0)

    private fun matchesAt(data: ByteArray, pattern: ByteArray, offset: Int): Boolean {
        if (data.size < offset + pattern.size) return false
        for (i in pattern.indices) {
            if (data[offset + i] != pattern[i]) return false
        }
        return true
    }

    private fun canonicalExtensionForMime(mime: String): String = when (mime) {
        MIME_PDF -> "pdf"
        MIME_JPEG -> "jpg"
        MIME_PNG -> "png"
        MIME_WEBP -> "webp"
        else -> "bin"
    }

    private fun allowedExtensionsForMime(mime: String): Set<String> = when (mime) {
        MIME_PDF -> setOf("pdf")
        MIME_JPEG -> setOf("jpg", "jpeg")
        MIME_PNG -> setOf("png")
        MIME_WEBP -> setOf("webp")
        else -> emptySet()
    }

    companion object {
        const val MAX_FILE_SIZE_BYTES = 15L * 1024L * 1024L
        private const val HEADER_READ_BYTES = 16
        private const val MAX_FILENAME_LENGTH = 255
        private const val PDF_HEADER_MIN_BYTES = 8
        private const val JPEG_HEADER_MIN_BYTES = 4
        private const val WEBP_HEADER_MIN_BYTES = 16
        private const val WEBP_MAGIC_OFFSET = 8
        private const val WEBP_CHUNK_OFFSET = 12

        const val MIME_PDF = "application/pdf"
        const val MIME_JPEG = "image/jpeg"
        const val MIME_PNG = "image/png"
        const val MIME_WEBP = "image/webp"

        private val IMAGE_MIME_TYPES = setOf(MIME_JPEG, MIME_PNG, MIME_WEBP)
        private val PDF_MAGIC = byteArrayOf(0x25, 0x50, 0x44, 0x46, 0x2D) // %PDF-
        private val JPEG_MAGIC = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
        private val PNG_MAGIC = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        private val RIFF_MAGIC = byteArrayOf(0x52, 0x49, 0x46, 0x46) // RIFF
        private val WEBP_MAGIC = byteArrayOf(0x57, 0x45, 0x42, 0x50) // WEBP
        private val WEBP_CHUNK_MAGICS = listOf(
            byteArrayOf(0x56, 0x50, 0x38, 0x20), // "VP8 "
            byteArrayOf(0x56, 0x50, 0x38, 0x4C), // "VP8L"
            byteArrayOf(0x56, 0x50, 0x38, 0x58)  // "VP8X"
        )

        private val UNSAFE_FILENAME_CHARS = Regex("[^A-Za-z0-9._\\- ]")
        private val CONSECUTIVE_DOTS = Regex("\\.{2,}")
    }
}

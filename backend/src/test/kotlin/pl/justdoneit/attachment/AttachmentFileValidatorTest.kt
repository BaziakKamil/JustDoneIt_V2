package pl.justdoneit.attachment

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockMultipartFile
import pl.justdoneit.shared.PayloadTooLargeException
import pl.justdoneit.shared.UnsupportedMediaTypeException
import pl.justdoneit.shared.ValidationException

class AttachmentFileValidatorTest {

    private val validator = AttachmentFileValidator()

    @Test
    fun `detects valid PDF, JPEG, PNG, and WebP magic bytes and sanitizes filenames`() {
        val pdfBytes = "%PDF-1.7\n%sample".toByteArray()
        val jpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00)
        val pngBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00)
        val webpBytes = "RIFF\u0024\u0000\u0000\u0000WEBPVP8 ".toByteArray(Charsets.ISO_8859_1)

        val pdfResult = validator.validateAndInspect(
            MockMultipartFile("file", "../../rysunek\"<script>.pdf", "application/octet-stream", pdfBytes),
            AttachmentType.PLAN_PDF
        )
        assertEquals(AttachmentFileValidator.MIME_PDF, pdfResult.detectedMimeType)
        assertTrue(!pdfResult.sanitizedFileName.contains(".."))
        assertTrue(!pdfResult.sanitizedFileName.contains('/'))
        assertTrue(!pdfResult.sanitizedFileName.contains('"'))
        assertTrue(pdfResult.sanitizedFileName.endsWith(".pdf"))

        assertEquals(
            AttachmentFileValidator.MIME_JPEG,
            validator.validateAndInspect(MockMultipartFile("file", "photo.jpg", "image/jpeg", jpegBytes), AttachmentType.SITE_PHOTO).detectedMimeType
        )
        assertEquals(
            AttachmentFileValidator.MIME_PNG,
            validator.validateAndInspect(MockMultipartFile("file", "stage.png", "image/png", pngBytes), AttachmentType.STAGE_PHOTO).detectedMimeType
        )
        assertEquals(
            AttachmentFileValidator.MIME_WEBP,
            validator.validateAndInspect(MockMultipartFile("file", "other.webp", "image/webp", webpBytes), AttachmentType.OTHER).detectedMimeType
        )
    }

    @Test
    fun `rejects fake exe renamed to pdf, type-mime mismatches, empty files, and files over 15 MB`() {
        val fakeExeAsPdf = MockMultipartFile("file", "plan.pdf", "application/pdf", "MZ\u0090\u0000fake-exe".toByteArray(Charsets.ISO_8859_1))
        assertThrows(UnsupportedMediaTypeException::class.java) {
            validator.validateAndInspect(fakeExeAsPdf, AttachmentType.PLAN_PDF)
        }

        val jpegBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        assertThrows(UnsupportedMediaTypeException::class.java) {
            validator.validateAndInspect(MockMultipartFile("file", "photo.jpg", "image/jpeg", jpegBytes), AttachmentType.PLAN_PDF)
        }

        val pdfBytes = "%PDF-1.4\nbody".toByteArray()
        assertThrows(UnsupportedMediaTypeException::class.java) {
            validator.validateAndInspect(MockMultipartFile("file", "doc.pdf", "application/pdf", pdfBytes), AttachmentType.SITE_PHOTO)
        }

        val emptyFile = MockMultipartFile("file", "empty.pdf", "application/pdf", ByteArray(0))
        assertThrows(ValidationException::class.java) {
            validator.validateAndInspect(emptyFile, AttachmentType.PLAN_PDF)
        }

        val oversized = ByteArray(AttachmentFileValidator.MAX_FILE_SIZE_BYTES.toInt() + 1).apply {
            "%PDF-1.7".toByteArray().copyInto(this)
        }
        assertThrows(PayloadTooLargeException::class.java) {
            validator.validateAndInspect(MockMultipartFile("file", "huge.pdf", "application/pdf", oversized), AttachmentType.PLAN_PDF)
        }
    }

    @Test
    fun `reconciles spoofed extensions, rejects truncated headers and non-WebP RIFF, and caps long filenames`() {
        val pngBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00)
        val spoofed = validator.validateAndInspect(
            MockMultipartFile("file", "malware.exe", "image/png", pngBytes),
            AttachmentType.SITE_PHOTO
        )
        assertEquals("malware.png", spoofed.sanitizedFileName)

        assertEquals("attachment.pdf", validator.sanitizeFileName("   ...  ", AttachmentFileValidator.MIME_PDF))
        assertEquals("attachment.jpg", validator.sanitizeFileName(null, AttachmentFileValidator.MIME_JPEG))
        assertEquals("photo.jpeg", validator.sanitizeFileName("C:\\temp\\photo.jpeg", AttachmentFileValidator.MIME_JPEG))

        val longName = "a".repeat(300) + ".pdf"
        val capped = validator.sanitizeFileName(longName, AttachmentFileValidator.MIME_PDF)
        assertEquals(255, capped.length)
        assertTrue(capped.endsWith(".pdf"))

        // Truncated PDF (%PDF- without version) and non-WebP RIFF (WAVE) are rejected
        val truncatedPdf = MockMultipartFile("file", "short.pdf", "application/pdf", "%PDF-".toByteArray())
        assertThrows(UnsupportedMediaTypeException::class.java) {
            validator.validateAndInspect(truncatedPdf, AttachmentType.PLAN_PDF)
        }

        val wavBytes = "RIFF\u0024\u0000\u0000\u0000WAVEfmt ".toByteArray(Charsets.ISO_8859_1)
        assertThrows(UnsupportedMediaTypeException::class.java) {
            validator.validateAndInspect(MockMultipartFile("file", "sound.webp", "image/webp", wavBytes), AttachmentType.OTHER)
        }
    }
}

/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.common

import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.error_project_closed
import justdoneit.shared.generated.resources.error_server_unavailable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import pl.kamilbaziak.justdoneit.model.AttachmentType
import pl.kamilbaziak.justdoneit.model.AttachmentUploadPayload
import pl.kamilbaziak.justdoneit.network.ApiClientConfig
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiErrorCodes
import pl.kamilbaziak.justdoneit.ui.platform.AttachmentValidationFailure
import pl.kamilbaziak.justdoneit.ui.platform.MAX_ATTACHMENT_SIZE_BYTES
import pl.kamilbaziak.justdoneit.ui.platform.buildAttachmentContentUrl
import pl.kamilbaziak.justdoneit.ui.platform.validateAttachmentPayload

class And03FormattersAndValidationTest {

    @Test
    fun formatFileSizeBytesFormatsBytesKilobytesAndMegabytes() {
        assertEquals("0 B", formatFileSizeBytes(0L))
        assertEquals("512 B", formatFileSizeBytes(512L))
        assertEquals("1.0 KB", formatFileSizeBytes(1024L))
        assertEquals("2.5 KB", formatFileSizeBytes(2560L))
        assertEquals("1.0 MB", formatFileSizeBytes(1024L * 1024L))
        assertEquals("2.4 MB", formatFileSizeBytes(2_516_582L))
        assertEquals("0 B", formatFileSizeBytes(-10L))
    }

    @Test
    fun validateAttachmentPayloadChecksSizeMimeAndMagicBytes() {
        val validPdf = byteArrayOf(0x25, 0x50, 0x44, 0x46, 0x2D, 0x31, 0x2E, 0x34)
        val validJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val validPng = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00
        )
        val validWebp = byteArrayOf(
            0x52, 0x49, 0x46, 0x46, 0x00, 0x00, 0x00, 0x00, 0x57, 0x45, 0x42, 0x50
        )

        assertNull(
            validateAttachmentPayload(
                AttachmentType.PLAN_PDF,
                AttachmentUploadPayload("plan.pdf", "application/pdf", validPdf)
            )
        )
        assertNull(
            validateAttachmentPayload(
                AttachmentType.SITE_PHOTO,
                AttachmentUploadPayload("site.jpg", "image/jpeg", validJpeg)
            )
        )
        assertNull(
            validateAttachmentPayload(
                AttachmentType.STAGE_PHOTO,
                AttachmentUploadPayload("stage.png", "image/png", validPng)
            )
        )
        assertNull(
            validateAttachmentPayload(
                AttachmentType.SITE_PHOTO,
                AttachmentUploadPayload("site.webp", "image/webp", validWebp)
            )
        )

        assertEquals(
            AttachmentValidationFailure.EMPTY_FILE,
            validateAttachmentPayload(
                AttachmentType.PLAN_PDF,
                AttachmentUploadPayload("empty.pdf", "application/pdf", byteArrayOf())
            )
        )
        assertEquals(
            AttachmentValidationFailure.FILE_TOO_LARGE,
            validateAttachmentPayload(
                AttachmentType.PLAN_PDF,
                AttachmentUploadPayload("big.pdf", "application/pdf", validPdf),
                maxBytes = 4L
            )
        )
        assertEquals(
            AttachmentValidationFailure.UNSUPPORTED_MIME_TYPE,
            validateAttachmentPayload(
                AttachmentType.PLAN_PDF,
                AttachmentUploadPayload("photo.jpg", "image/jpeg", validJpeg)
            )
        )
        assertEquals(
            AttachmentValidationFailure.UNSUPPORTED_MIME_TYPE,
            validateAttachmentPayload(
                AttachmentType.SITE_PHOTO,
                AttachmentUploadPayload("plan.pdf", "application/pdf", validPdf)
            )
        )
        // Spoofed executable disguised as PDF
        assertEquals(
            AttachmentValidationFailure.INVALID_FILE_SIGNATURE,
            validateAttachmentPayload(
                AttachmentType.PLAN_PDF,
                AttachmentUploadPayload("evil.pdf", "application/pdf", byteArrayOf(0x4D, 0x5A, 0x90.toByte(), 0x00, 0x03))
            )
        )
        assertEquals(15L * 1024L * 1024L, MAX_ATTACHMENT_SIZE_BYTES)
    }

    @Test
    fun buildAttachmentContentUrlValidatesPathSegments() {
        val config = ApiClientConfig(baseUrl = "https://api.justdoneit.test/api/v1")
        assertEquals(
            "https://api.justdoneit.test/api/v1/projects/proj-1/attachments/att-2/content",
            buildAttachmentContentUrl(config, "proj-1", "att-2")
        )
        assertFailsWith<IllegalArgumentException> {
            buildAttachmentContentUrl(config, "..", "att-2")
        }
        assertFailsWith<IllegalArgumentException> {
            buildAttachmentContentUrl(config, "proj-1", "   ")
        }
    }

    @Test
    fun apiErrorToUiTextRedactsServerErrorsAndMapsDomainCodes() {
        val serverError = ApiError.Http(500, ApiErrorCodes.INTERNAL_ERROR, "Error", "Sensitive SQL details")
        val serverText = assertIs<UiText.StringResourceText>(serverError.toUiText())
        assertEquals(Res.string.error_server_unavailable, serverText.resource)

        val closedError = ApiError.Http(409, ApiErrorCodes.PROJECT_CLOSED, "Conflict", "Closed")
        val closedText = assertIs<UiText.StringResourceText>(closedError.toUiText())
        assertEquals(Res.string.error_project_closed, closedText.resource)
    }
}

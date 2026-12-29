/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.common

import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.create_project_validation_tool_max_length
import justdoneit.shared.generated.resources.create_project_validation_tools_max_count
import justdoneit.shared.generated.resources.edit_project_validation_address
import justdoneit.shared.generated.resources.edit_project_validation_date_order
import justdoneit.shared.generated.resources.edit_project_validation_description
import justdoneit.shared.generated.resources.edit_project_validation_end_date
import justdoneit.shared.generated.resources.edit_project_validation_start_date
import justdoneit.shared.generated.resources.edit_project_validation_supervisor
import justdoneit.shared.generated.resources.edit_project_validation_title
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.TimeZoneContext
import pl.kamilbaziak.justdoneit.model.AttachmentType
import pl.kamilbaziak.justdoneit.model.AttachmentUploadPayload
import pl.kamilbaziak.justdoneit.ui.platform.AttachmentValidationFailure
import pl.kamilbaziak.justdoneit.ui.platform.allowedMimeTypesFor
import pl.kamilbaziak.justdoneit.ui.platform.normalizeAttachmentMimeType
import pl.kamilbaziak.justdoneit.ui.platform.validateAttachmentPayload

class FormattersAndFileValidationEdgeCasesTest {

    @Test
    fun dateTimeFormattingHandlesInvalidBlankAndTimezoneRollover() {
        assertNull(formatIsoDateToPolish(null))
        assertNull(formatIsoDateToPolish("   "))
        assertEquals("not-a-date", formatIsoDateToPolish("not-a-date"))

        assertEquals(
            "01.01.2027, 00:30",
            formatIsoTimestampToPolish("2026-12-31T23:30:00Z", TimeZoneContext.System.get("Europe/Warsaw"))
        )
        assertFalse(isValidIsoDate(""))
        assertFalse(isValidIsoDate("2026-13-01"))
        assertTrue(isValidIsoDate("2026-12-28"))
        assertEquals(0, compareIsoDates("2026-12-28", "2026-12-28"))
        assertNull(compareIsoDates("invalid", "2026-12-28"))
    }

    @Test
    fun fileSizeFormatterCoversByteKilobyteAndMegabyteBoundaries() {
        assertEquals("0 B", formatFileSizeBytes(-5L))
        assertEquals("1023 B", formatFileSizeBytes(1023L))
        assertEquals("1.0 KB", formatFileSizeBytes(1024L))
        assertEquals("1024.0 KB", formatFileSizeBytes(1_048_575L))
        assertEquals("1.0 MB", formatFileSizeBytes(1_048_576L))
    }

    @Test
    fun attachmentValidationNormalizesMimeAndRejectsTruncatedMagicBytes() {
        assertEquals("image/jpeg", normalizeAttachmentMimeType("  IMAGE/JPEG ; charset=utf-8 "))
        assertEquals("", normalizeAttachmentMimeType(null))
        assertEquals(listOf("application/pdf"), allowedMimeTypesFor(AttachmentType.PLAN_PDF))
        assertEquals(
            listOf("image/jpeg", "image/png", "image/webp"),
            allowedMimeTypesFor(AttachmentType.SITE_PHOTO)
        )

        val truncatedPdf = AttachmentUploadPayload("plan.pdf", "application/pdf", byteArrayOf(0x25, 0x50, 0x44, 0x46))
        assertEquals(
            AttachmentValidationFailure.INVALID_FILE_SIGNATURE,
            validateAttachmentPayload(AttachmentType.PLAN_PDF, truncatedPdf)
        )

        val truncatedPng = AttachmentUploadPayload(
            "photo.png",
            "image/png",
            byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A)
        )
        assertEquals(
            AttachmentValidationFailure.INVALID_FILE_SIGNATURE,
            validateAttachmentPayload(AttachmentType.SITE_PHOTO, truncatedPng)
        )

        val truncatedWebp = AttachmentUploadPayload(
            "photo.webp",
            "image/webp",
            byteArrayOf(0x52, 0x49, 0x46, 0x46, 0, 0, 0, 0, 0x57, 0x45, 0x42)
        )
        assertEquals(
            AttachmentValidationFailure.INVALID_FILE_SIGNATURE,
            validateAttachmentPayload(AttachmentType.STAGE_PHOTO, truncatedWebp)
        )
    }

    @Test
    fun projectFormValidatorEnforcesAllRequiredFieldsDatesAndToolLimits() {
        assertEquals(
            Res.string.edit_project_validation_title,
            assertIs<UiText.StringResourceText>(
                validateProjectForm("", "addr", "desc", "sup", null, null)
            ).resource
        )
        assertEquals(
            Res.string.edit_project_validation_address,
            assertIs<UiText.StringResourceText>(
                validateProjectForm("t", "", "desc", "sup", null, null)
            ).resource
        )
        assertEquals(
            Res.string.edit_project_validation_description,
            assertIs<UiText.StringResourceText>(
                validateProjectForm("t", "a", "", "sup", null, null)
            ).resource
        )
        assertEquals(
            Res.string.edit_project_validation_supervisor,
            assertIs<UiText.StringResourceText>(
                validateProjectForm("t", "a", "d", "", null, null)
            ).resource
        )
        assertEquals(
            Res.string.edit_project_validation_start_date,
            assertIs<UiText.StringResourceText>(
                validateProjectForm("t", "a", "d", "sup", "bad", null)
            ).resource
        )
        assertEquals(
            Res.string.edit_project_validation_end_date,
            assertIs<UiText.StringResourceText>(
                validateProjectForm("t", "a", "d", "sup", null, "bad")
            ).resource
        )
        assertEquals(
            Res.string.edit_project_validation_date_order,
            assertIs<UiText.StringResourceText>(
                validateProjectForm("t", "a", "d", "sup", "2027-02-10", "2027-02-01")
            ).resource
        )
        assertEquals(
            Res.string.create_project_validation_tools_max_count,
            assertIs<UiText.StringResourceText>(
                validateProjectForm("t", "a", "d", "sup", null, null, List(101) { "tool" })
            ).resource
        )
        assertEquals(
            Res.string.create_project_validation_tool_max_length,
            assertIs<UiText.StringResourceText>(
                validateProjectForm("t", "a", "d", "sup", null, null, listOf("x".repeat(201)))
            ).resource
        )
        assertNull(
            validateProjectForm("t", "a", "d", "sup", "2027-02-01", "2027-02-10", listOf("Poziomica"))
        )
    }
}

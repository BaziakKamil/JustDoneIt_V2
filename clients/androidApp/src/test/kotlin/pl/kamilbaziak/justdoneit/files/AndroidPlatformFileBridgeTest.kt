/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.files

import android.content.ContextWrapper
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import pl.kamilbaziak.justdoneit.model.DownloadedAttachment
import pl.kamilbaziak.justdoneit.ui.platform.AttachmentOpenFailureReason
import pl.kamilbaziak.justdoneit.ui.platform.AttachmentOpenResult

class AndroidPlatformFileBridgeTest {

    private lateinit var tempCacheRoot: File

    @BeforeTest
    fun setUp() {
        tempCacheRoot = Files.createTempDirectory("jdi-file-bridge-test").toFile()
    }

    @AfterTest
    fun tearDown() {
        tempCacheRoot.deleteRecursively()
    }

    @Test
    fun buildSafeCachedFileNameStripsTraversalAndNormalizesExtension() {
        val safeName = AndroidPlatformFileBridge.buildSafeCachedFileName(
            attachmentId = "../../etc/passwd",
            rawDisplayName = "..\\..\\plan rzut.exe",
            extension = "pdf"
        )
        assertFalse(safeName.contains('/'))
        assertFalse(safeName.contains('\\'))
        assertFalse(safeName.contains(".."))
        assertTrue(safeName.endsWith(".pdf"))
    }

    @Test
    fun openDownloadedAttachmentRejectsDisallowedMimeType() = runTest {
        val bridge = AndroidPlatformFileBridge(
            context = ContextWrapper(null),
            fileOpener = { _, _ -> AttachmentOpenResult.Opened },
            cacheRootProvider = { tempCacheRoot }
        )

        val result = bridge.openDownloadedAttachment(
            attachmentId = "att-1",
            downloadedAttachment = DownloadedAttachment("evil.html", "text/html", byteArrayOf(1, 2, 3)),
            fallbackFileName = "evil.html",
            fallbackMimeType = "text/html"
        )

        val failure = assertIs<AttachmentOpenResult.Failed>(result)
        assertEquals(AttachmentOpenFailureReason.UNSUPPORTED_MIME_TYPE, failure.reason)
        assertFalse(File(tempCacheRoot, AndroidPlatformFileBridge.ATTACHMENTS_DIR_NAME).exists())
    }

    @Test
    fun openDownloadedAttachmentWritesInsideAttachmentsDirAndClearsOnSessionClear() = runTest {
        var openedFile: File? = null
        var openedMime: String? = null
        val bridge = AndroidPlatformFileBridge(
            context = ContextWrapper(null),
            fileOpener = { file, mime ->
                openedFile = file
                openedMime = mime
                AttachmentOpenResult.Opened
            },
            cacheRootProvider = { tempCacheRoot }
        )

        val result = bridge.openDownloadedAttachment(
            attachmentId = "att-pdf-1",
            downloadedAttachment = DownloadedAttachment(
                fileName = "../rzut_parter.pdf",
                mimeType = "application/pdf",
                bytes = byteArrayOf(0x25, 0x50, 0x44, 0x46, 0x2D)
            ),
            fallbackFileName = "plan.pdf",
            fallbackMimeType = "application/pdf"
        )

        assertIs<AttachmentOpenResult.Opened>(result)
        assertEquals("application/pdf", openedMime)
        val expectedDir = File(tempCacheRoot, AndroidPlatformFileBridge.ATTACHMENTS_DIR_NAME).canonicalFile
        val file = requireNotNull(openedFile)
        assertTrue(file.canonicalFile.path.startsWith(expectedDir.path + File.separator))
        assertTrue(file.exists())

        bridge.clearCachedAttachments()
        assertFalse(expectedDir.exists())
    }

    @Test
    fun initClearsStaleAttachmentsDirectoryFromPriorProcess() {
        val staleDir = File(tempCacheRoot, AndroidPlatformFileBridge.ATTACHMENTS_DIR_NAME)
        staleDir.mkdirs()
        val staleFile = File(staleDir, "leftover.pdf").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        assertTrue(staleFile.exists())

        AndroidPlatformFileBridge(
            context = ContextWrapper(null),
            fileOpener = { _, _ -> AttachmentOpenResult.Opened },
            cacheRootProvider = { tempCacheRoot }
        )

        assertFalse(staleDir.exists())
        assertFalse(staleFile.exists())
    }
}

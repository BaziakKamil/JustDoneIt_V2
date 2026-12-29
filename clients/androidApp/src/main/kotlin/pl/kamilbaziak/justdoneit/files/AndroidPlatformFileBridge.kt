/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.files

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import pl.kamilbaziak.justdoneit.model.DownloadedAttachment
import pl.kamilbaziak.justdoneit.ui.platform.ALL_ALLOWED_ATTACHMENT_MIME_TYPES
import pl.kamilbaziak.justdoneit.ui.platform.AttachmentOpenFailureReason
import pl.kamilbaziak.justdoneit.ui.platform.AttachmentOpenResult
import pl.kamilbaziak.justdoneit.ui.platform.PlatformFileBridge
import pl.kamilbaziak.justdoneit.ui.platform.normalizeAttachmentMimeType

class AndroidPlatformFileBridge(
    private val context: Context,
    private val fileOpener: (File, String) -> AttachmentOpenResult = { file, mimeType ->
        openWithFileProvider(context, file, mimeType)
    },
    private val cacheRootProvider: () -> File = { context.cacheDir }
) : PlatformFileBridge {

    override val isFilePickerSupported: Boolean = true

    private val dirLock = Any()
    private val cleanupEpoch = AtomicLong(0L)
    private val cleanupExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "jdi-attachments-cleanup").apply { isDaemon = true }
    }

    init {
        clearCachedAttachments()
    }

    override suspend fun openDownloadedAttachment(
        attachmentId: String,
        downloadedAttachment: DownloadedAttachment,
        fallbackFileName: String,
        fallbackMimeType: String
    ): AttachmentOpenResult {
        val rawMime = downloadedAttachment.mimeType ?: fallbackMimeType
        val mimeType = normalizeAttachmentMimeType(rawMime)
        val extension = ALLOWED_MIME_EXTENSIONS[mimeType]
            ?: return AttachmentOpenResult.Failed(AttachmentOpenFailureReason.UNSUPPORTED_MIME_TYPE)

        val startEpoch = cleanupEpoch.get()
        val targetFile = try {
            withContext(Dispatchers.IO) {
                synchronized(dirLock) {
                    if (cleanupEpoch.get() != startEpoch) return@withContext null
                    val attachmentsDir = File(cacheRootProvider(), ATTACHMENTS_DIR_NAME)
                    if (!attachmentsDir.exists() && !attachmentsDir.mkdirs()) {
                        return@withContext null
                    }
                    val fileName = buildSafeCachedFileName(
                        attachmentId = attachmentId,
                        rawDisplayName = downloadedAttachment.fileName ?: fallbackFileName,
                        extension = extension
                    )
                    val resolvedDir = attachmentsDir.canonicalFile
                    val resolvedFile = File(resolvedDir, fileName).canonicalFile
                    if (!resolvedFile.path.startsWith(resolvedDir.path + File.separator)) {
                        return@withContext null
                    }
                    resolvedFile.writeBytes(downloadedAttachment.bytes)
                    resolvedFile
                }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            return AttachmentOpenResult.Failed(AttachmentOpenFailureReason.IO_ERROR)
        } ?: return AttachmentOpenResult.Failed(AttachmentOpenFailureReason.IO_ERROR)

        currentCoroutineContext().ensureActive()
        val isStillValid = synchronized(dirLock) {
            if (cleanupEpoch.get() != startEpoch || !targetFile.exists()) {
                try {
                    targetFile.delete()
                } catch (_: Exception) {
                    // Best-effort cleanup of invalidated temp file.
                }
                false
            } else {
                true
            }
        }
        if (!isStillValid) {
            return AttachmentOpenResult.Failed(AttachmentOpenFailureReason.IO_ERROR)
        }

        return try {
            fileOpener(targetFile, mimeType)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: ActivityNotFoundException) {
            AttachmentOpenResult.Failed(AttachmentOpenFailureReason.NO_VIEWER_APP)
        } catch (_: Exception) {
            AttachmentOpenResult.Failed(AttachmentOpenFailureReason.IO_ERROR)
        }
    }

    override fun clearCachedAttachments() {
        val cacheRoot = cacheRootProvider()
        synchronized(dirLock) {
            cleanupEpoch.incrementAndGet()
            val activeDir = File(cacheRoot, ATTACHMENTS_DIR_NAME)
            if (activeDir.exists()) {
                val tombstoneDir = File(cacheRoot, "$CLEANUP_DIR_PREFIX${System.nanoTime()}")
                if (!activeDir.renameTo(tombstoneDir)) {
                    cleanupExecutor.execute {
                        try {
                            activeDir.deleteRecursively()
                        } catch (_: Exception) {
                            // Best-effort fallback cleanup.
                        }
                    }
                }
            }
        }
        scheduleStaleCleanup(cacheRoot)
    }

    private fun scheduleStaleCleanup(cacheRoot: File) {
        cleanupExecutor.execute {
            try {
                cacheRoot.listFiles()
                    ?.filter { it.isDirectory && it.name.startsWith(CLEANUP_DIR_PREFIX) }
                    ?.forEach { it.deleteRecursively() }
            } catch (_: Exception) {
                // Best-effort cleanup of stale tombstone directories.
            }
        }
    }

    internal companion object {
        const val ATTACHMENTS_DIR_NAME = "attachments"
        const val CLEANUP_DIR_PREFIX = "attachments_cleanup_"
        private const val MAX_FILE_NAME_LENGTH = 80
        private val SAFE_ID_REGEX = Regex("[^A-Za-z0-9_-]")
        private val ALLOWED_MIME_EXTENSIONS: Map<String, String> = mapOf(
            "application/pdf" to "pdf",
            "image/jpeg" to "jpg",
            "image/png" to "png",
            "image/webp" to "webp"
        ).also { map ->
            check(map.keys == ALL_ALLOWED_ATTACHMENT_MIME_TYPES) {
                "Android MIME extension map must match shared allowlist"
            }
        }

        fun buildSafeCachedFileName(
            attachmentId: String,
            rawDisplayName: String,
            extension: String
        ): String {
            val safeId = attachmentId
                .replace(SAFE_ID_REGEX, "_")
                .trim('_')
                .take(36)
                .ifEmpty { "file" }

            val baseWithoutExt = rawDisplayName
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .substringBeforeLast('.', missingDelimiterValue = rawDisplayName)
                .replace(SAFE_ID_REGEX, "_")
                .trim('_', '.')
                .take(MAX_FILE_NAME_LENGTH - safeId.length - extension.length - 2)
                .ifEmpty { "attachment" }

            return "${safeId}_${baseWithoutExt}.$extension"
        }

        private fun openWithFileProvider(
            context: Context,
            file: File,
            mimeType: String
        ): AttachmentOpenResult {
            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, file)
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                clipData = ClipData.newRawUri("attachment", contentUri)
            }
            return try {
                context.startActivity(viewIntent)
                AttachmentOpenResult.Opened
            } catch (_: ActivityNotFoundException) {
                AttachmentOpenResult.Failed(AttachmentOpenFailureReason.NO_VIEWER_APP)
            }
        }
    }
}

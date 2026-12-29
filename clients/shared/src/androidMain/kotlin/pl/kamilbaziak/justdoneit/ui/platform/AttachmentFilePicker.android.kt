/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.platform

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import java.io.ByteArrayOutputStream
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.kamilbaziak.justdoneit.model.AttachmentUploadPayload

private const val PICKER_BUFFER_SIZE_BYTES = 16 * 1024
private const val DEFAULT_PICKED_FILE_NAME = "attachment"
private const val DEFAULT_OCTET_STREAM = "application/octet-stream"

@Composable
actual fun rememberAttachmentFilePicker(
    maxBytes: Long,
    onResult: (AttachmentPickResult) -> Unit
): AttachmentPickerLauncher {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val currentOnResult by rememberUpdatedState(onResult)

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) {
            currentOnResult(AttachmentPickResult.Cancelled)
            return@rememberLauncherForActivityResult
        }
        coroutineScope.launch {
            val result = withContext(Dispatchers.IO) {
                readDocumentSafely(
                    contentResolver = context.contentResolver,
                    uri = uri,
                    maxBytes = maxBytes
                )
            }
            currentOnResult(result)
        }
    }

    return remember(launcher) {
        object : AttachmentPickerLauncher {
            override fun launch(mimeTypes: List<String>) {
                val safeTypes = if (mimeTypes.isEmpty()) {
                    arrayOf("*/*")
                } else {
                    mimeTypes.toTypedArray()
                }
                launcher.launch(safeTypes)
            }
        }
    }
}

private fun readDocumentSafely(
    contentResolver: ContentResolver,
    uri: Uri,
    maxBytes: Long
): AttachmentPickResult = try {
    var displayName: String? = null
    var reportedSize: Long? = null
    contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
        null,
        null,
        null
    )?.use { cursor ->
        if (cursor.moveToFirst()) {
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                displayName = cursor.getString(nameIndex)
            }
            val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                reportedSize = cursor.getLong(sizeIndex)
            }
        }
    }

    if (reportedSize != null && reportedSize > maxBytes) {
        return AttachmentPickResult.Failed(AttachmentPickFailureReason.FILE_TOO_LARGE)
    }

    val inputStream = contentResolver.openInputStream(uri)
        ?: return AttachmentPickResult.Failed(AttachmentPickFailureReason.READ_FAILED)

    val outputStream = ByteArrayOutputStream()
    val buffer = ByteArray(PICKER_BUFFER_SIZE_BYTES)
    var totalRead = 0L

    inputStream.use { stream ->
        while (true) {
            val readCount = stream.read(buffer)
            if (readCount <= 0) break
            totalRead += readCount
            if (totalRead > maxBytes) {
                return AttachmentPickResult.Failed(AttachmentPickFailureReason.FILE_TOO_LARGE)
            }
            outputStream.write(buffer, 0, readCount)
        }
    }

    val bytes = outputStream.toByteArray()
    if (bytes.isEmpty()) {
        return AttachmentPickResult.Failed(AttachmentPickFailureReason.EMPTY_FILE)
    }

    val safeName = sanitizePickedFileName(displayName)
    val rawMime = contentResolver.getType(uri) ?: guessMimeFromFileName(safeName)
    val normalizedMime = normalizeAttachmentMimeType(rawMime).ifBlank { DEFAULT_OCTET_STREAM }

    AttachmentPickResult.Selected(
        AttachmentUploadPayload(
            fileName = safeName,
            mimeType = normalizedMime,
            bytes = bytes
        )
    )
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (_: Throwable) {
    AttachmentPickResult.Failed(AttachmentPickFailureReason.READ_FAILED)
}

private fun sanitizePickedFileName(rawName: String?): String =
    rawName
        ?.substringAfterLast('/')
        ?.substringAfterLast('\\')
        ?.filterNot { it.isISOControl() || it == '"' || it == '\\' || it == '/' }
        ?.trim()
        ?.takeIf { it.isNotEmpty() && it != "." && it != ".." }
        ?: DEFAULT_PICKED_FILE_NAME

private fun guessMimeFromFileName(fileName: String): String =
    when (fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase()) {
        "pdf" -> "application/pdf"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        else -> DEFAULT_OCTET_STREAM
    }

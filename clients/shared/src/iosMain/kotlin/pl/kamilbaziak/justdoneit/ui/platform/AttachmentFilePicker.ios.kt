/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

@Composable
actual fun rememberAttachmentFilePicker(
    maxBytes: Long,
    onResult: (AttachmentPickResult) -> Unit
): AttachmentPickerLauncher {
    val currentOnResult by rememberUpdatedState(onResult)
    return remember {
        object : AttachmentPickerLauncher {
            override fun launch(mimeTypes: List<String>) {
                currentOnResult(
                    AttachmentPickResult.Failed(AttachmentPickFailureReason.UNSUPPORTED_PLATFORM)
                )
            }
        }
    }
}

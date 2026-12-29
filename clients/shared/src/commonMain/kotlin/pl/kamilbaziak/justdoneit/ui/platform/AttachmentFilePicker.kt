/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.platform

import androidx.compose.runtime.Composable

interface AttachmentPickerLauncher {
    fun launch(mimeTypes: List<String>)
}

@Composable
expect fun rememberAttachmentFilePicker(
    maxBytes: Long,
    onResult: (AttachmentPickResult) -> Unit
): AttachmentPickerLauncher

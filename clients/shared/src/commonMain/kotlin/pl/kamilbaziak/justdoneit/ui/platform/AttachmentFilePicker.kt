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

package pl.kamilbaziak.justdoneit.ui.platform

import pl.kamilbaziak.justdoneit.model.DownloadedAttachment

interface PlatformFileBridge {
    val isFilePickerSupported: Boolean

    suspend fun openDownloadedAttachment(
        attachmentId: String,
        downloadedAttachment: DownloadedAttachment,
        fallbackFileName: String,
        fallbackMimeType: String
    ): AttachmentOpenResult

    fun clearCachedAttachments()
}

object UnsupportedPlatformFileBridge : PlatformFileBridge {
    override val isFilePickerSupported: Boolean = false

    override suspend fun openDownloadedAttachment(
        attachmentId: String,
        downloadedAttachment: DownloadedAttachment,
        fallbackFileName: String,
        fallbackMimeType: String
    ): AttachmentOpenResult =
        AttachmentOpenResult.Failed(AttachmentOpenFailureReason.UNSUPPORTED_PLATFORM)

    override fun clearCachedAttachments() = Unit
}

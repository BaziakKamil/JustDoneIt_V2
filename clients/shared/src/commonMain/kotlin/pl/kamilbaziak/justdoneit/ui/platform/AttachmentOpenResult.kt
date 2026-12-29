/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.platform

enum class AttachmentOpenFailureReason {
    NO_VIEWER_APP,
    UNSUPPORTED_MIME_TYPE,
    UNSUPPORTED_PLATFORM,
    IO_ERROR
}

sealed interface AttachmentOpenResult {
    data object Opened : AttachmentOpenResult
    data class Failed(val reason: AttachmentOpenFailureReason) : AttachmentOpenResult
}

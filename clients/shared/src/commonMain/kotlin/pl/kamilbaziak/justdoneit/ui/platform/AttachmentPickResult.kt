/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.platform

import pl.kamilbaziak.justdoneit.model.AttachmentUploadPayload

enum class AttachmentPickFailureReason {
    FILE_TOO_LARGE,
    EMPTY_FILE,
    READ_FAILED,
    UNSUPPORTED_PLATFORM
}

sealed interface AttachmentPickResult {
    data class Selected(val payload: AttachmentUploadPayload) : AttachmentPickResult
    data object Cancelled : AttachmentPickResult
    data class Failed(val reason: AttachmentPickFailureReason) : AttachmentPickResult
}

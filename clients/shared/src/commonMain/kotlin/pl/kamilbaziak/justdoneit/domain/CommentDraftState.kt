/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.domain

import pl.kamilbaziak.justdoneit.network.ApiError

data class CommentDraftState(
    val content: String = "",
    val pendingIdempotencyKey: String? = null,
    val isSubmitting: Boolean = false,
    val error: ApiError? = null
) {
    val canRetry: Boolean
        get() = error != null && content.isNotBlank() && !isSubmitting
}

/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.domain

import pl.kamilbaziak.justdoneit.network.ApiError

data class MaterialRequestDraftState(
    val itemName: String = "",
    val quantityNote: String = "",
    val stageId: String? = null,
    val pendingIdempotencyKey: String? = null,
    val isSubmitting: Boolean = false,
    val error: ApiError? = null
) {
    val canRetry: Boolean
        get() = error != null && itemName.isNotBlank() && !isSubmitting
}

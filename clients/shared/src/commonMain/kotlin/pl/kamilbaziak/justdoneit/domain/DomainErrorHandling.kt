/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.domain

import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiErrorCodes

internal const val HTTP_FORBIDDEN = 403
internal const val HTTP_CONFLICT = 409

internal fun ApiError.handleGlobalSessionSignal(
    requestGeneration: Long,
    onPasswordChangeRequired: (Long) -> Unit
) {
    if (this is ApiError.Http &&
        statusCode == HTTP_FORBIDDEN &&
        code == ApiErrorCodes.PASSWORD_CHANGE_REQUIRED
    ) {
        onPasswordChangeRequired(requestGeneration)
    }
}

/**
 * Returns `true` when the failure may have happened transiently (network loss, timeout,
 * truncated response deserialization after `201 Created`, rate limit, or 5xx) and the client
 * should preserve the pending `Idempotency-Key` for safe retry without creating duplicates.
 */
internal fun ApiError.shouldPreserveIdempotencyKey(): Boolean = when (this) {
    is ApiError.Network,
    is ApiError.Serialization,
    is ApiError.Unexpected -> true
    is ApiError.Http -> when {
        code == ApiErrorCodes.IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_PAYLOAD -> false
        statusCode == 408 || statusCode == 429 || statusCode >= 500 -> true
        else -> false
    }
}

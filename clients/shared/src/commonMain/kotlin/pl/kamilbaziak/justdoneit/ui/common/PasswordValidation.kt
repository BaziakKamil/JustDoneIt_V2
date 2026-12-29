/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.common

object PasswordPolicyLimits {
    const val MIN_LENGTH = 10
    const val MAX_UTF8_BYTES = 72
    const val RESET_CODE_LENGTH = 8
}

fun evaluatePassword(
    newPassword: String,
    confirmation: String,
    currentPassword: String? = null
): PasswordChecklistState {
    val nonBlank = newPassword.isNotBlank()
    val byteCount = newPassword.encodeToByteArray().size
    val differs = currentPassword?.let { current ->
        nonBlank && newPassword != current
    }
    return PasswordChecklistState(
        hasMinLength = nonBlank && newPassword.length >= PasswordPolicyLimits.MIN_LENGTH,
        withinMaxUtf8Bytes = nonBlank && byteCount <= PasswordPolicyLimits.MAX_UTF8_BYTES,
        differsFromCurrent = differs,
        matchesConfirmation = nonBlank && newPassword == confirmation
    )
}

/**
 * Normalizes a reset code strictly to ASCII uppercase alphanumeric characters (`0-9`, `A-Z`)
 * without locale-dependent or Unicode case-folding surprises (e.g. `ß -> SS`), truncated to
 * the 8-character Base31 code length.
 */
fun normalizeResetCodeInput(raw: String): String = buildString(PasswordPolicyLimits.RESET_CODE_LENGTH) {
    for (character in raw) {
        val upper = if (character in 'a'..'z') character - ('a' - 'A') else character
        if (upper in 'A'..'Z' || upper in '0'..'9') {
            append(upper)
            if (length == PasswordPolicyLimits.RESET_CODE_LENGTH) break
        }
    }
}

/**
 * Formats an 8-character reset code visually as `XXXX-XXXX` while preserving partial typing.
 */
fun formatResetCodeDisplay(normalized: String): String {
    val clean = normalizeResetCodeInput(normalized)
    return if (clean.length > 4) {
        "${clean.substring(0, 4)}-${clean.substring(4)}"
    } else {
        clean
    }
}

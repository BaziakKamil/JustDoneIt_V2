/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.common

import androidx.compose.runtime.Immutable

@Immutable
data class PasswordChecklistState(
    val hasMinLength: Boolean,
    val withinMaxUtf8Bytes: Boolean,
    val differsFromCurrent: Boolean?,
    val matchesConfirmation: Boolean
) {
    val isValid: Boolean
        get() = hasMinLength &&
            withinMaxUtf8Bytes &&
            (differsFromCurrent ?: true) &&
            matchesConfirmation
}

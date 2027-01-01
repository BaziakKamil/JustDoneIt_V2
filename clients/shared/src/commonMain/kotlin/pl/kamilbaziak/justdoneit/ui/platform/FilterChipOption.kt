/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.platform

data class FilterChipOption<T>(
    val value: T,
    val label: String,
    val testTag: String? = null
)

/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.viewmodel

import pl.kamilbaziak.justdoneit.ui.common.UiText
import pl.kamilbaziak.justdoneit.ui.platform.SnackbarTone

data class UiSnackbarEvent(
    val message: UiText,
    val tone: SnackbarTone
)

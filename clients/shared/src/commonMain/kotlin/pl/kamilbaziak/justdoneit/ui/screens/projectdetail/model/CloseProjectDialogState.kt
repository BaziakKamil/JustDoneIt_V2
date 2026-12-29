/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.screens.projectdetail.model

import pl.kamilbaziak.justdoneit.ui.common.UiText

data class CloseProjectDialogState(
    val isVisible: Boolean = false,
    val closureReason: String = "",
    val validationError: UiText? = null,
    val submitError: UiText? = null,
    val isSubmitting: Boolean = false
)

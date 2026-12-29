/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.viewmodel

import androidx.compose.runtime.Immutable
import pl.kamilbaziak.justdoneit.ui.common.UiText

@Immutable
data class LoginUiState(
    val companySlug: String = "",
    val username: String = "",
    val password: String = "",
    val isPasswordVisible: Boolean = false,
    val isSubmitting: Boolean = false,
    val errorMessage: UiText? = null,
    val rateLimitRemainingSeconds: Long = 0L
) {
    val canSubmit: Boolean
        get() = !isSubmitting &&
            rateLimitRemainingSeconds <= 0L &&
            companySlug.isNotBlank() &&
            username.isNotBlank() &&
            password.isNotEmpty()

    override fun toString(): String =
        "LoginUiState(companySlug=***, username=***, password=***, isSubmitting=$isSubmitting, rateLimitRemainingSeconds=$rateLimitRemainingSeconds)"
}

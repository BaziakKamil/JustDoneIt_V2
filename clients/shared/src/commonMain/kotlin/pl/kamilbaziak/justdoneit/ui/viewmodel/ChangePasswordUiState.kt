/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.viewmodel

import androidx.compose.runtime.Immutable
import pl.kamilbaziak.justdoneit.ui.common.PasswordChecklistState
import pl.kamilbaziak.justdoneit.ui.common.UiText
import pl.kamilbaziak.justdoneit.ui.common.evaluatePassword

@Immutable
data class ChangePasswordUiState(
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val isCurrentPasswordVisible: Boolean = false,
    val isNewPasswordVisible: Boolean = false,
    val isConfirmPasswordVisible: Boolean = false,
    val isSubmitting: Boolean = false,
    val errorMessage: UiText? = null,
    val succeeded: Boolean = false
) {
    val checklist: PasswordChecklistState
        get() = evaluatePassword(
            newPassword = newPassword,
            confirmation = confirmPassword,
            currentPassword = currentPassword
        )

    val canSubmit: Boolean
        get() = !isSubmitting && currentPassword.isNotBlank() && checklist.isValid

    override fun toString(): String =
        "ChangePasswordUiState(currentPassword=***, newPassword=***, confirmPassword=***, " +
            "isSubmitting=$isSubmitting, succeeded=$succeeded)"
}

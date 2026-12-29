/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.viewmodel

import androidx.compose.runtime.Immutable
import pl.kamilbaziak.justdoneit.ui.common.PasswordChecklistState
import pl.kamilbaziak.justdoneit.ui.common.PasswordPolicyLimits
import pl.kamilbaziak.justdoneit.ui.common.UiText
import pl.kamilbaziak.justdoneit.ui.common.evaluatePassword
import pl.kamilbaziak.justdoneit.ui.common.normalizeResetCodeInput

@Immutable
data class PasswordRecoveryUiState(
    val companySlug: String = "",
    val identifier: String = "",
    val isRequestingCode: Boolean = false,
    val requestSubmitted: Boolean = false,
    val requestConfirmationMessage: UiText? = null,
    val requestError: UiText? = null,
    val resetCode: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val isNewPasswordVisible: Boolean = false,
    val isConfirmPasswordVisible: Boolean = false,
    val isConfirmingReset: Boolean = false,
    val confirmError: UiText? = null,
    val resetCompleted: Boolean = false
) {
    val checklist: PasswordChecklistState
        get() = evaluatePassword(newPassword = newPassword, confirmation = confirmPassword)

    val canRequestCode: Boolean
        get() = !isRequestingCode && companySlug.isNotBlank() && identifier.isNotBlank()

    val canConfirmReset: Boolean
        get() = !isConfirmingReset &&
            companySlug.isNotBlank() &&
            identifier.isNotBlank() &&
            normalizeResetCodeInput(resetCode).length == PasswordPolicyLimits.RESET_CODE_LENGTH &&
            checklist.isValid

    override fun toString(): String =
        "PasswordRecoveryUiState(companySlug=***, identifier=***, resetCode=***, newPassword=***, confirmPassword=***, " +
            "requestSubmitted=$requestSubmitted, isRequestingCode=$isRequestingCode, " +
            "isConfirmingReset=$isConfirmingReset, resetCompleted=$resetCompleted)"
}

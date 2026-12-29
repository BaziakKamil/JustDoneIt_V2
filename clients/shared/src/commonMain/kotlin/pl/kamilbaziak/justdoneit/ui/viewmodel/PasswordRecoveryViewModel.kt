/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.confirm_reset_validation_code
import justdoneit.shared.generated.resources.confirm_reset_validation_identifier
import justdoneit.shared.generated.resources.confirm_reset_validation_password
import justdoneit.shared.generated.resources.forgot_password_default_confirmation
import justdoneit.shared.generated.resources.forgot_password_validation_identifier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.kamilbaziak.justdoneit.auth.SessionManager
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.ui.common.ErrorContext
import pl.kamilbaziak.justdoneit.ui.common.PasswordPolicyLimits
import pl.kamilbaziak.justdoneit.ui.common.UiText
import pl.kamilbaziak.justdoneit.ui.common.formatResetCodeDisplay
import pl.kamilbaziak.justdoneit.ui.common.normalizeResetCodeInput
import pl.kamilbaziak.justdoneit.ui.common.toUiText

class PasswordRecoveryViewModel(
    private val sessionManager: SessionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(PasswordRecoveryUiState())
    val uiState: StateFlow<PasswordRecoveryUiState> = _uiState.asStateFlow()

    fun onIdentifierChanged(value: String) {
        _uiState.update {
            it.copy(
                identifier = value,
                requestError = null,
                confirmError = null
            )
        }
    }

    fun onResetCodeChanged(value: String) {
        _uiState.update {
            it.copy(
                resetCode = formatResetCodeDisplay(value),
                confirmError = null
            )
        }
    }

    fun onNewPasswordChanged(value: String) {
        _uiState.update { it.copy(newPassword = value, confirmError = null) }
    }

    fun onConfirmPasswordChanged(value: String) {
        _uiState.update { it.copy(confirmPassword = value, confirmError = null) }
    }

    fun toggleNewPasswordVisibility() {
        _uiState.update { it.copy(isNewPasswordVisible = !it.isNewPasswordVisible) }
    }

    fun toggleConfirmPasswordVisibility() {
        _uiState.update { it.copy(isConfirmPasswordVisible = !it.isConfirmPasswordVisible) }
    }

    fun submitForgotPassword() {
        val snapshot = _uiState.value
        val identifier = snapshot.identifier.trim()
        if (snapshot.isRequestingCode) return
        if (identifier.isEmpty()) {
            _uiState.update {
                it.copy(
                    requestError = UiText.StringResourceText(Res.string.forgot_password_validation_identifier)
                )
            }
            return
        }

        var acquired = false
        _uiState.update { state ->
            if (state.isRequestingCode) {
                state
            } else {
                acquired = true
                state.copy(isRequestingCode = true, requestError = null)
            }
        }
        if (!acquired) return

        viewModelScope.launch {
            try {
                when (val result = sessionManager.forgotPassword(identifier)) {
                    is ApiResult.Success -> {
                        val serverMessage = result.data.message.takeIf { it.isNotBlank() }
                        val confirmation = if (serverMessage != null) {
                            UiText.DynamicText(serverMessage)
                        } else {
                            UiText.StringResourceText(Res.string.forgot_password_default_confirmation)
                        }
                        _uiState.update {
                            it.copy(
                                isRequestingCode = false,
                                requestSubmitted = true,
                                requestConfirmationMessage = confirmation,
                                requestError = null
                            )
                        }
                    }
                    is ApiResult.Failure -> {
                        _uiState.update {
                            it.copy(
                                isRequestingCode = false,
                                requestError = result.error.toUiText(ErrorContext.FORGOT_PASSWORD)
                            )
                        }
                    }
                }
            } finally {
                _uiState.update { state ->
                    if (state.isRequestingCode) state.copy(isRequestingCode = false) else state
                }
            }
        }
    }

    fun submitConfirmReset() {
        val current = _uiState.value
        val identifier = current.identifier.trim()
        val formattedCode = formatResetCodeDisplay(current.resetCode)
        if (current.isConfirmingReset) return
        if (identifier.isEmpty()) {
            _uiState.update {
                it.copy(
                    confirmError = UiText.StringResourceText(Res.string.confirm_reset_validation_identifier)
                )
            }
            return
        }
        if (normalizeResetCodeInput(formattedCode).length != PasswordPolicyLimits.RESET_CODE_LENGTH) {
            _uiState.update {
                it.copy(
                    confirmError = UiText.StringResourceText(Res.string.confirm_reset_validation_code)
                )
            }
            return
        }
        if (!current.checklist.isValid) {
            _uiState.update {
                it.copy(
                    confirmError = UiText.StringResourceText(Res.string.confirm_reset_validation_password)
                )
            }
            return
        }

        // Guard synchronously before launch so double-tap doesn't burn 2 of 5 reset-code attempts.
        var acquired = false
        _uiState.update { state ->
            if (state.isConfirmingReset) {
                state
            } else {
                acquired = true
                state.copy(isConfirmingReset = true, confirmError = null)
            }
        }
        if (!acquired) return

        viewModelScope.launch {
            try {
                when (
                    val result = sessionManager.confirmPasswordReset(
                        identifier = identifier,
                        code = formattedCode,
                        newPassword = current.newPassword
                    )
                ) {
                    is ApiResult.Success -> {
                        _uiState.value = PasswordRecoveryUiState(resetCompleted = true)
                    }
                    is ApiResult.Failure -> {
                        _uiState.update {
                            it.copy(
                                isConfirmingReset = false,
                                confirmError = result.error.toUiText(ErrorContext.CONFIRM_RESET)
                            )
                        }
                    }
                }
            } finally {
                _uiState.update { state ->
                    if (state.isConfirmingReset) state.copy(isConfirmingReset = false) else state
                }
            }
        }
    }

    fun consumeResetCompleted() {
        _uiState.update { it.copy(resetCompleted = false) }
    }

    fun clear() {
        _uiState.value = PasswordRecoveryUiState()
    }
}

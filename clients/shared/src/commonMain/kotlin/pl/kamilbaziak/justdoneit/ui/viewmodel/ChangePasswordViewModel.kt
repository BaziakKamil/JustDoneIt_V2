/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.change_password_validation_current_empty
import justdoneit.shared.generated.resources.change_password_validation_new_invalid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.kamilbaziak.justdoneit.auth.SessionManager
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.ui.common.ErrorContext
import pl.kamilbaziak.justdoneit.ui.common.UiText
import pl.kamilbaziak.justdoneit.ui.common.toUiText

class ChangePasswordViewModel(
    private val sessionManager: SessionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChangePasswordUiState())
    val uiState: StateFlow<ChangePasswordUiState> = _uiState.asStateFlow()

    fun onCurrentPasswordChanged(value: String) {
        _uiState.update { it.copy(currentPassword = value, errorMessage = null) }
    }

    fun onNewPasswordChanged(value: String) {
        _uiState.update { it.copy(newPassword = value, errorMessage = null) }
    }

    fun onConfirmPasswordChanged(value: String) {
        _uiState.update { it.copy(confirmPassword = value, errorMessage = null) }
    }

    fun toggleCurrentPasswordVisibility() {
        _uiState.update { it.copy(isCurrentPasswordVisible = !it.isCurrentPasswordVisible) }
    }

    fun toggleNewPasswordVisibility() {
        _uiState.update { it.copy(isNewPasswordVisible = !it.isNewPasswordVisible) }
    }

    fun toggleConfirmPasswordVisibility() {
        _uiState.update { it.copy(isConfirmPasswordVisible = !it.isConfirmPasswordVisible) }
    }

    fun submit() {
        val current = _uiState.value
        if (current.isSubmitting) return
        if (current.currentPassword.isBlank()) {
            _uiState.update {
                it.copy(
                    errorMessage = UiText.StringResourceText(Res.string.change_password_validation_current_empty)
                )
            }
            return
        }
        if (!current.checklist.isValid) {
            _uiState.update {
                it.copy(
                    errorMessage = UiText.StringResourceText(Res.string.change_password_validation_new_invalid)
                )
            }
            return
        }

        var acquired = false
        _uiState.update { state ->
            if (state.isSubmitting) {
                state
            } else {
                acquired = true
                state.copy(isSubmitting = true, errorMessage = null)
            }
        }
        if (!acquired) return

        viewModelScope.launch {
            try {
                when (
                    val result = sessionManager.changePassword(
                        currentPassword = current.currentPassword,
                        newPassword = current.newPassword
                    )
                ) {
                    is ApiResult.Success -> {
                        _uiState.value = ChangePasswordUiState(succeeded = true)
                    }
                    is ApiResult.Failure -> {
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                errorMessage = result.error.toUiText(ErrorContext.CHANGE_PASSWORD)
                            )
                        }
                    }
                }
            } finally {
                _uiState.update { state ->
                    if (state.isSubmitting) state.copy(isSubmitting = false) else state
                }
            }
        }
    }

    fun consumeSucceeded() {
        _uiState.update { it.copy(succeeded = false) }
    }
}

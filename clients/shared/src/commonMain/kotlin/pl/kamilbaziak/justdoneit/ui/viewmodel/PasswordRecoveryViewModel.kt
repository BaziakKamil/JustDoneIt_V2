package pl.kamilbaziak.justdoneit.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.kamilbaziak.justdoneit.auth.SessionManager
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.ui.common.ErrorContext
import pl.kamilbaziak.justdoneit.ui.common.PasswordChecklistState
import pl.kamilbaziak.justdoneit.ui.common.PasswordPolicyLimits
import pl.kamilbaziak.justdoneit.ui.common.evaluatePassword
import pl.kamilbaziak.justdoneit.ui.common.formatResetCodeDisplay
import pl.kamilbaziak.justdoneit.ui.common.normalizeResetCodeInput
import pl.kamilbaziak.justdoneit.ui.common.toPolishMessage

@Immutable
data class PasswordRecoveryUiState(
    val identifier: String = "",
    val isRequestingCode: Boolean = false,
    val requestSubmitted: Boolean = false,
    val requestConfirmationMessage: String? = null,
    val requestError: String? = null,
    val resetCode: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val isNewPasswordVisible: Boolean = false,
    val isConfirmPasswordVisible: Boolean = false,
    val isConfirmingReset: Boolean = false,
    val confirmError: String? = null,
    val resetCompleted: Boolean = false
) {
    val checklist: PasswordChecklistState
        get() = evaluatePassword(newPassword = newPassword, confirmation = confirmPassword)

    val canRequestCode: Boolean
        get() = !isRequestingCode && identifier.trim().isNotEmpty()

    val canConfirmReset: Boolean
        get() = !isConfirmingReset &&
            identifier.trim().isNotEmpty() &&
            normalizeResetCodeInput(resetCode).length == PasswordPolicyLimits.RESET_CODE_LENGTH &&
            checklist.isValid

    override fun toString(): String =
        "PasswordRecoveryUiState(identifier=***, resetCode=***, newPassword=***, confirmPassword=***, " +
            "requestSubmitted=$requestSubmitted, isRequestingCode=$isRequestingCode, " +
            "isConfirmingReset=$isConfirmingReset, resetCompleted=$resetCompleted)"
}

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
            _uiState.update { it.copy(requestError = "Wpisz e-mail lub numer telefonu przypisany do konta.") }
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
                        val message = result.data.message.takeIf { it.isNotBlank() }
                            ?: DEFAULT_FORGOT_PASSWORD_MESSAGE
                        _uiState.update {
                            it.copy(
                                isRequestingCode = false,
                                requestSubmitted = true,
                                requestConfirmationMessage = message,
                                requestError = null
                            )
                        }
                    }
                    is ApiResult.Failure -> {
                        _uiState.update {
                            it.copy(
                                isRequestingCode = false,
                                requestError = result.error.toPolishMessage(ErrorContext.FORGOT_PASSWORD)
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
            _uiState.update { it.copy(confirmError = "Wpisz e-mail lub numer telefonu.") }
            return
        }
        if (normalizeResetCodeInput(formattedCode).length != PasswordPolicyLimits.RESET_CODE_LENGTH) {
            _uiState.update { it.copy(confirmError = "Wpisz pełny 8-znakowy kod resetu.") }
            return
        }
        if (!current.checklist.isValid) {
            _uiState.update { it.copy(confirmError = "Nowe hasło nie spełnia wszystkich wymagań.") }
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
                                confirmError = result.error.toPolishMessage(ErrorContext.CONFIRM_RESET)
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

    private companion object {
        const val DEFAULT_FORGOT_PASSWORD_MESSAGE =
            "Jeśli podane dane są przypisane do aktywnego konta, wysłaliśmy 8-znakowy kod resetu."
    }
}

package pl.kamilbaziak.justdoneit.ui.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.kamilbaziak.justdoneit.auth.SessionManager
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.ui.common.ErrorContext
import pl.kamilbaziak.justdoneit.ui.common.toPolishMessage

@Immutable
data class LoginUiState(
    val username: String = "",
    val password: String = "",
    val isPasswordVisible: Boolean = false,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val rateLimitRemainingSeconds: Long = 0L
) {
    val canSubmit: Boolean
        get() = !isSubmitting &&
            rateLimitRemainingSeconds <= 0L &&
            username.isNotBlank() &&
            password.isNotEmpty()

    override fun toString(): String =
        "LoginUiState(username=***, password=***, isSubmitting=$isSubmitting, rateLimitRemainingSeconds=$rateLimitRemainingSeconds)"
}

class LoginViewModel(
    private val sessionManager: SessionManager,
    private val enableRateLimitTicker: Boolean = true,
    private val timeSource: TimeSource = TimeSource.Monotonic
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    private var countdownJob: Job? = null

    fun onUsernameChanged(value: String) {
        _uiState.update { it.copy(username = value, errorMessage = null) }
    }

    fun onPasswordChanged(value: String) {
        _uiState.update { it.copy(password = value, errorMessage = null) }
    }

    fun togglePasswordVisibility() {
        _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
    }

    fun submit() {
        val snapshot = _uiState.value
        val normalizedUsername = snapshot.username.trim().lowercase()
        if (snapshot.isSubmitting || snapshot.rateLimitRemainingSeconds > 0L) return
        if (normalizedUsername.isEmpty() || snapshot.password.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Wpisz login i hasło.") }
            return
        }

        // Set in-flight synchronously before launch to prevent double-tap burning rate-limit quota.
        var acquired = false
        _uiState.update { state ->
            if (state.isSubmitting || state.rateLimitRemainingSeconds > 0L) {
                state
            } else {
                acquired = true
                state.copy(isSubmitting = true, errorMessage = null)
            }
        }
        if (!acquired) return

        viewModelScope.launch {
            try {
                when (val result = sessionManager.login(normalizedUsername, snapshot.password)) {
                    is ApiResult.Success -> {
                        stopCountdown()
                        _uiState.update {
                            it.copy(
                                password = "",
                                isPasswordVisible = false,
                                isSubmitting = false,
                                errorMessage = null,
                                rateLimitRemainingSeconds = 0L
                            )
                        }
                    }
                    is ApiResult.Failure -> {
                        val httpError = result.error as? ApiError.Http
                        val retryAfter = httpError?.retryAfterSeconds
                            ?.takeIf { httpError.statusCode == HTTP_TOO_MANY_REQUESTS && it > 0L }
                            ?.coerceAtMost(MAX_RATE_LIMIT_SECONDS)
                            ?: 0L
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                errorMessage = result.error.toPolishMessage(ErrorContext.LOGIN),
                                rateLimitRemainingSeconds = retryAfter
                            )
                        }
                        if (retryAfter > 0L && enableRateLimitTicker) {
                            startCountdown(retryAfter)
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

    private fun startCountdown(seconds: Long) {
        stopCountdown()
        val deadline = timeSource.markNow() + seconds.seconds
        countdownJob = viewModelScope.launch {
            while (true) {
                val remaining = (-deadline.elapsedNow()).inWholeSeconds.coerceAtLeast(0L)
                _uiState.update { it.copy(rateLimitRemainingSeconds = remaining) }
                if (remaining <= 0L) break
                delay(1_000L)
            }
        }
    }

    private fun stopCountdown() {
        countdownJob?.cancel()
        countdownJob = null
    }

    override fun onCleared() {
        stopCountdown()
        super.onCleared()
    }

    private companion object {
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val MAX_RATE_LIMIT_SECONDS = 900L
    }
}

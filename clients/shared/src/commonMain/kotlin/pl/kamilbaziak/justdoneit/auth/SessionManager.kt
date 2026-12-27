package pl.kamilbaziak.justdoneit.auth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import pl.kamilbaziak.justdoneit.model.ForgotPasswordResponse
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiResult

enum class UnauthenticatedReason {
    SIGNED_OUT,
    SESSION_EXPIRED
}

sealed interface SessionState {
    data object Loading : SessionState
    data class Unauthenticated(
        val reason: UnauthenticatedReason = UnauthenticatedReason.SIGNED_OUT
    ) : SessionState
    data class MustChangePassword(val user: UserProfile) : SessionState
    data class Authenticated(val user: UserProfile) : SessionState
}

class SessionManager(
    private val authRepository: AuthRepository
) {
    private val _sessionState = MutableStateFlow<SessionState>(SessionState.Loading)
    val sessionState: StateFlow<SessionState> = _sessionState.asStateFlow()

    private var lastAppliedGeneration: Long = 0L

    /**
     * Restores a persisted session at app startup (or retry after offline startup).
     * Preserves stored tokens and any active user state on transient network/5xx failures.
     */
    suspend fun restoreSession(): ApiResult<Unit> {
        val startGeneration = authRepository.currentSessionGeneration()
        if (_sessionState.value !is SessionState.Authenticated &&
            _sessionState.value !is SessionState.MustChangePassword
        ) {
            _sessionState.value = SessionState.Loading
        }

        if (!authRepository.hasStoredSession()) {
            if (isCurrentGeneration(startGeneration)) {
                _sessionState.value = SessionState.Unauthenticated(UnauthenticatedReason.SIGNED_OUT)
            }
            return ApiResult.Success(Unit)
        }

        return when (val result = authRepository.getMe()) {
            is ApiResult.Success -> {
                if (!isCurrentGeneration(startGeneration)) {
                    return ApiResult.Success(Unit)
                }
                when (val applied = applyAuthenticatedUser(result.data)) {
                    is ApiResult.Success -> ApiResult.Success(Unit)
                    is ApiResult.Failure -> applied
                }
            }
            is ApiResult.Failure -> {
                if (isCurrentGeneration(startGeneration) && result.error.isUnauthorized()) {
                    expireSessionLocally()
                }
                result
            }
        }
    }

    suspend fun login(username: String, password: String): ApiResult<UserProfile> {
        return when (val result = authRepository.login(username, password)) {
            is ApiResult.Success -> {
                lastAppliedGeneration = authRepository.currentSessionGeneration()
                applyAuthenticatedUser(result.data.user)
            }
            is ApiResult.Failure -> result
        }
    }

    suspend fun changePassword(currentPassword: String, newPassword: String): ApiResult<UserProfile> {
        val startGeneration = authRepository.currentSessionGeneration()
        return when (val result = authRepository.changePassword(currentPassword, newPassword)) {
            is ApiResult.Success -> {
                val meResult = authRepository.getMe()
                if (!isCurrentGeneration(startGeneration)) {
                    return meResult
                }
                when (meResult) {
                    is ApiResult.Success -> applyAuthenticatedUser(meResult.data)
                    is ApiResult.Failure -> {
                        if (meResult.error.isUnauthorized()) {
                            expireSessionLocally()
                            meResult
                        } else {
                            // Transient failure after backend already rotated password & tokens:
                            // preserve stored tokens and fall back to the known user if available.
                            val fallbackUser = currentUser()?.copy(mustChangePassword = false)
                            if (fallbackUser != null) {
                                applyAuthenticatedUser(fallbackUser)
                            } else {
                                meResult
                            }
                        }
                    }
                }
            }
            is ApiResult.Failure -> {
                if (isCurrentGeneration(startGeneration) && result.error.isUnauthorized()) {
                    expireSessionLocally()
                }
                result
            }
        }
    }

    suspend fun forgotPassword(identifier: String): ApiResult<ForgotPasswordResponse> =
        authRepository.forgotPassword(identifier)

    suspend fun confirmPasswordReset(
        identifier: String,
        code: String,
        newPassword: String
    ): ApiResult<Unit> = authRepository.confirmPasswordReset(identifier, code, newPassword)

    /**
     * Immediately clears local tokens and transitions [sessionState] to [UnauthenticatedReason.SIGNED_OUT]
     * before issuing a best-effort remote `POST /api/v1/auth/logout`, so slow/offline networks
     * never stall the UI in an authenticated state.
     */
    suspend fun logout(): ApiResult<Unit> {
        val (previousTokens, newGeneration) = authRepository.clearLocalSession()
        lastAppliedGeneration = newGeneration
        _sessionState.value = SessionState.Unauthenticated(UnauthenticatedReason.SIGNED_OUT)

        val refreshToken = previousTokens?.refreshToken ?: return ApiResult.Success(Unit)
        return authRepository.revokeRemoteSession(refreshToken)
    }

    /**
     * Transitions the session to [UnauthenticatedReason.SESSION_EXPIRED] only if the expiration
     * belongs to the current session generation (never overwriting a newer `login` or `SIGNED_OUT`).
     */
    fun onSessionExpired(expiredGeneration: Long) {
        if (expiredGeneration < lastAppliedGeneration) {
            return
        }
        _sessionState.update { current ->
            if (current is SessionState.Unauthenticated && current.reason == UnauthenticatedReason.SIGNED_OUT) {
                current
            } else {
                SessionState.Unauthenticated(UnauthenticatedReason.SESSION_EXPIRED)
            }
        }
    }

    /**
     * Handles backend `403 PASSWORD_CHANGE_REQUIRED` responses on protected endpoints by
     * redirecting an authenticated user to the mandatory password-change flow.
     */
    fun onPasswordChangeRequired() {
        _sessionState.update { current ->
            when (current) {
                is SessionState.Authenticated -> SessionState.MustChangePassword(
                    current.user.copy(mustChangePassword = true)
                )
                else -> current
            }
        }
    }

    private suspend fun applyAuthenticatedUser(user: UserProfile): ApiResult<UserProfile> {
        if (!user.isActive) {
            expireSessionLocally()
            return ApiResult.Failure(
                ApiError.Http(
                    statusCode = HTTP_UNAUTHORIZED,
                    code = "USER_INACTIVE",
                    title = "Unauthorized",
                    detail = "User account is inactive"
                )
            )
        }
        _sessionState.value = if (user.mustChangePassword) {
            SessionState.MustChangePassword(user)
        } else {
            SessionState.Authenticated(user)
        }
        return ApiResult.Success(user)
    }

    private suspend fun expireSessionLocally() {
        val (_, newGeneration) = authRepository.clearLocalSession()
        lastAppliedGeneration = newGeneration
        _sessionState.value = SessionState.Unauthenticated(UnauthenticatedReason.SESSION_EXPIRED)
    }

    private suspend fun isCurrentGeneration(expectedGeneration: Long): Boolean =
        authRepository.currentSessionGeneration() == expectedGeneration &&
            expectedGeneration >= lastAppliedGeneration

    private fun currentUser(): UserProfile? = when (val state = _sessionState.value) {
        is SessionState.Authenticated -> state.user
        is SessionState.MustChangePassword -> state.user
        SessionState.Loading,
        is SessionState.Unauthenticated -> null
    }

    private fun ApiError.isUnauthorized(): Boolean =
        this is ApiError.Http && statusCode == HTTP_UNAUTHORIZED

    private companion object {
        const val HTTP_UNAUTHORIZED = 401
    }
}

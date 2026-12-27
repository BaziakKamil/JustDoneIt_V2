package pl.kamilbaziak.justdoneit.auth

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import pl.kamilbaziak.justdoneit.model.AuthTokens
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.security.TokenStorage

/**
 * Serializes token storage reads/mutations and refresh-token rotation across concurrent requests.
 *
 * Key invariants protecting against backend `familyId` revocation and cross-user replay:
 * - Concurrent `401` responses coalesce behind [mutex]: only the first coroutine sends
 *   `POST /api/v1/auth/refresh`, while subsequent waiters from the **same** session reuse the
 *   newly rotated token without resending the old refresh token.
 * - [sessionGeneration] and [sessionAccessTokens] track which access tokens belong to the active
 *   session; an in-flight `401` from a previous user's session never triggers rotation or replay
 *   under a newly logged-in user.
 * - Rotation + storage persistence execute under [NonCancellable] so caller cancellation mid-flight
 *   cannot drop a newly rotated refresh token and trigger backend reuse detection.
 */
class TokenRefreshCoordinator(
    private val tokenStorage: TokenStorage,
    private val onSessionExpired: (expiredGeneration: Long) -> Unit = {}
) {
    private val mutex = Mutex()
    private var sessionGeneration: Long = 0L
    private val sessionAccessTokens: MutableSet<String> = mutableSetOf()

    suspend fun currentGeneration(): Long = mutex.withLock { sessionGeneration }

    suspend fun loadTokens(): AuthTokens? = mutex.withLock {
        val tokens = tokenStorage.load() ?: return@withLock null
        if (sessionAccessTokens.isEmpty()) {
            sessionAccessTokens.add(tokens.accessToken)
        }
        tokens
    }

    /**
     * Begins a brand-new authenticated session (e.g. after `login`), invalidating any
     * in-flight `401` refresh attempts belonging to prior sessions.
     */
    suspend fun startSession(tokens: AuthTokens): Long = withContext(NonCancellable) {
        mutex.withLock {
            sessionGeneration += 1L
            sessionAccessTokens.clear()
            sessionAccessTokens.add(tokens.accessToken)
            tokenStorage.save(tokens)
            sessionGeneration
        }
    }

    /**
     * Updates tokens within the current authenticated session (e.g. after `changePassword`),
     * retaining prior access tokens of this session so concurrent `401` waiters reuse the new
     * token rather than triggering a redundant refresh.
     */
    suspend fun rotateSessionTokens(tokens: AuthTokens): Long = withContext(NonCancellable) {
        mutex.withLock {
            sessionAccessTokens.add(tokens.accessToken)
            tokenStorage.save(tokens)
            sessionGeneration
        }
    }

    /**
     * Clears the active session (e.g. on `logout` or explicit local invalidation), advancing
     * [sessionGeneration] so stale callbacks cannot overwrite the new state.
     */
    suspend fun clearTokens(): Pair<AuthTokens?, Long> = withContext(NonCancellable) {
        mutex.withLock {
            val previous = tokenStorage.load()
            sessionGeneration += 1L
            sessionAccessTokens.clear()
            tokenStorage.clear()
            previous to sessionGeneration
        }
    }

    suspend fun refreshIfNeeded(
        failedAccessToken: String?,
        executeRefresh: suspend (refreshToken: String) -> ApiResult<AuthTokens>
    ): AuthTokens? {
        if (failedAccessToken.isNullOrBlank()) {
            return null
        }

        var expiredGeneration: Long? = null
        val refreshedTokens = withContext(NonCancellable) {
            mutex.withLock {
                val current = tokenStorage.load() ?: return@withLock null
                if (sessionAccessTokens.isEmpty()) {
                    sessionAccessTokens.add(current.accessToken)
                }

                // Never rotate or replay a request carrying a token from a prior/other user's session.
                if (failedAccessToken !in sessionAccessTokens) {
                    return@withLock null
                }

                // Another coroutine (or changePassword) already rotated this session's tokens.
                if (current.accessToken != failedAccessToken) {
                    return@withLock current
                }

                if (current.refreshToken.isBlank()) {
                    expiredGeneration = sessionGeneration
                    sessionGeneration += 1L
                    sessionAccessTokens.clear()
                    tokenStorage.clear()
                    return@withLock null
                }

                when (val result = executeRefresh(current.refreshToken)) {
                    is ApiResult.Success -> {
                        tokenStorage.save(result.data)
                        sessionAccessTokens.add(result.data.accessToken)
                        result.data
                    }
                    is ApiResult.Failure -> {
                        val error = result.error
                        if (error is ApiError.Http && error.statusCode in PERMANENT_REFRESH_FAILURE_STATUSES) {
                            expiredGeneration = sessionGeneration
                            sessionGeneration += 1L
                            sessionAccessTokens.clear()
                            tokenStorage.clear()
                        }
                        // Transient failures (Network, 5xx, 429) preserve stored tokens so field workers
                        // can retry when signal returns without losing their session.
                        null
                    }
                }
            }
        }

        expiredGeneration?.let { onSessionExpired(it) }
        return refreshedTokens
    }

    private companion object {
        val PERMANENT_REFRESH_FAILURE_STATUSES = setOf(400, 401)
    }
}

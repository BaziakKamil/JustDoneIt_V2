/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.auth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import pl.kamilbaziak.justdoneit.model.AuthTokens
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.security.InMemoryTokenStorage

class TokenRefreshCoordinatorTest {

    @Test
    fun coalescesConcurrent401RefreshesBehindMutexWithoutReusingRotatedRefreshToken() = runTest {
        val storage = InMemoryTokenStorage()
        val initial = AuthTokens("AT-1", "RT-1", 900L)
        val rotated = AuthTokens("AT-2", "RT-2", 900L)
        storage.save(initial)

        var expiredCallbacks = 0
        val coordinator = TokenRefreshCoordinator(
            tokenStorage = storage,
            onSessionExpired = { expiredCallbacks += 1 }
        )

        var refreshCalls = 0
        val seenRefreshTokens = mutableListOf<String>()

        val results = (1..10).map {
            async {
                coordinator.refreshIfNeeded(failedAccessToken = initial.accessToken) { rt ->
                    refreshCalls += 1
                    seenRefreshTokens += rt
                    delay(20)
                    ApiResult.Success(rotated)
                }
            }
        }.awaitAll()

        assertEquals(1, refreshCalls)
        assertEquals(listOf("RT-1"), seenRefreshTokens)
        assertEquals(0, expiredCallbacks)
        assertEquals(rotated, storage.load())
        results.forEach { assertEquals(rotated, it) }
    }

    @Test
    fun coalescesConcurrent401RefreshFailuresToSingleExpiryCallback() = runTest {
        val storage = InMemoryTokenStorage()
        storage.save(AuthTokens("AT-1", "RT-1", 900L))

        val expiredGenerations = mutableListOf<Long>()
        val coordinator = TokenRefreshCoordinator(
            tokenStorage = storage,
            onSessionExpired = { expiredGenerations += it }
        )

        var refreshCalls = 0
        val results = (1..5).map {
            async {
                coordinator.refreshIfNeeded(failedAccessToken = "AT-1") {
                    refreshCalls += 1
                    delay(15)
                    ApiResult.Failure(
                        ApiError.Http(
                            statusCode = 401,
                            code = "INVALID_TOKEN",
                            title = "Unauthorized",
                            detail = "Refresh token revoked"
                        )
                    )
                }
            }
        }.awaitAll()

        assertEquals(1, refreshCalls)
        assertEquals(1, expiredGenerations.size)
        assertNull(storage.load())
        results.forEach { assertNull(it) }
    }

    @Test
    fun ignoresEmptyStorageNullFailedTokenAndTokensFromPriorUserSession() = runTest {
        val storage = InMemoryTokenStorage()
        var expiredCallbacks = 0
        var refreshCalls = 0
        val coordinator = TokenRefreshCoordinator(
            tokenStorage = storage,
            onSessionExpired = { expiredCallbacks += 1 }
        )

        // Empty storage & null token -> no refresh
        assertNull(coordinator.refreshIfNeeded("AT-1") { refreshCalls += 1; ApiResult.Success(AuthTokens("X", "Y", 900L)) })
        assertNull(coordinator.refreshIfNeeded(null) { refreshCalls += 1; ApiResult.Success(AuthTokens("X", "Y", 900L)) })
        assertEquals(0, refreshCalls)

        // User A logs in, logs out, User B logs in -> User A's stale AT-A must NEVER replay as User B
        coordinator.startSession(AuthTokens("AT-A", "RT-A", 900L))
        coordinator.clearTokens()
        val userBTokens = AuthTokens("AT-B", "RT-B", 900L)
        coordinator.startSession(userBTokens)

        val replayResult = coordinator.refreshIfNeeded("AT-A") {
            refreshCalls += 1
            ApiResult.Success(AuthTokens("AT-SHOULD-NOT-HAPPEN", "RT-SHOULD-NOT-HAPPEN", 900L))
        }

        assertNull(replayResult)
        assertEquals(0, refreshCalls)
        assertEquals(0, expiredCallbacks)
        assertEquals(userBTokens, storage.load())
    }

    @Test
    fun preservesTokensOnTransientNetwork503And429FailuresAndClearsOn400() = runTest {
        val storage = InMemoryTokenStorage()
        val initial = AuthTokens("AT-1", "RT-1", 900L)
        storage.save(initial)

        var expiredCallbacks = 0
        val coordinator = TokenRefreshCoordinator(
            tokenStorage = storage,
            onSessionExpired = { expiredCallbacks += 1 }
        )

        val transientErrors = listOf(
            ApiError.Network("Offline on construction site"),
            ApiError.Http(statusCode = 503, code = null, title = "Service Unavailable", detail = null),
            ApiError.Http(statusCode = 429, code = "TOO_MANY_REQUESTS", title = "Too Many Requests", detail = null, retryAfterSeconds = 60L)
        )
        transientErrors.forEach { error ->
            assertNull(coordinator.refreshIfNeeded("AT-1") { ApiResult.Failure(error) })
            assertEquals(initial, storage.load())
            assertEquals(0, expiredCallbacks)
        }

        // Corrupted refresh token causing 400 clears storage and expires session
        assertNull(
            coordinator.refreshIfNeeded("AT-1") {
                ApiResult.Failure(ApiError.Http(statusCode = 400, code = "VALIDATION_ERROR", title = "Bad Request", detail = null))
            }
        )
        assertNull(storage.load())
        assertEquals(1, expiredCallbacks)
    }

    @Test
    fun completesRefreshPersistenceEvenWhenCallerCoroutineIsCancelledMidFlight() = runTest {
        val storage = InMemoryTokenStorage()
        val initial = AuthTokens("AT-1", "RT-1", 900L)
        val rotated = AuthTokens("AT-2", "RT-2", 900L)
        storage.save(initial)

        val coordinator = TokenRefreshCoordinator(tokenStorage = storage)
        val refreshStarted = CompletableDeferred<Unit>()
        val allowRefreshFinish = CompletableDeferred<Unit>()

        val callerJob = launch {
            coordinator.refreshIfNeeded(initial.accessToken) {
                refreshStarted.complete(Unit)
                allowRefreshFinish.await()
                ApiResult.Success(rotated)
            }
        }

        refreshStarted.await()
        callerJob.cancel()
        allowRefreshFinish.complete(Unit)
        callerJob.join()

        // Rotated token MUST be persisted so RT-1 is never resent to trigger familyId revocation
        assertEquals(rotated, storage.load())
    }

    @Test
    fun rotateSessionTokensIgnoresStaleExpectedGenerationAfterLogoutOrUserSwitch() = runTest {
        val storage = InMemoryTokenStorage()
        val coordinator = TokenRefreshCoordinator(tokenStorage = storage)

        val genA = coordinator.startSession(AuthTokens("AT-A1", "RT-A1", 900L))
        // Logout advances generation and clears storage
        coordinator.clearTokens()

        val appliedAfterLogout = coordinator.rotateSessionTokens(
            tokens = AuthTokens("AT-A2", "RT-A2", 900L),
            expectedGeneration = genA
        )
        assertEquals(false, appliedAfterLogout)
        assertNull(storage.load())

        // User B logs in -> User A's stale changePassword rotation must not overwrite User B
        val userBTokens = AuthTokens("AT-B1", "RT-B1", 900L)
        val genB = coordinator.startSession(userBTokens)
        assertEquals(
            false,
            coordinator.rotateSessionTokens(
                tokens = AuthTokens("AT-A3", "RT-A3", 900L),
                expectedGeneration = genA
            )
        )
        assertEquals(userBTokens, storage.load())

        // Current generation rotation succeeds
        val userBRotated = AuthTokens("AT-B2", "RT-B2", 900L)
        assertEquals(
            true,
            coordinator.rotateSessionTokens(tokens = userBRotated, expectedGeneration = genB)
        )
        assertEquals(userBRotated, storage.load())
    }
}

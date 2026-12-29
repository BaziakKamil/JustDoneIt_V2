/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.auth

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.client.request.get
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import pl.kamilbaziak.justdoneit.model.AuthTokens
import pl.kamilbaziak.justdoneit.model.ForgotPasswordResponse
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.network.ApiClientConfig
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.network.safeApiCall
import pl.kamilbaziak.justdoneit.security.InMemoryTokenStorage

class AuthSessionIntegrationTest {

    private suspend fun withBundle(
        storage: InMemoryTokenStorage = InMemoryTokenStorage(),
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
        block: suspend (AuthenticatedClientBundle) -> Unit
    ) {
        val engine = MockEngine(handler)
        try {
            AuthSessionFactory.create(
                config = ApiClientConfig(baseUrl = BASE_URL),
                tokenStorage = storage,
                engine = engine
            ).use { bundle ->
                block(bundle)
            }
        } finally {
            engine.close()
        }
    }

    @Test
    fun restoreSessionWithoutStoredTokensTransitionsToSignedOutWithoutNetworkCalls() = runTest {
        var calls = 0
        withBundle(
            handler = {
                calls += 1
                respond("", HttpStatusCode.InternalServerError)
            }
        ) { bundle ->
            assertEquals(SessionState.Loading, bundle.sessionManager.sessionState.value)
            val result = bundle.sessionManager.restoreSession()
            assertEquals(ApiResult.Success(Unit), result)
            assertEquals(0, calls)
            assertEquals(
                SessionState.Unauthenticated(UnauthenticatedReason.SIGNED_OUT),
                bundle.sessionManager.sessionState.value
            )
        }
    }

    @Test
    fun restoreSessionRestoresActiveMustChangePasswordAndRejectsInactiveUser() = runTest {
        var isActiveResponse = true
        var mustChangeResponse = true
        val storage = InMemoryTokenStorage().apply { save(AuthTokens("AT-1", "RT-1", 900L)) }

        withBundle(
            storage = storage,
            handler = { request ->
                when {
                    request.url.encodedPath.endsWith("/me") -> respond(
                        content = userJson(mustChangePassword = mustChangeResponse, isActive = isActiveResponse),
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders()
                    )
                    else -> respond("", HttpStatusCode.NotFound)
                }
            }
        ) { bundle ->
            assertEquals(ApiResult.Success(Unit), bundle.sessionManager.restoreSession())
            assertIs<SessionState.MustChangePassword>(bundle.sessionManager.sessionState.value)

            mustChangeResponse = false
            assertEquals(ApiResult.Success(Unit), bundle.sessionManager.restoreSession())
            assertIs<SessionState.Authenticated>(bundle.sessionManager.sessionState.value)

            isActiveResponse = false
            val inactiveResult = bundle.sessionManager.restoreSession()
            assertIs<ApiResult.Failure>(inactiveResult)
            assertNull(bundle.tokenStorage.load())
            assertEquals(
                SessionState.Unauthenticated(UnauthenticatedReason.SESSION_EXPIRED),
                bundle.sessionManager.sessionState.value
            )
        }
    }

    @Test
    fun loginMustChangePasswordThenChangePasswordRotatesTokensWithoutStaleBearerCache() = runTest {
        val seenAuthHeaders = mutableListOf<Pair<String, String?>>()
        var refreshAttempts = 0

        withBundle(
            handler = { request ->
                val path = request.url.encodedPath
                val authHeader = request.headers[HttpHeaders.Authorization]
                seenAuthHeaders += path to authHeader

                when {
                    path.endsWith("/auth/login") -> respond(
                        content = """
                            {
                              "accessToken": "AT-1",
                              "refreshToken": "RT-1",
                              "expiresInSeconds": 900,
                              "user": ${userJson(mustChangePassword = true)}
                            }
                        """.trimIndent(),
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders()
                    )
                    path.endsWith("/auth/change-password") && authHeader == "Bearer AT-1" -> respond(
                        content = """{"accessToken":"AT-2","refreshToken":"RT-2","expiresInSeconds":900}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders()
                    )
                    path.endsWith("/me") && authHeader == "Bearer AT-2" -> respond(
                        content = userJson(mustChangePassword = false),
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders()
                    )
                    path.endsWith("/auth/refresh") -> {
                        refreshAttempts += 1
                        respond("", HttpStatusCode.InternalServerError)
                    }
                    else -> respond(
                        content = """{"code":"UNAUTHORIZED","detail":"Invalid token"}""",
                        status = HttpStatusCode.Unauthorized,
                        headers = problemHeaders()
                    )
                }
            }
        ) { bundle ->
            val loginResult = bundle.sessionManager.login("t.nowak", "TempPass123!")
            val loggedInUser = assertIs<ApiResult.Success<UserProfile>>(loginResult)
            assertIs<SessionState.MustChangePassword>(bundle.sessionManager.sessionState.value)
            assertEquals(AuthTokens("AT-1", "RT-1", 900L), bundle.tokenStorage.load())
            assertNull(seenAuthHeaders.first { it.first.endsWith("/auth/login") }.second)

            val changeResult = bundle.sessionManager.changePassword("TempPass123!", "BrandNewPass123!")
            assertIs<ApiResult.Success<UserProfile>>(changeResult)
            assertEquals(AuthTokens("AT-2", "RT-2", 900L), bundle.tokenStorage.load())
            val authed = assertIs<SessionState.Authenticated>(bundle.sessionManager.sessionState.value)
            assertEquals("t.nowak", authed.user.username)
            assertEquals(UserRole.WORKER, authed.user.role)
            assertEquals(0, refreshAttempts)
            assertEquals(loggedInUser.data, authed.user.copy(mustChangePassword = true))
        }
    }

    @Test
    fun changePasswordHandles401OnMeAsSessionExpiredAndPreservesTokensOnTransientMeError() = runTest {
        var meStatus = HttpStatusCode.Unauthorized
        var meThrowsNetwork = false

        withBundle(
            handler = { request ->
                val path = request.url.encodedPath
                when {
                    path.endsWith("/auth/login") -> respond(
                        content = """{"accessToken":"AT-1","refreshToken":"RT-1","expiresInSeconds":900,"user":${userJson(true)}}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders()
                    )
                    path.endsWith("/auth/change-password") -> respond(
                        content = """{"accessToken":"AT-2","refreshToken":"RT-2","expiresInSeconds":900}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders()
                    )
                    path.endsWith("/me") -> {
                        if (meThrowsNetwork) throw IOException("Offline")
                        respond(
                            content = """{"code":"UNAUTHORIZED"}""",
                            status = meStatus,
                            headers = problemHeaders()
                        )
                    }
                    path.endsWith("/auth/refresh") -> respond(
                        content = """{"code":"INVALID_TOKEN"}""",
                        status = HttpStatusCode.Unauthorized,
                        headers = problemHeaders()
                    )
                    else -> respond("", HttpStatusCode.NotFound)
                }
            }
        ) { bundle ->
            // 1. Transient network error on /me after password change preserves AT-2 and transitions to Authenticated
            meThrowsNetwork = true
            assertIs<ApiResult.Success<UserProfile>>(bundle.sessionManager.login("t.nowak", "TempPass123!"))
            val transientResult = bundle.sessionManager.changePassword("TempPass123!", "NewPass12345!")
            assertIs<ApiResult.Success<UserProfile>>(transientResult)
            assertEquals(AuthTokens("AT-2", "RT-2", 900L), bundle.tokenStorage.load())
            assertIs<SessionState.Authenticated>(bundle.sessionManager.sessionState.value)

            // 2. 401 on /me after password change MUST NOT promote to Authenticated
            meThrowsNetwork = false
            meStatus = HttpStatusCode.Unauthorized
            assertIs<ApiResult.Success<UserProfile>>(bundle.sessionManager.login("t.nowak", "TempPass123!"))
            val unauthResult = bundle.sessionManager.changePassword("TempPass123!", "NewPass12345!")
            val failure = assertIs<ApiResult.Failure>(unauthResult)
            assertEquals(401, assertIs<ApiError.Http>(failure.error).statusCode)
            assertNull(bundle.tokenStorage.load())
            assertEquals(
                SessionState.Unauthenticated(UnauthenticatedReason.SESSION_EXPIRED),
                bundle.sessionManager.sessionState.value
            )
        }
    }

    @Test
    fun login401And429DoNotTriggerTokenRefresh() = runTest {
        var refreshCalls = 0
        var return429 = false
        val storage = InMemoryTokenStorage().apply {
            save(AuthTokens("STALE-AT", "STALE-RT", 900L))
        }

        withBundle(
            storage = storage,
            handler = { request ->
                when {
                    request.url.encodedPath.endsWith("/auth/login") && return429 -> respond(
                        content = """{"code":"TOO_MANY_REQUESTS","detail":"Slow down"}""",
                        status = HttpStatusCode.TooManyRequests,
                        headers = headersOf(
                            HttpHeaders.ContentType to listOf(ContentType.Application.ProblemJson.toString()),
                            HttpHeaders.RetryAfter to listOf("120")
                        )
                    )
                    request.url.encodedPath.endsWith("/auth/login") -> respond(
                        content = """{"code":"INVALID_CREDENTIALS","detail":"Invalid username or password"}""",
                        status = HttpStatusCode.Unauthorized,
                        headers = problemHeaders()
                    )
                    request.url.encodedPath.endsWith("/auth/refresh") -> {
                        refreshCalls += 1
                        respond("", HttpStatusCode.OK)
                    }
                    else -> respond("", HttpStatusCode.NotFound)
                }
            }
        ) { bundle ->
            val failure401 = assertIs<ApiResult.Failure>(bundle.sessionManager.login("t.nowak", "WrongPass123!"))
            val http401 = assertIs<ApiError.Http>(failure401.error)
            assertEquals(401, http401.statusCode)
            assertEquals("INVALID_CREDENTIALS", http401.code)

            return429 = true
            val failure429 = assertIs<ApiResult.Failure>(bundle.sessionManager.login("t.nowak", "WrongPass123!"))
            val http429 = assertIs<ApiError.Http>(failure429.error)
            assertEquals(429, http429.statusCode)
            assertEquals(120L, http429.retryAfterSeconds)
            assertEquals(0, refreshCalls)
        }
    }

    @Test
    fun concurrent401RequestsRefreshTokenExactlyOnceAndRetryWithRotatedToken() = runTest {
        val storage = InMemoryTokenStorage().apply {
            save(AuthTokens("AT-OLD", "RT-1", 900L))
        }
        var refreshCalls = 0
        var refreshAuthHeader: String? = "NOT_CAPTURED"

        withBundle(
            storage = storage,
            handler = { request ->
                val path = request.url.encodedPath
                val auth = request.headers[HttpHeaders.Authorization]
                when {
                    path.endsWith("/me") && auth == "Bearer AT-NEW" -> respond(
                        content = userJson(mustChangePassword = false),
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders()
                    )
                    path.endsWith("/me") -> respond(
                        content = """{"code":"UNAUTHORIZED","detail":"Expired"}""",
                        status = HttpStatusCode.Unauthorized,
                        headers = problemHeaders()
                    )
                    path.endsWith("/auth/refresh") -> {
                        refreshCalls += 1
                        refreshAuthHeader = auth
                        delay(25)
                        respond(
                            content = """{"accessToken":"AT-NEW","refreshToken":"RT-2","expiresInSeconds":900}""",
                            status = HttpStatusCode.OK,
                            headers = jsonHeaders()
                        )
                    }
                    else -> respond("", HttpStatusCode.NotFound)
                }
            }
        ) { bundle ->
            val responses = (1..5).map {
                async { bundle.authRepository.getMe() }
            }.awaitAll()

            assertEquals(1, refreshCalls)
            assertNull(refreshAuthHeader)
            assertEquals(AuthTokens("AT-NEW", "RT-2", 900L), bundle.tokenStorage.load())
            responses.forEach { res ->
                val ok = assertIs<ApiResult.Success<UserProfile>>(res)
                assertEquals("t.nowak", ok.data.username)
            }
        }
    }

    @Test
    fun expiredRefreshTokenClearsSessionAndSubsequentReloginUsesFreshToken() = runTest {
        val storage = InMemoryTokenStorage().apply {
            save(AuthTokens("AT-OLD", "RT-REVOKED", 900L))
        }

        withBundle(
            storage = storage,
            handler = { request ->
                val path = request.url.encodedPath
                val auth = request.headers[HttpHeaders.Authorization]
                when {
                    path.endsWith("/me") && auth == "Bearer AT-FRESH" -> respond(
                        content = userJson(mustChangePassword = false),
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders()
                    )
                    path.endsWith("/me") -> respond(
                        content = """{"code":"UNAUTHORIZED"}""",
                        status = HttpStatusCode.Unauthorized,
                        headers = problemHeaders()
                    )
                    path.endsWith("/auth/refresh") -> respond(
                        content = """{"code":"INVALID_TOKEN","detail":"Invalid or expired refresh token"}""",
                        status = HttpStatusCode.Unauthorized,
                        headers = problemHeaders()
                    )
                    path.endsWith("/auth/login") -> respond(
                        content = """{"accessToken":"AT-FRESH","refreshToken":"RT-FRESH","expiresInSeconds":900,"user":${userJson(false)}}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders()
                    )
                    else -> respond("", HttpStatusCode.NotFound)
                }
            }
        ) { bundle ->
            assertIs<ApiResult.Failure>(bundle.sessionManager.restoreSession())
            assertNull(bundle.tokenStorage.load())
            assertEquals(
                SessionState.Unauthenticated(UnauthenticatedReason.SESSION_EXPIRED),
                bundle.sessionManager.sessionState.value
            )

            // Re-login after session expiry works cleanly without any stale cached token
            assertIs<ApiResult.Success<UserProfile>>(bundle.sessionManager.login("t.nowak", "ValidPass123!"))
            assertIs<SessionState.Authenticated>(bundle.sessionManager.sessionState.value)
            val meAfterRelogin = assertIs<ApiResult.Success<UserProfile>>(bundle.authRepository.getMe())
            assertEquals("t.nowak", meAfterRelogin.data.username)
        }
    }

    @Test
    fun neverSendsBearerTokenOrRefreshesForThirdPartyHostOrDowngradedScheme() = runTest {
        val storage = InMemoryTokenStorage().apply {
            save(AuthTokens("SECRET-JWT", "SECRET-RT", 900L))
        }
        val capturedThirdPartyAuthHeaders = mutableListOf<String?>()
        var refreshCalls = 0

        withBundle(
            storage = storage,
            handler = { request ->
                when {
                    request.url.encodedPath.endsWith("/auth/refresh") -> {
                        refreshCalls += 1
                        respond("", HttpStatusCode.OK)
                    }
                    else -> {
                        capturedThirdPartyAuthHeaders += request.headers[HttpHeaders.Authorization]
                        respond(
                            content = """{"code":"UNAUTHORIZED"}""",
                            status = HttpStatusCode.Unauthorized,
                            headers = problemHeaders()
                        )
                    }
                }
            }
        ) { bundle ->
            // Third-party host
            val evilResult: ApiResult<Unit> = bundle.httpClient.safeApiCall {
                get("https://evil.example.com/api/v1/me")
            }
            assertIs<ApiResult.Failure>(evilResult)

            // Scheme downgrade (http:// instead of configured https://)
            val downgradeResult: ApiResult<Unit> = bundle.httpClient.safeApiCall {
                get("http://api.justdoneit.pl/api/v1/me")
            }
            assertIs<ApiResult.Failure>(downgradeResult)

            assertEquals(listOf<String?>(null, null), capturedThirdPartyAuthHeaders)
            assertEquals(0, refreshCalls)
        }
    }

    @Test
    fun restoreSessionPreservesStoredTokensAndActiveStateOnNetworkFailure() = runTest {
        val initial = AuthTokens("AT-1", "RT-1", 900L)
        val storage = InMemoryTokenStorage().apply { save(initial) }

        withBundle(
            storage = storage,
            handler = { throw IOException("No signal") }
        ) { bundle ->
            val result = bundle.sessionManager.restoreSession()
            val failure = assertIs<ApiResult.Failure>(result)
            assertIs<ApiError.Network>(failure.error)
            assertEquals(initial, bundle.tokenStorage.load())
        }
    }

    @Test
    fun logoutTransitionsToSignedOutImmediatelySendsRefreshTokenAndClearsOffline() = runTest {
        val logoutStarted = CompletableDeferred<Unit>()
        val allowLogoutFinish = CompletableDeferred<Unit>()
        var capturedLogoutAuth: String? = "NOT_SET"
        var capturedLogoutBody: String? = null

        val storage = InMemoryTokenStorage().apply {
            save(AuthTokens("AT-1", "RT-1", 900L))
        }

        withBundle(
            storage = storage,
            handler = { request ->
                capturedLogoutAuth = request.headers[HttpHeaders.Authorization]
                capturedLogoutBody = (request.body as? TextContent)?.text
                logoutStarted.complete(Unit)
                allowLogoutFinish.await()
                respond("", HttpStatusCode.NoContent)
            }
        ) { bundle ->
            val logoutJob = launch { bundle.sessionManager.logout() }
            logoutStarted.await()

            // State and storage are already cleared BEFORE the network request completes
            assertNull(bundle.tokenStorage.load())
            assertEquals(
                SessionState.Unauthenticated(UnauthenticatedReason.SIGNED_OUT),
                bundle.sessionManager.sessionState.value
            )

            allowLogoutFinish.complete(Unit)
            logoutJob.join()

            assertNull(capturedLogoutAuth)
            assertTrue(capturedLogoutBody.orEmpty().contains("RT-1"))
        }

        // Offline logout still clears local session
        val offlineStorage = InMemoryTokenStorage().apply { save(AuthTokens("AT-2", "RT-2", 900L)) }
        withBundle(
            storage = offlineStorage,
            handler = { throw IOException("Offline") }
        ) { bundle ->
            assertIs<ApiResult.Failure>(bundle.sessionManager.logout())
            assertNull(bundle.tokenStorage.load())
            assertEquals(
                SessionState.Unauthenticated(UnauthenticatedReason.SIGNED_OUT),
                bundle.sessionManager.sessionState.value
            )
        }
    }

    @Test
    fun handlesPasswordChangeRequiredAndGuardsAgainstStaleExpiryCallbacks() = runTest {
        withBundle(
            handler = { request ->
                if (request.url.encodedPath.endsWith("/auth/login")) {
                    respond(
                        content = """{"accessToken":"AT-1","refreshToken":"RT-1","expiresInSeconds":900,"user":${userJson(false)}}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders()
                    )
                } else {
                    respond("", HttpStatusCode.NoContent)
                }
            }
        ) { bundle ->
            assertIs<ApiResult.Success<UserProfile>>(bundle.sessionManager.login("t.nowak", "ValidPass123!"))
            assertIs<SessionState.Authenticated>(bundle.sessionManager.sessionState.value)

            // 403 PASSWORD_CHANGE_REQUIRED transitions Authenticated -> MustChangePassword
            bundle.sessionManager.onPasswordChangeRequired()
            val mustChange = assertIs<SessionState.MustChangePassword>(bundle.sessionManager.sessionState.value)
            assertTrue(mustChange.user.mustChangePassword)

            // Stale expired generation (0 < current 1) must NOT overwrite active session
            bundle.sessionManager.onSessionExpired(expiredGeneration = 0L)
            assertIs<SessionState.MustChangePassword>(bundle.sessionManager.sessionState.value)

            // Logout sets SIGNED_OUT; a late onSessionExpired must NOT overwrite SIGNED_OUT
            bundle.sessionManager.logout()
            bundle.sessionManager.onSessionExpired(expiredGeneration = 999L)
            assertEquals(
                SessionState.Unauthenticated(UnauthenticatedReason.SIGNED_OUT),
                bundle.sessionManager.sessionState.value
            )
        }
    }

    @Test
    fun forgotPasswordAndConfirmResetCallPublicEndpointsWithoutAuthorizationHeader() = runTest {
        val capturedAuth = mutableMapOf<String, String?>()

        withBundle(
            storage = InMemoryTokenStorage().apply { save(AuthTokens("AT-1", "RT-1", 900L)) },
            handler = { request ->
                val path = request.url.encodedPath
                capturedAuth[path] = request.headers[HttpHeaders.Authorization]
                when {
                    path.endsWith("/auth/forgot-password") -> respond(
                        content = """{"message":"If matching, sent"}""",
                        status = HttpStatusCode.Accepted,
                        headers = jsonHeaders()
                    )
                    path.endsWith("/auth/reset-password/confirm") -> respond(
                        content = "",
                        status = HttpStatusCode.NoContent
                    )
                    else -> respond("", HttpStatusCode.NotFound)
                }
            }
        ) { bundle ->
            val forgot = bundle.sessionManager.forgotPassword("t.nowak@justdoneit.pl")
            val okForgot = assertIs<ApiResult.Success<ForgotPasswordResponse>>(forgot)
            assertEquals("If matching, sent", okForgot.data.message)

            val confirm = bundle.sessionManager.confirmPasswordReset(
                identifier = "t.nowak@justdoneit.pl",
                code = "A7K9-M2P4",
                newPassword = "RecoveredPassword123!"
            )
            assertIs<ApiResult.Success<Unit>>(confirm)
            assertNull(capturedAuth["/api/v1/auth/forgot-password"])
            assertNull(capturedAuth["/api/v1/auth/reset-password/confirm"])
        }
    }

    @Test
    fun loginAndRecoveryForwardNormalizedCompanySlugAndCompanySwitchClearsSession() = runTest {
        val capturedBodies = mutableMapOf<String, String>()
        var nextCompanyId = "c-justdoneit"
        var clearedCount = 0

        withBundle(
            handler = { request ->
                val path = request.url.encodedPath
                capturedBodies[path] = (request.body as TextContent).text
                when {
                    path.endsWith("/auth/login") -> respond(
                        content = """{"accessToken":"AT-1","refreshToken":"RT-1","expiresInSeconds":900,"user":{"id":"u-same-id","username":"t.nowak","fullName":"Tomasz Nowak","specialization":"Tiler","role":"WORKER","mustChangePassword":false,"isActive":true,"companyId":"$nextCompanyId","companySlug":"justdoneit","companyName":"JustDoneIt"}}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders()
                    )
                    path.endsWith("/auth/forgot-password") -> respond(
                        content = """{"message":"If matching, sent"}""",
                        status = HttpStatusCode.Accepted,
                        headers = jsonHeaders()
                    )
                    path.endsWith("/auth/reset-password/confirm") -> respond(
                        content = "",
                        status = HttpStatusCode.NoContent
                    )
                    else -> respond("", HttpStatusCode.NotFound)
                }
            }
        ) { bundle ->
            bundle.sessionManager.addOnSessionClearedListener { clearedCount += 1 }

            assertIs<ApiResult.Success<*>>(
                bundle.sessionManager.login("t.nowak", "Pass123!", companySlug = "  JustDoneIt ")
            )
            assertTrue(capturedBodies["/api/v1/auth/login"].orEmpty().contains(""""companySlug":"justdoneit""""))
            assertEquals(0, clearedCount)

            // Same userId in a different company MUST still fire session-cleared listeners
            nextCompanyId = "c-budmax"
            assertIs<ApiResult.Success<*>>(
                bundle.sessionManager.login("t.nowak", "Pass123!", companySlug = "budmax")
            )
            assertEquals(1, clearedCount)

            assertIs<ApiResult.Success<*>>(
                bundle.sessionManager.forgotPassword("t.nowak@budmax.pl", companySlug = "  BudMax ")
            )
            assertTrue(
                capturedBodies["/api/v1/auth/forgot-password"].orEmpty().contains(""""companySlug":"budmax"""")
            )

            assertIs<ApiResult.Success<*>>(
                bundle.sessionManager.confirmPasswordReset(
                    identifier = "t.nowak@budmax.pl",
                    code = "A7K9-M2P4",
                    newPassword = "NewPassword123!",
                    companySlug = "  BudMax "
                )
            )
            assertTrue(
                capturedBodies["/api/v1/auth/reset-password/confirm"].orEmpty().contains(""""companySlug":"budmax"""")
            )
        }
    }

    private fun userJson(mustChangePassword: Boolean, isActive: Boolean = true): String = """
        {
          "id": "550e8400-e29b-41d4-a716-446655440000",
          "username": "t.nowak",
          "fullName": "Tomasz Nowak",
          "email": "t.nowak@justdoneit.pl",
          "phone": "+48500800002",
          "specialization": "Glazurnik",
          "role": "WORKER",
          "mustChangePassword": $mustChangePassword,
          "isActive": $isActive
        }
    """.trimIndent()

    private fun jsonHeaders() =
        headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private fun problemHeaders() =
        headersOf(HttpHeaders.ContentType, ContentType.Application.ProblemJson.toString())

    private companion object {
        const val BASE_URL = "https://api.justdoneit.pl/api/v1"
    }
}

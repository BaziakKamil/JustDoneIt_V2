/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.viewmodel

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import pl.kamilbaziak.justdoneit.auth.AuthSessionFactory
import pl.kamilbaziak.justdoneit.auth.SessionState
import pl.kamilbaziak.justdoneit.model.AuthTokens
import pl.kamilbaziak.justdoneit.network.ApiClientConfig
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.error_login_invalid_credentials
import justdoneit.shared.generated.resources.forgot_password_validation_company_slug
import justdoneit.shared.generated.resources.login_validation_company_slug_empty
import pl.kamilbaziak.justdoneit.security.InMemoryCompanySlugStorage
import pl.kamilbaziak.justdoneit.security.InMemoryTokenStorage
import pl.kamilbaziak.justdoneit.ui.common.UiText
import pl.kamilbaziak.justdoneit.ui.theme.InMemoryThemePreferenceStorage
import pl.kamilbaziak.justdoneit.ui.theme.ThemeMode

@OptIn(ExperimentalCoroutinesApi::class)
class AuthUiFlowTest {

    private val testDispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun loginViewModelHandles401Neutral429RateLimitAndRedactsToString() = runTest(testDispatcher) {
        var mode = "401"
        val engine = testMockEngine { request ->
            if (request.method == HttpMethod.Post && request.url.encodedPath == "/api/v1/auth/login") {
                when (mode) {
                    "401" -> respond(
                        content = """{"status":401,"title":"Unauthorized","code":"INVALID_CREDENTIALS","detail":"Bad credentials"}""",
                        status = HttpStatusCode.Unauthorized,
                        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.ProblemJson.toString())
                    )
                    "429" -> respond(
                        content = """{"status":429,"title":"Too Many Requests","code":"TOO_MANY_REQUESTS","detail":"Rate limited"}""",
                        status = HttpStatusCode.TooManyRequests,
                        headers = headersOf(
                            HttpHeaders.ContentType to listOf(ContentType.Application.ProblemJson.toString()),
                            HttpHeaders.RetryAfter to listOf("12")
                        )
                    )
                    else -> respond(
                        content = """{"accessToken":"at-1","refreshToken":"rt-1","expiresInSeconds":900,"user":{"id":"u-1","username":"t.nowak","fullName":"Tomasz Nowak","specialization":"Tiler","role":"WORKER","mustChangePassword":false,"isActive":true}}""",
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                    )
                }
            } else {
                error("Unexpected request: ${request.method} ${request.url}")
            }
        }
        val bundle = AuthSessionFactory.create(
            config = ApiClientConfig("https://api.justdoneit.test/api/v1"),
            tokenStorage = InMemoryTokenStorage(),
            engine = engine
        )
        try {
            val slugStorage = InMemoryCompanySlugStorage()
            val vm = LoginViewModel(bundle.sessionManager, slugStorage, enableRateLimitTicker = false)
            vm.onCompanySlugChanged("  JustDoneIt ")
            vm.onUsernameChanged("  T.Nowak ")
            vm.onPasswordChanged("WrongPass123!")

            val redacted = vm.uiState.value.toString()
            assertFalse(redacted.contains("JustDoneIt"))
            assertFalse(redacted.contains("T.Nowak"))
            assertFalse(redacted.contains("WrongPass123!"))

            vm.submit()
            advanceUntilIdle()
            assertEquals(
                Res.string.error_login_invalid_credentials,
                assertIs<UiText.StringResourceText>(vm.uiState.value.errorMessage).resource
            )
            assertEquals("WrongPass123!", vm.uiState.value.password)
            assertEquals("", slugStorage.lastCompanySlug.value)

            mode = "429"
            vm.submit()
            advanceUntilIdle()
            assertEquals(12L, vm.uiState.value.rateLimitRemainingSeconds)
            assertFalse(vm.uiState.value.canSubmit)
            assertEquals("", slugStorage.lastCompanySlug.value)

            val successVm = LoginViewModel(bundle.sessionManager, slugStorage, enableRateLimitTicker = false)
            mode = "200"
            successVm.onCompanySlugChanged("  JustDoneIt ")
            successVm.onUsernameChanged("T.Nowak")
            successVm.onPasswordChanged("CorrectPass123!")
            successVm.submit()
            advanceUntilIdle()

            assertEquals("", successVm.uiState.value.password)
            assertNull(successVm.uiState.value.errorMessage)
            assertEquals("justdoneit", slugStorage.lastCompanySlug.value)
            assertIs<SessionState.Authenticated>(bundle.sessionManager.sessionState.value)
        } finally {
            bundle.close()
            engine.close()
        }
    }

    @Test
    fun loginViewModelClampsAbnormalRetryAfterAndTicksDownWhenEnabled() = runTest(testDispatcher) {
        val engine = testMockEngine { _ ->
            respond(
                content = """{"status":429,"title":"Too Many Requests","code":"TOO_MANY_REQUESTS"}""",
                status = HttpStatusCode.TooManyRequests,
                headers = headersOf(
                    HttpHeaders.ContentType to listOf(ContentType.Application.ProblemJson.toString()),
                    HttpHeaders.RetryAfter to listOf("99999")
                )
            )
        }
        val bundle = AuthSessionFactory.create(
            config = ApiClientConfig("https://api.justdoneit.test/api/v1"),
            tokenStorage = InMemoryTokenStorage(),
            engine = engine
        )
        try {
            val vm = LoginViewModel(
                sessionManager = bundle.sessionManager,
                companySlugStorage = InMemoryCompanySlugStorage(),
                enableRateLimitTicker = true,
                timeSource = testScheduler.timeSource
            )
            vm.onCompanySlugChanged("justdoneit")
            vm.onUsernameChanged("t.nowak")
            vm.onPasswordChanged("WrongPass123!")
            vm.submit()
            testScheduler.runCurrent()
            // Clamped to 900s max
            assertEquals(900L, vm.uiState.value.rateLimitRemainingSeconds)
            testScheduler.advanceTimeBy(1_000L)
            testScheduler.runCurrent()
            assertEquals(899L, vm.uiState.value.rateLimitRemainingSeconds)
            advanceUntilIdle()
            assertEquals(0L, vm.uiState.value.rateLimitRemainingSeconds)
        } finally {
            bundle.close()
            engine.close()
        }
    }

    @Test
    fun passwordRecoveryViewModelRunsTwoStepFlowRedactsToStringAndClearsOnExit() = runTest(testDispatcher) {
        var confirmShouldFail = true
        val engine = testMockEngine { request ->
            when {
                request.method == HttpMethod.Post && request.url.encodedPath == "/api/v1/auth/forgot-password" ->
                    respond(
                        content = """{"message":"Jeśli podane dane są przypisane do konta, wysłaliśmy kod."}""",
                        status = HttpStatusCode.Accepted,
                        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                    )
                request.method == HttpMethod.Post && request.url.encodedPath == "/api/v1/auth/reset-password/confirm" ->
                    if (confirmShouldFail) {
                        respond(
                            content = """{"status":400,"title":"Bad Request","code":"INVALID_RESET_CODE","detail":"Invalid code"}""",
                            status = HttpStatusCode.BadRequest,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.ProblemJson.toString())
                        )
                    } else {
                        respond(content = "", status = HttpStatusCode.NoContent)
                    }
                else -> error("Unexpected request: ${request.method} ${request.url}")
            }
        }
        val bundle = AuthSessionFactory.create(
            config = ApiClientConfig("https://api.justdoneit.test/api/v1"),
            tokenStorage = InMemoryTokenStorage(),
            engine = engine
        )
        try {
            val slugStorage = InMemoryCompanySlugStorage("justdoneit")
            val vm = PasswordRecoveryViewModel(bundle.sessionManager, slugStorage)
            advanceUntilIdle()
            assertEquals("justdoneit", vm.uiState.value.companySlug)
            vm.onIdentifierChanged("jan@firma.pl")
            vm.submitForgotPassword()
            advanceUntilIdle()

            assertTrue(vm.uiState.value.requestSubmitted)
            assertNotNull(vm.uiState.value.requestConfirmationMessage)

            vm.onResetCodeChanged("ab2cdef3")
            assertEquals("AB2C-DEF3", vm.uiState.value.resetCode)
            vm.onNewPasswordChanged("NewStrongPass123!")
            vm.onConfirmPasswordChanged("NewStrongPass123!")
            assertTrue(vm.uiState.value.canConfirmReset)

            val redacted = vm.uiState.value.toString()
            assertFalse(redacted.contains("justdoneit"))
            assertFalse(redacted.contains("jan@firma.pl"))
            assertFalse(redacted.contains("AB2C-DEF3"))
            assertFalse(redacted.contains("NewStrongPass123!"))

            vm.submitConfirmReset()
            advanceUntilIdle()
            assertNotNull(vm.uiState.value.confirmError)
            assertFalse(vm.uiState.value.resetCompleted)
            assertEquals("AB2C-DEF3", vm.uiState.value.resetCode)

            confirmShouldFail = false
            vm.submitConfirmReset()
            advanceUntilIdle()
            assertTrue(vm.uiState.value.resetCompleted)
            assertEquals("justdoneit", vm.uiState.value.companySlug)
            assertEquals("", vm.uiState.value.identifier)
            assertEquals("", vm.uiState.value.resetCode)
            assertEquals("", vm.uiState.value.newPassword)
            assertEquals("", vm.uiState.value.confirmPassword)

            vm.onCompanySlugChanged("budmax")
            vm.onIdentifierChanged("other@firma.pl")
            vm.clear()
            assertEquals("justdoneit", vm.uiState.value.companySlug)
            assertEquals("", vm.uiState.value.identifier)
        } finally {
            bundle.close()
            engine.close()
        }
    }

    @Test
    fun changePasswordViewModelClearsFieldsAfterSuccessAndRedactsToString() = runTest(testDispatcher) {
        val engine = testMockEngine { request ->
            when {
                request.method == HttpMethod.Post && request.url.encodedPath == "/api/v1/auth/login" -> respond(
                    content = """{"accessToken":"at-temp","refreshToken":"rt-temp","expiresInSeconds":900,"user":{"id":"u-1","username":"t.nowak","fullName":"Tomasz Nowak","specialization":"Tiler","role":"WORKER","mustChangePassword":true,"isActive":true}}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
                request.method == HttpMethod.Post && request.url.encodedPath == "/api/v1/auth/change-password" -> respond(
                    content = """{"accessToken":"at-new","refreshToken":"rt-new","expiresInSeconds":900}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
                request.method == HttpMethod.Get && request.url.encodedPath == "/api/v1/me" -> respond(
                    content = """{"id":"u-1","username":"t.nowak","fullName":"Tomasz Nowak","specialization":"Tiler","role":"WORKER","mustChangePassword":false,"isActive":true}""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
                else -> error("Unexpected request: ${request.method} ${request.url}")
            }
        }
        val bundle = AuthSessionFactory.create(
            config = ApiClientConfig("https://api.justdoneit.test/api/v1"),
            tokenStorage = InMemoryTokenStorage(),
            engine = engine
        )
        try {
            bundle.sessionManager.login("t.nowak", "TempPass123!")
            assertIs<SessionState.MustChangePassword>(bundle.sessionManager.sessionState.value)

            val vm = ChangePasswordViewModel(bundle.sessionManager)
            vm.onCurrentPasswordChanged("TempPass123!")
            vm.onNewPasswordChanged("NewStrongPass123!")
            vm.onConfirmPasswordChanged("NewStrongPass123!")
            assertTrue(vm.uiState.value.canSubmit)
            assertFalse(vm.uiState.value.toString().contains("NewStrongPass123!"))

            vm.submit()
            advanceUntilIdle()

            assertTrue(vm.uiState.value.succeeded)
            assertEquals("", vm.uiState.value.currentPassword)
            assertEquals("", vm.uiState.value.newPassword)
            assertEquals("", vm.uiState.value.confirmPassword)
            assertIs<SessionState.Authenticated>(bundle.sessionManager.sessionState.value)
        } finally {
            bundle.close()
            engine.close()
        }
    }

    @Test
    fun sessionViewModelAndProfileViewModelHandleRestoreThemeAndLogout() = runTest(testDispatcher) {
        val tokenStorage = InMemoryTokenStorage()
        tokenStorage.save(AuthTokens("at-old", "rt-old", 900))
        val themeStorage = InMemoryThemePreferenceStorage(ThemeMode.SYSTEM)
        var failMe = true
        val engine = testMockEngine { request ->
            when {
                request.url.encodedPath == "/api/v1/me" -> {
                    if (failMe) {
                        respond(
                            content = """{"status":503,"title":"Service Unavailable"}""",
                            status = HttpStatusCode.ServiceUnavailable,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.ProblemJson.toString())
                        )
                    } else {
                        respond(
                            content = """{"id":"u-1","username":"t.nowak","fullName":"Tomasz Nowak","specialization":"Tiler","role":"WORKER","mustChangePassword":false,"isActive":true}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                        )
                    }
                }
                request.method == HttpMethod.Post && request.url.encodedPath == "/api/v1/auth/logout" ->
                    respond(content = "", status = HttpStatusCode.NoContent)
                else -> error("Unexpected request: ${request.method} ${request.url}")
            }
        }
        val bundle = AuthSessionFactory.create(
            config = ApiClientConfig("https://api.justdoneit.test/api/v1"),
            tokenStorage = tokenStorage,
            engine = engine
        )
        try {
            val sessionVm = SessionViewModel(bundle.sessionManager, autoRestore = false)
            assertTrue(sessionVm.consumeSessionExpiredNotice())
            assertFalse(sessionVm.consumeSessionExpiredNotice())

            val authStore = sessionVm.viewModelStoreFor("auth-SIGNED_OUT")
            assertSame(authStore, sessionVm.viewModelStoreFor("auth-SIGNED_OUT"))
            val userStore = sessionVm.viewModelStoreFor("authenticated-u-1")
            assertNotSame(authStore, userStore)

            sessionVm.retryRestore()
            advanceUntilIdle()
            assertIs<SessionState.Loading>(sessionVm.sessionState.value)
            assertNotNull(sessionVm.restoreError.value)
            assertNotNull(tokenStorage.load())

            failMe = false
            sessionVm.retryRestore()
            advanceUntilIdle()
            assertNull(sessionVm.restoreError.value)
            assertIs<SessionState.Authenticated>(sessionVm.sessionState.value)
            // Transitioning to Authenticated resets the one-shot session-expired notice flag.
            assertTrue(sessionVm.consumeSessionExpiredNotice())

            val profileVm = ProfileViewModel(bundle.sessionManager, themeStorage)
            profileVm.setThemeMode(ThemeMode.DARK)
            advanceUntilIdle()
            assertEquals(ThemeMode.DARK, profileVm.themeMode.value)

            failMe = true
            profileVm.refreshProfile()
            advanceUntilIdle()
            assertNotNull(profileVm.errorMessage.value)

            failMe = false
            profileVm.refreshProfile()
            advanceUntilIdle()
            assertNull(profileVm.errorMessage.value)

            profileVm.logout()
            advanceUntilIdle()
            assertIs<SessionState.Unauthenticated>(bundle.sessionManager.sessionState.value)
        } finally {
            bundle.close()
            engine.close()
        }
    }

    @Test
    fun loginViewModelGuardsDoubleTapSynchronously() = runTest(testDispatcher) {
        var loginCalls = 0
        val engine = testMockEngine { _ ->
            loginCalls += 1
            respond(
                content = """{"status":401,"title":"Unauthorized","code":"INVALID_CREDENTIALS"}""",
                status = HttpStatusCode.Unauthorized,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.ProblemJson.toString())
            )
        }
        val bundle = AuthSessionFactory.create(
            config = ApiClientConfig("https://api.justdoneit.test/api/v1"),
            tokenStorage = InMemoryTokenStorage(),
            engine = engine
        )
        try {
            val vm = LoginViewModel(
                sessionManager = bundle.sessionManager,
                companySlugStorage = InMemoryCompanySlugStorage(),
                enableRateLimitTicker = false
            )
            vm.onCompanySlugChanged("justdoneit")
            vm.onUsernameChanged("t.nowak")
            vm.onPasswordChanged("WrongPass123!")
            vm.submit()
            vm.submit()
            advanceUntilIdle()
            assertEquals(1, loginCalls)
        } finally {
            bundle.close()
            engine.close()
        }
    }

    @Test
    fun loginViewModelPrefillsSlugPreservesManualEditAndSkipsSavingForSuperAdmin() = runTest(testDispatcher) {
        val slugStorage = InMemoryCompanySlugStorage()
        val engine = testMockEngine { _ ->
            respond(
                content = """{"accessToken":"at-sa","refreshToken":"rt-sa","expiresInSeconds":900,"user":{"id":"sa-1","username":"superadmin","fullName":"Platform Admin","specialization":"platform","role":"SUPER_ADMIN","mustChangePassword":false,"isActive":true}}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            )
        }
        val bundle = AuthSessionFactory.create(
            config = ApiClientConfig("https://api.justdoneit.test/api/v1"),
            tokenStorage = InMemoryTokenStorage(),
            engine = engine
        )
        try {
            val vm = LoginViewModel(bundle.sessionManager, slugStorage, enableRateLimitTicker = false)
            vm.submit()
            assertEquals(
                Res.string.login_validation_company_slug_empty,
                assertIs<UiText.StringResourceText>(vm.uiState.value.errorMessage).resource
            )

            // Manual edit wins over late storage emission
            vm.onCompanySlugChanged("krakremont")
            slugStorage.saveCompanySlug("budmax")
            advanceUntilIdle()
            assertEquals("krakremont", vm.uiState.value.companySlug)

            // SUPER_ADMIN login does not overwrite stored company slug
            vm.onUsernameChanged("superadmin")
            vm.onPasswordChanged("SuperPass123!")
            vm.submit()
            advanceUntilIdle()
            assertEquals("budmax", slugStorage.lastCompanySlug.value)
        } finally {
            bundle.close()
            engine.close()
        }
    }

    @Test
    fun loginViewModelWipesPasswordBeforePersistingAndSavesNonCancellably() = runTest(testDispatcher) {
        val saveStarted = kotlinx.coroutines.CompletableDeferred<Unit>()
        val releaseSave = kotlinx.coroutines.CompletableDeferred<Unit>()
        var savedSlug: String? = null
        val slowStorage = object : pl.kamilbaziak.justdoneit.security.CompanySlugStorage {
            private val flow = kotlinx.coroutines.flow.MutableStateFlow("")
            override val lastCompanySlug = flow
            override suspend fun saveCompanySlug(slug: String) {
                saveStarted.complete(Unit)
                releaseSave.await()
                savedSlug = slug
                flow.value = slug
            }
            override suspend fun clearCompanySlug() {
                flow.value = ""
            }
        }
        val engine = testMockEngine { _ ->
            respond(
                content = """{"accessToken":"at-1","refreshToken":"rt-1","expiresInSeconds":900,"user":{"id":"u-1","username":"t.nowak","fullName":"Tomasz Nowak","specialization":"Tiler","role":"WORKER","mustChangePassword":false,"isActive":true,"companyId":"company-1","companySlug":"budmax"}}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            )
        }
        val bundle = AuthSessionFactory.create(
            config = ApiClientConfig("https://api.justdoneit.test/api/v1"),
            tokenStorage = InMemoryTokenStorage(),
            engine = engine
        )
        try {
            val vm = LoginViewModel(
                sessionManager = bundle.sessionManager,
                companySlugStorage = slowStorage,
                enableRateLimitTicker = false
            )
            vm.onCompanySlugChanged("  BudMax ")
            vm.onUsernameChanged("t.nowak")
            vm.onPasswordChanged("StrongPass123!")
            vm.submit()
            testScheduler.runCurrent()

            assertTrue(saveStarted.isCompleted)
            // Password MUST already be wiped while saveCompanySlug is still in flight
            assertEquals("", vm.uiState.value.password)

            // Simulate AuthNavHost ViewModelStore teardown cancelling viewModelScope mid-save
            vm.onCompanySlugChanged("edited-ignored")
            releaseSave.complete(Unit)
            advanceUntilIdle()
            assertEquals("budmax", savedSlug)
        } finally {
            bundle.close()
            engine.close()
        }
    }

    @Test
    fun passwordRecoveryValidatesInputsAndGuardsDoubleTapOnConfirm() = runTest(testDispatcher) {
        var confirmCalls = 0
        val engine = testMockEngine { request ->
            if (request.url.encodedPath == "/api/v1/auth/reset-password/confirm") {
                confirmCalls += 1
                respond(
                    content = """{"status":400,"title":"Bad Request","code":"INVALID_RESET_CODE"}""",
                    status = HttpStatusCode.BadRequest,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.ProblemJson.toString())
                )
            } else {
                error("Unexpected request: ${request.method} ${request.url}")
            }
        }
        val bundle = AuthSessionFactory.create(
            config = ApiClientConfig("https://api.justdoneit.test/api/v1"),
            tokenStorage = InMemoryTokenStorage(),
            engine = engine
        )
        try {
            val vm = PasswordRecoveryViewModel(bundle.sessionManager, InMemoryCompanySlugStorage())
            vm.submitForgotPassword()
            assertEquals(
                Res.string.forgot_password_validation_company_slug,
                assertIs<UiText.StringResourceText>(vm.uiState.value.requestError).resource
            )

            vm.submitConfirmReset()
            assertEquals(
                Res.string.forgot_password_validation_company_slug,
                assertIs<UiText.StringResourceText>(vm.uiState.value.confirmError).resource
            )

            vm.onCompanySlugChanged("justdoneit")
            vm.submitForgotPassword()
            assertNotNull(vm.uiState.value.requestError)

            vm.submitConfirmReset()
            assertNotNull(vm.uiState.value.confirmError)

            vm.onIdentifierChanged("jan@firma.pl")
            vm.onResetCodeChanged("AB2C")
            vm.submitConfirmReset()
            assertNotNull(vm.uiState.value.confirmError)

            vm.onResetCodeChanged("AB2C-DEF3")
            vm.onNewPasswordChanged("short")
            vm.onConfirmPasswordChanged("short")
            vm.submitConfirmReset()
            assertNotNull(vm.uiState.value.confirmError)

            vm.onNewPasswordChanged("ValidStrongPass123!")
            vm.onConfirmPasswordChanged("ValidStrongPass123!")
            vm.submitConfirmReset()
            vm.submitConfirmReset()
            advanceUntilIdle()
            assertEquals(1, confirmCalls)
        } finally {
            bundle.close()
            engine.close()
        }
    }

    @Test
    fun changePasswordValidatesInputsAndPreservesFieldsOnFailure() = runTest(testDispatcher) {
        val engine = testMockEngine { _ ->
            respond(
                content = """{"status":400,"title":"Bad Request","code":"INVALID_CURRENT_PASSWORD"}""",
                status = HttpStatusCode.BadRequest,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.ProblemJson.toString())
            )
        }
        val bundle = AuthSessionFactory.create(
            config = ApiClientConfig("https://api.justdoneit.test/api/v1"),
            tokenStorage = InMemoryTokenStorage(),
            engine = engine
        )
        try {
            val vm = ChangePasswordViewModel(bundle.sessionManager)
            vm.submit()
            assertNotNull(vm.uiState.value.errorMessage)

            vm.onCurrentPasswordChanged("OldPass12345!")
            vm.onNewPasswordChanged("short")
            vm.onConfirmPasswordChanged("short")
            vm.submit()
            assertNotNull(vm.uiState.value.errorMessage)

            vm.onNewPasswordChanged("NewStrongPass123!")
            vm.onConfirmPasswordChanged("NewStrongPass123!")
            vm.submit()
            advanceUntilIdle()
            assertNotNull(vm.uiState.value.errorMessage)
            assertEquals("OldPass12345!", vm.uiState.value.currentPassword)
            assertEquals("NewStrongPass123!", vm.uiState.value.newPassword)
            assertFalse(vm.uiState.value.succeeded)
        } finally {
            bundle.close()
            engine.close()
        }
    }

    private fun testMockEngine(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData
    ): MockEngine = MockEngine(
        MockEngineConfig().apply {
            dispatcher = testDispatcher
            addHandler(handler)
        }
    )
}

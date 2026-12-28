package pl.kamilbaziak.justdoneit.ui.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiErrorCodes

class UiErrorMapperTest {

    @Test
    fun mapsLogin401AndNon401UserInactiveToNeutralPolishMessage() {
        val invalidCreds = ApiError.Http(
            statusCode = 401,
            code = ApiErrorCodes.INVALID_CREDENTIALS,
            title = "Unauthorized",
            detail = "Invalid credentials"
        )
        assertEquals("Nieprawidłowy login lub hasło.", invalidCreds.toPolishMessage(ErrorContext.LOGIN))

        // During login, USER_INACTIVE must stay neutral to avoid account enumeration
        val inactiveOnLogin = ApiError.Http(403, ApiErrorCodes.USER_INACTIVE, null, "Account disabled")
        assertEquals("Nieprawidłowy login lub hasło.", inactiveOnLogin.toPolishMessage(ErrorContext.LOGIN))

        val inactiveElsewhere = ApiError.Http(401, ApiErrorCodes.USER_INACTIVE, null, null)
        assertTrue(inactiveElsewhere.toPolishMessage(ErrorContext.GENERAL).contains("nieaktywne"))
    }

    @Test
    fun maps5xxAndForgotPasswordErrorsWithoutLeakingServerDetails() {
        val serverError = ApiError.Http(502, null, "Bad Gateway", "upstream nginx 10.0.0.1 failed")
        val msg = serverError.toPolishMessage(ErrorContext.GENERAL)
        assertTrue(msg.contains("chwilowo niedostępny"))
        assertFalse(msg.contains("nginx"))

        val forgotError = ApiError.Http(400, null, "Bad Request", "Internal detail")
        val forgotMsg = forgotError.toPolishMessage(ErrorContext.FORGOT_PASSWORD)
        assertFalse(forgotMsg.contains("Internal detail"))
    }

    @Test
    fun mapsRateLimit429WithAndWithoutRetryAfterSeconds() {
        val errorWithRetry = ApiError.Http(
            statusCode = 429,
            code = ApiErrorCodes.TOO_MANY_REQUESTS,
            title = "Too Many Requests",
            detail = null,
            retryAfterSeconds = 45L
        )
        assertTrue(errorWithRetry.toPolishMessage(ErrorContext.LOGIN).contains("45 s"))

        val errorNoRetry = ApiError.Http(429, ApiErrorCodes.TOO_MANY_REQUESTS, null, null, retryAfterSeconds = null)
        assertFalse(errorNoRetry.toPolishMessage(ErrorContext.LOGIN).contains("Odczekaj"))
    }

    @Test
    fun mapsDomainAuthCodesAndValidationErrors() {
        val resetCodeError = ApiError.Http(400, ApiErrorCodes.INVALID_RESET_CODE, null, null)
        assertTrue(resetCodeError.toPolishMessage(ErrorContext.CONFIRM_RESET).contains("5 błędnych"))

        val samePassError = ApiError.Http(400, ApiErrorCodes.NEW_PASSWORD_SAME_AS_CURRENT, null, null)
        assertEquals("Nowe hasło musi różnić się od aktualnego.", samePassError.toPolishMessage())

        val invalidCurrent = ApiError.Http(400, ApiErrorCodes.INVALID_CURRENT_PASSWORD, null, null)
        assertEquals("Aktualne hasło jest nieprawidłowe.", invalidCurrent.toPolishMessage())

        val mustChange = ApiError.Http(403, ApiErrorCodes.PASSWORD_CHANGE_REQUIRED, null, null)
        assertTrue(mustChange.toPolishMessage().contains("zmiana hasła"))

        val nonLogin401 = ApiError.Http(401, ApiErrorCodes.UNAUTHORIZED, null, null)
        assertTrue(nonLogin401.toPolishMessage(ErrorContext.GENERAL).contains("Sesja wygasła"))

        val validationWithField = ApiError.Http(
            statusCode = 400,
            code = ApiErrorCodes.VALIDATION_ERROR,
            title = "Bad Request",
            detail = "Validation failed",
            fieldErrors = mapOf("newPassword" to "Hasło jest za krótkie")
        )
        assertEquals("Hasło jest za krótkie", validationWithField.toPolishMessage())

        val validationNoField = ApiError.Http(
            statusCode = 400,
            code = ApiErrorCodes.VALIDATION_ERROR,
            title = "Bad Request",
            detail = null
        )
        assertEquals("Sprawdź poprawność wpisanych danych.", validationNoField.toPolishMessage())
    }

    @Test
    fun mapsNetworkSerializationAndUnexpectedErrorsWithoutLeakingDetails() {
        assertTrue(ApiError.Network("timeout").toPolishMessage().contains("Brak połączenia"))
        assertEquals("Otrzymano nieoczekiwaną odpowiedź z serwera.", ApiError.Serialization("json").toPolishMessage())
        assertTrue(ApiError.Unexpected("boom").toPolishMessage().contains("nieoczekiwany"))
    }
}

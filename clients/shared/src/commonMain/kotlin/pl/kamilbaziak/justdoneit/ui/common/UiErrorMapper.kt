package pl.kamilbaziak.justdoneit.ui.common

import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiErrorCodes

enum class ErrorContext {
    LOGIN,
    FORGOT_PASSWORD,
    CONFIRM_RESET,
    CHANGE_PASSWORD,
    SESSION_RESTORE,
    GENERAL
}

fun ApiError.toPolishMessage(context: ErrorContext = ErrorContext.GENERAL): String = when (this) {
    is ApiError.Http -> mapHttpError(context)
    is ApiError.Network -> "Brak połączenia z serwerem. Sprawdź zasięg i spróbuj ponownie."
    is ApiError.Serialization -> "Otrzymano nieoczekiwaną odpowiedź z serwera."
    is ApiError.Unexpected -> "Wystąpił nieoczekiwany błąd. Spróbuj ponownie."
}

private fun ApiError.Http.mapHttpError(context: ErrorContext): String = when {
    statusCode >= 500 ->
        "Serwer jest chwilowo niedostępny. Spróbuj ponownie za chwilę."

    statusCode == 429 || code == ApiErrorCodes.TOO_MANY_REQUESTS -> {
        val waitSuffix = retryAfterSeconds?.takeIf { it > 0 }?.let { " Odczekaj ${it} s." }.orEmpty()
        "Zbyt wiele prób.$waitSuffix Spróbuj ponownie za chwilę."
    }

    context == ErrorContext.LOGIN && (statusCode == 401 || code == ApiErrorCodes.INVALID_CREDENTIALS) ->
        "Nieprawidłowy login lub hasło."

    context != ErrorContext.LOGIN && code == ApiErrorCodes.USER_INACTIVE ->
        "Konto jest nieaktywne. Skontaktuj się z administratorem."

    code == ApiErrorCodes.INVALID_RESET_CODE ->
        "Nieprawidłowy lub wygasły kod resetu. Po 5 błędnych próbach kod jest unieważniany."

    code == ApiErrorCodes.INVALID_CURRENT_PASSWORD ->
        "Aktualne hasło jest nieprawidłowe."

    code == ApiErrorCodes.NEW_PASSWORD_SAME_AS_CURRENT ->
        "Nowe hasło musi różnić się od aktualnego."

    code == ApiErrorCodes.PASSWORD_CHANGE_REQUIRED ->
        "Wymagana jest zmiana hasła przed kontynuowaniem."

    context != ErrorContext.LOGIN && code == ApiErrorCodes.VALIDATION_ERROR ->
        fieldErrors.values.firstOrNull()
            ?: detail?.takeIf { it.isNotBlank() }
            ?: "Sprawdź poprawność wpisanych danych."

    statusCode == 401 || code == ApiErrorCodes.UNAUTHORIZED || code == ApiErrorCodes.INVALID_TOKEN ->
        "Sesja wygasła. Zaloguj się ponownie."

    context == ErrorContext.FORGOT_PASSWORD ->
        "Nie udało się przetworzyć żądania. Spróbuj ponownie za chwilę."

    context == ErrorContext.LOGIN ->
        "Nieprawidłowy login lub hasło."

    else -> detail?.takeIf { it.isNotBlank() } ?: "Wystąpił błąd (HTTP $statusCode)."
}

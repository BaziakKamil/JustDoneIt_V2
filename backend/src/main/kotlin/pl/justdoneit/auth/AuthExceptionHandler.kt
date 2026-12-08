package pl.justdoneit.auth

import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

@RestControllerAdvice(assignableTypes = [AuthController::class])
class AuthExceptionHandler {

    @ExceptionHandler(InvalidCredentialsException::class)
    fun handleInvalidCredentials(ex: InvalidCredentialsException): ProblemDetail =
        problem(HttpStatus.UNAUTHORIZED, AuthErrorCodes.INVALID_CREDENTIALS, ex.message ?: "Invalid credentials")

    @ExceptionHandler(InvalidTokenException::class)
    fun handleInvalidToken(ex: InvalidTokenException): ProblemDetail =
        problem(HttpStatus.UNAUTHORIZED, AuthErrorCodes.INVALID_TOKEN, ex.message ?: "Invalid or expired refresh token")

    @ExceptionHandler(InvalidCurrentPasswordException::class)
    fun handleInvalidCurrentPassword(ex: InvalidCurrentPasswordException): ProblemDetail =
        problem(
            HttpStatus.BAD_REQUEST,
            AuthErrorCodes.INVALID_CURRENT_PASSWORD,
            ex.message ?: "Current password is incorrect"
        )

    @ExceptionHandler(NewPasswordSameAsCurrentException::class)
    fun handleNewPasswordSameAsCurrent(ex: NewPasswordSameAsCurrentException): ProblemDetail =
        problem(
            HttpStatus.BAD_REQUEST,
            AuthErrorCodes.NEW_PASSWORD_SAME_AS_CURRENT,
            ex.message ?: "New password must differ from current password"
        )

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleValidation(ex: MethodArgumentNotValidException): ProblemDetail {
        val fieldErrors = ex.bindingResult.fieldErrors
            .sortedWith(compareBy({ it.field }, { it.defaultMessage.orEmpty() }))
            .groupBy({ it.field }, { it.defaultMessage ?: "Invalid value" })
            .mapValues { (_, messages) -> messages.first() }
        return problem(HttpStatus.BAD_REQUEST, AuthErrorCodes.VALIDATION_ERROR, "Validation failed").apply {
            setProperty("fieldErrors", fieldErrors)
        }
    }

    private fun problem(status: HttpStatus, code: String, detail: String): ProblemDetail =
        ProblemDetail.forStatusAndDetail(status, detail).apply {
            setProperty("code", code)
        }
}

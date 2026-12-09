package pl.justdoneit.shared

import org.springframework.http.HttpStatus

abstract class ApiException(
    val status: HttpStatus,
    val code: String,
    override val message: String
) : RuntimeException(message)

class TooManyRequestsException(
    val retryAfterSeconds: Long,
    message: String = "Too many failed login attempts. Please try again later."
) : ApiException(HttpStatus.TOO_MANY_REQUESTS, ErrorCodes.TOO_MANY_REQUESTS, message)

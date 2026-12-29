package pl.justdoneit.shared

import org.springframework.http.HttpStatus

abstract class ApiException(
    val status: HttpStatus,
    val code: String,
    override val message: String,
    val fieldErrors: Map<String, String>? = null
) : RuntimeException(message)

class TooManyRequestsException(
    val retryAfterSeconds: Long,
    message: String = "Too many failed login attempts. Please try again later."
) : ApiException(HttpStatus.TOO_MANY_REQUESTS, ErrorCodes.TOO_MANY_REQUESTS, message)

class ResourceNotFoundException(
    message: String = "Resource not found",
    code: String = ErrorCodes.NOT_FOUND
) : ApiException(HttpStatus.NOT_FOUND, code, message)

class ForbiddenException(
    message: String = "Access denied",
    code: String = ErrorCodes.FORBIDDEN
) : ApiException(HttpStatus.FORBIDDEN, code, message)

class ConflictException(
    code: String = ErrorCodes.CONFLICT,
    message: String
) : ApiException(HttpStatus.CONFLICT, code, message)

class ValidationException(
    fieldErrors: Map<String, String>,
    message: String = "Validation failed"
) : ApiException(HttpStatus.BAD_REQUEST, ErrorCodes.VALIDATION_ERROR, message, fieldErrors)

class BadRequestException(
    code: String,
    message: String,
    fieldErrors: Map<String, String>? = null
) : ApiException(HttpStatus.BAD_REQUEST, code, message, fieldErrors)

class UnsupportedMediaTypeException(
    code: String = ErrorCodes.UNSUPPORTED_MEDIA_TYPE,
    message: String
) : ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, code, message)

class PayloadTooLargeException(
    code: String = ErrorCodes.FILE_TOO_LARGE,
    message: String = "File exceeds maximum allowed size"
) : ApiException(HttpStatus.CONTENT_TOO_LARGE, code, message)

class PreconditionFailedException(
    message: String = "Resource version does not match If-Match precondition",
    code: String = ErrorCodes.PRECONDITION_FAILED
) : ApiException(HttpStatus.PRECONDITION_FAILED, code, message)

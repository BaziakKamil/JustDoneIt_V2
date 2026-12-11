package pl.justdoneit.shared

import jakarta.persistence.OptimisticLockException
import jakarta.servlet.http.HttpServletRequest
import jakarta.validation.ConstraintViolationException
import org.slf4j.LoggerFactory
import org.springframework.dao.PessimisticLockingFailureException
import org.springframework.orm.ObjectOptimisticLockingFailureException
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.authentication.AuthenticationTrustResolverImpl
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.firewall.RequestRejectedException
import org.springframework.web.HttpMediaTypeNotAcceptableException
import org.springframework.web.HttpMediaTypeNotSupportedException
import org.springframework.web.HttpRequestMethodNotSupportedException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.MissingServletRequestParameterException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.HandlerMethodValidationException
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import org.springframework.web.multipart.MaxUploadSizeExceededException
import org.springframework.web.multipart.MultipartException
import org.springframework.web.multipart.support.MissingServletRequestPartException
import org.springframework.web.servlet.resource.NoResourceFoundException

@RestControllerAdvice
class GlobalExceptionHandler {

    private val log = LoggerFactory.getLogger(javaClass)
    private val trustResolver = AuthenticationTrustResolverImpl()

    @ExceptionHandler(TooManyRequestsException::class)
    fun handleTooManyRequests(
        ex: TooManyRequestsException,
        request: HttpServletRequest
    ): ResponseEntity<ProblemDetail> {
        val body = ProblemDetails.create(ex.status, ex.code, ex.message, request)
        return ResponseEntity.status(ex.status)
            .header(HttpHeaders.RETRY_AFTER, ex.retryAfterSeconds.toString())
            .contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(body)
    }

    @ExceptionHandler(ApiException::class)
    fun handleApiException(
        ex: ApiException,
        request: HttpServletRequest
    ): ResponseEntity<ProblemDetail> =
        response(ex.status, ex.code, ex.message, request, ex.fieldErrors)

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleMethodArgumentNotValid(
        ex: MethodArgumentNotValidException,
        request: HttpServletRequest
    ): ResponseEntity<ProblemDetail> {
        val fieldErrors = ex.bindingResult.fieldErrors
            .sortedWith(compareBy({ it.field }, { it.defaultMessage.orEmpty() }))
            .groupBy({ it.field }, { it.defaultMessage ?: "Invalid value" })
            .mapValues { (_, messages) -> messages.first() }
        return response(HttpStatus.BAD_REQUEST, ErrorCodes.VALIDATION_ERROR, "Validation failed", request, fieldErrors)
    }

    @ExceptionHandler(HandlerMethodValidationException::class)
    fun handleMethodValidation(
        ex: HandlerMethodValidationException,
        request: HttpServletRequest
    ): ResponseEntity<ProblemDetail> {
        val fieldErrors = ex.parameterValidationResults
            .flatMap { result ->
                val name = result.methodParameter.parameterName ?: "parameter"
                result.resolvableErrors.map { name to (it.defaultMessage ?: "Invalid value") }
            }
            .sortedWith(compareBy({ it.first }, { it.second }))
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, messages) -> messages.first() }
        return response(HttpStatus.BAD_REQUEST, ErrorCodes.VALIDATION_ERROR, "Validation failed", request, fieldErrors)
    }

    @ExceptionHandler(ConstraintViolationException::class)
    fun handleConstraintViolation(
        ex: ConstraintViolationException,
        request: HttpServletRequest
    ): ResponseEntity<ProblemDetail> {
        val fieldErrors = ex.constraintViolations
            .sortedWith(compareBy({ it.propertyPath.toString() }, { it.message.orEmpty() }))
            .groupBy({ it.propertyPath.toString() }, { it.message ?: "Invalid value" })
            .mapValues { (_, messages) -> messages.first() }
        return response(HttpStatus.BAD_REQUEST, ErrorCodes.VALIDATION_ERROR, "Validation failed", request, fieldErrors)
    }

    @ExceptionHandler(MissingServletRequestParameterException::class)
    fun handleMissingParameter(
        ex: MissingServletRequestParameterException,
        request: HttpServletRequest
    ): ResponseEntity<ProblemDetail> =
        response(
            HttpStatus.BAD_REQUEST,
            ErrorCodes.VALIDATION_ERROR,
            "Validation failed",
            request,
            mapOf(ex.parameterName to "Required parameter is missing")
        )

    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun handleNotReadable(
        ex: HttpMessageNotReadableException,
        request: HttpServletRequest
    ): ResponseEntity<ProblemDetail> {
        var cause: Throwable? = ex.cause
        while (cause != null) {
            if (cause is PayloadTooLargeException) {
                return handleApiException(cause, request)
            }
            cause = cause.cause
        }
        return response(HttpStatus.BAD_REQUEST, ErrorCodes.MALFORMED_REQUEST, "Malformed request body", request)
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException::class)
    fun handleTypeMismatch(
        ex: MethodArgumentTypeMismatchException,
        request: HttpServletRequest
    ): ResponseEntity<ProblemDetail> {
        val fieldErrors = mapOf(ex.name to "Invalid parameter format")
        return response(HttpStatus.BAD_REQUEST, ErrorCodes.VALIDATION_ERROR, "Validation failed", request, fieldErrors)
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException::class)
    fun handleMethodNotSupported(
        ex: HttpRequestMethodNotSupportedException,
        request: HttpServletRequest
    ): ResponseEntity<ProblemDetail> =
        response(HttpStatus.METHOD_NOT_ALLOWED, ErrorCodes.METHOD_NOT_ALLOWED, "HTTP method not allowed", request)

    @ExceptionHandler(HttpMediaTypeNotSupportedException::class)
    fun handleMediaTypeNotSupported(
        ex: HttpMediaTypeNotSupportedException,
        request: HttpServletRequest
    ): ResponseEntity<ProblemDetail> =
        response(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ErrorCodes.UNSUPPORTED_MEDIA_TYPE, "Unsupported media type", request)

    @ExceptionHandler(NoResourceFoundException::class)
    fun handleNoResourceFound(
        ex: NoResourceFoundException,
        request: HttpServletRequest
    ): ResponseEntity<ProblemDetail> =
        response(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "Resource not found", request)

    @ExceptionHandler(AccessDeniedException::class)
    fun handleAccessDenied(
        ex: AccessDeniedException,
        request: HttpServletRequest
    ): ResponseEntity<ProblemDetail> {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication == null || trustResolver.isAnonymous(authentication)) {
            throw ex
        }
        return response(HttpStatus.FORBIDDEN, ErrorCodes.FORBIDDEN, "Access denied", request)
    }

    @ExceptionHandler(
        ObjectOptimisticLockingFailureException::class,
        OptimisticLockException::class,
        PessimisticLockingFailureException::class
    )
    fun handleConcurrencyLock(
        ex: Exception,
        request: HttpServletRequest
    ): ResponseEntity<ProblemDetail> =
        response(
            HttpStatus.CONFLICT,
            ErrorCodes.CONFLICT,
            "Resource was modified concurrently. Please retry.",
            request
        )

    @ExceptionHandler(MaxUploadSizeExceededException::class)
    fun handleMaxUploadSizeExceeded(
        ex: MaxUploadSizeExceededException,
        request: HttpServletRequest
    ): ResponseEntity<ProblemDetail> =
        response(
            HttpStatus.CONTENT_TOO_LARGE,
            ErrorCodes.FILE_TOO_LARGE,
            "Uploaded file exceeds the maximum allowed size of 15 MB",
            request
        )

    @ExceptionHandler(MissingServletRequestPartException::class)
    fun handleMissingServletRequestPart(
        ex: MissingServletRequestPartException,
        request: HttpServletRequest
    ): ResponseEntity<ProblemDetail> {
        val partName = ex.requestPartName
        return response(
            HttpStatus.BAD_REQUEST,
            ErrorCodes.VALIDATION_ERROR,
            "Missing required multipart part '$partName'",
            request,
            fieldErrors = mapOf(partName to "Required part is missing")
        )
    }

    @ExceptionHandler(HttpMediaTypeNotAcceptableException::class)
    fun handleMediaTypeNotAcceptable(
        ex: HttpMediaTypeNotAcceptableException,
        request: HttpServletRequest
    ): ResponseEntity<ProblemDetail> =
        response(HttpStatus.NOT_ACCEPTABLE, ErrorCodes.UNSUPPORTED_MEDIA_TYPE, "Requested media type is not acceptable", request)

    @ExceptionHandler(MultipartException::class)
    fun handleMultipartException(
        ex: MultipartException,
        request: HttpServletRequest
    ): ResponseEntity<ProblemDetail> =
        response(
            HttpStatus.BAD_REQUEST,
            ErrorCodes.MALFORMED_REQUEST,
            "Malformed multipart request",
            request
        )

    @ExceptionHandler(RequestRejectedException::class)
    fun handleRequestRejected(
        ex: RequestRejectedException,
        request: HttpServletRequest
    ): ResponseEntity<ProblemDetail> =
        response(
            HttpStatus.BAD_REQUEST,
            ErrorCodes.MALFORMED_REQUEST,
            "Request contains rejected characters or headers",
            request
        )

    @ExceptionHandler(Exception::class)
    fun handleUnexpected(
        ex: Exception,
        request: HttpServletRequest
    ): ResponseEntity<ProblemDetail> {
        log.error("Unhandled exception for {} {}", request.method, request.requestURI, ex)
        return response(
            HttpStatus.INTERNAL_SERVER_ERROR,
            ErrorCodes.INTERNAL_ERROR,
            "An unexpected error occurred",
            request
        )
    }

    private fun response(
        status: HttpStatus,
        code: String,
        detail: String,
        request: HttpServletRequest,
        fieldErrors: Map<String, String>? = null
    ): ResponseEntity<ProblemDetail> =
        ResponseEntity.status(status)
            .contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(ProblemDetails.create(status, code, detail, request, fieldErrors))
}

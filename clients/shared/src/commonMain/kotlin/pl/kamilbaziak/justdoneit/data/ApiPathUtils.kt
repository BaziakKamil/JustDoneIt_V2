package pl.kamilbaziak.justdoneit.data

import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.parameter
import io.ktor.http.URLBuilder
import io.ktor.http.appendPathSegments
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiErrorCodes
import pl.kamilbaziak.justdoneit.network.ApiResult

internal const val DEFAULT_API_PAGE_SIZE = 20
internal const val HTTP_BAD_REQUEST = 400
internal const val HTTP_PAYLOAD_TOO_LARGE = 413

internal fun URLBuilder.appendValidatedSegments(vararg segments: String) {
    val validated = segments.map { segment ->
        val trimmed = segment.trim()
        require(trimmed.isNotEmpty()) { "URL path segment must not be blank" }
        require(trimmed != "." && trimmed != "..") {
            "URL path segment must not be a dot-segment"
        }
        require(trimmed.none { it == '\\' || it.isISOControl() }) {
            "URL path segment contains forbidden characters"
        }
        trimmed
    }
    appendPathSegments(validated, encodeSlash = true)
}

internal fun HttpRequestBuilder.applyPagination(
    page: Int?,
    size: Int?,
    sort: String?
) {
    page?.let { parameter("page", it) }
    size?.let { parameter("size", it) }
    sort?.trim()?.takeIf { it.isNotEmpty() }?.let { parameter("sort", it) }
}

internal fun String?.normalizedHeaderValue(): String? =
    this?.filterNot { it.isISOControl() }
        ?.trim()
        ?.takeIf { it.isNotEmpty() }

internal fun validationFailure(
    field: String,
    message: String,
    detail: String = message
): ApiResult.Failure = ApiResult.Failure(
    ApiError.Http(
        statusCode = HTTP_BAD_REQUEST,
        code = ApiErrorCodes.VALIDATION_ERROR,
        title = "Validation failed",
        detail = detail,
        fieldErrors = mapOf(field to message)
    )
)

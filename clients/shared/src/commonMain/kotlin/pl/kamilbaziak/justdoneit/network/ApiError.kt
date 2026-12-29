/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.network

import io.ktor.client.HttpClient
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.serialization.ContentConvertException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.io.IOException
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

@Serializable
data class ProblemDetailDto(
    val type: String? = null,
    val title: String? = null,
    val status: Int? = null,
    val detail: String? = null,
    val instance: String? = null,
    val code: String? = null,
    val fieldErrors: Map<String, String>? = null
)

sealed interface ApiError {
    data class Http(
        val statusCode: Int,
        val code: String?,
        val title: String?,
        val detail: String?,
        val fieldErrors: Map<String, String> = emptyMap(),
        val retryAfterSeconds: Long? = null
    ) : ApiError

    data class Network(val message: String?) : ApiError

    data class Serialization(val message: String?) : ApiError

    data class Unexpected(val message: String?) : ApiError
}

sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>
    data class Failure(val error: ApiError) : ApiResult<Nothing>
}

inline fun <T, R> ApiResult<T>.map(transform: (T) -> R): ApiResult<R> = when (this) {
    is ApiResult.Success -> ApiResult.Success(transform(data))
    is ApiResult.Failure -> this
}

inline fun <T> ApiResult<T>.onSuccess(action: (T) -> Unit): ApiResult<T> {
    if (this is ApiResult.Success) {
        action(data)
    }
    return this
}

inline fun <T> ApiResult<T>.onFailure(action: (ApiError) -> Unit): ApiResult<T> {
    if (this is ApiResult.Failure) {
        action(error)
    }
    return this
}

object ApiErrorMapper {
    suspend fun fromHttpResponse(
        response: HttpResponse,
        json: Json = DefaultApiJson
    ): ApiError.Http {
        val rawBody = try {
            response.bodyAsText().trim()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            ""
        }
        val problem = if (rawBody.isNotEmpty()) {
            runCatching { json.decodeFromString<ProblemDetailDto>(rawBody) }.getOrNull()
        } else {
            null
        }
        val retryAfterSeconds = response.headers[HttpHeaders.RetryAfter]
            ?.trim()
            ?.toLongOrNull()
            ?.takeIf { it >= 0L }

        return ApiError.Http(
            statusCode = response.status.value,
            code = problem?.code,
            title = problem?.title ?: response.status.description,
            detail = problem?.detail,
            fieldErrors = problem?.fieldErrors.orEmpty(),
            retryAfterSeconds = retryAfterSeconds
        )
    }

    fun fromThrowable(throwable: Throwable): ApiError {
        if (throwable is CancellationException) {
            throw throwable
        }
        return when (throwable) {
            is SerializationException,
            is ContentConvertException,
            is NoTransformationFoundException -> ApiError.Serialization("Response deserialization failed")
            is HttpRequestTimeoutException,
            is IOException -> ApiError.Network(throwable.message)
            else -> ApiError.Unexpected(throwable.message)
        }
    }
}

suspend inline fun <reified T> HttpClient.safeApiCall(
    json: Json = DefaultApiJson,
    block: HttpClient.() -> HttpResponse
): ApiResult<T> {
    val response = try {
        block()
    } catch (throwable: Throwable) {
        return ApiResult.Failure(ApiErrorMapper.fromThrowable(throwable))
    }

    if (!response.status.isSuccess()) {
        return ApiResult.Failure(ApiErrorMapper.fromHttpResponse(response, json))
    }

    return try {
        val body: T = if (T::class == Unit::class) {
            @Suppress("UNCHECKED_CAST")
            Unit as T
        } else {
            response.body()
        }
        ApiResult.Success(body)
    } catch (throwable: Throwable) {
        ApiResult.Failure(ApiErrorMapper.fromThrowable(throwable))
    }
}

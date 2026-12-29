/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.cancel
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole

class ApiClientAndErrorMappingTest {

    private suspend fun withMockClient(
        baseUrl: String = DEFAULT_BASE_URL,
        allowCleartextHttp: Boolean = false,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
        block: suspend (HttpClient) -> Unit
    ) {
        val engine = MockEngine(handler)
        val client = HttpClientFactory.create(
            config = ApiClientConfig(baseUrl = baseUrl, allowCleartextHttp = allowCleartextHttp),
            engine = engine
        )
        try {
            block(client)
        } finally {
            client.close()
            engine.close()
        }
    }

    @Test
    fun parsesSuccessfulJsonResponseAndNormalizesBaseUrl() = runTest {
        var capturedUrl: String? = null
        var capturedAccept: List<String>? = null

        withMockClient(
            baseUrl = "https://api.justdoneit.pl/api/v1///",
            handler = { request ->
                capturedUrl = request.url.toString()
                capturedAccept = request.headers.getAll(HttpHeaders.Accept)
                respond(
                    content = """
                        {
                          "id": "u-1",
                          "username": "j.kowalski",
                          "fullName": "Jan Kowalski",
                          "email": "jan@justdoneit.pl",
                          "phone": "+48500100200",
                          "specialization": "Hydraulik",
                          "role": "WORKER",
                          "mustChangePassword": false,
                          "isActive": true
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
            }
        ) { client ->
            val result: ApiResult<UserProfile> = client.safeApiCall { get("me") }

            val success = assertIs<ApiResult.Success<UserProfile>>(result)
            assertEquals("https://api.justdoneit.pl/api/v1/me", capturedUrl)
            val acceptHeader = capturedAccept.orEmpty().joinToString(",")
            assertTrue(acceptHeader.contains(ContentType.Application.Json.toString()))
            assertTrue(acceptHeader.contains(ContentType.Application.ProblemJson.toString()))
            assertEquals(UserRole.WORKER, success.data.role)
        }
    }

    @Test
    fun handlesNoContentResponseForUnitResult() = runTest {
        withMockClient(
            baseUrl = "$DEFAULT_BASE_URL/",
            handler = { respond(content = "", status = HttpStatusCode.NoContent) }
        ) { client ->
            val result: ApiResult<Unit> = client.safeApiCall { delete("projects/1/attachments/2") }
            assertEquals(ApiResult.Success(Unit), result)
        }
    }

    @Test
    fun mapsRfc9457ValidationProblemDetail() = runTest {
        withMockClient(
            handler = {
                respond(
                    content = """
                        {
                          "type": "about:blank",
                          "title": "Bad Request",
                          "status": 400,
                          "detail": "Validation failed",
                          "instance": "/api/v1/projects",
                          "code": "VALIDATION_ERROR",
                          "fieldErrors": {
                            "title": "Title is required",
                            "supervisorId": "Supervisor is required"
                          }
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.BadRequest,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.ProblemJson.toString())
                )
            }
        ) { client ->
            val result: ApiResult<UserProfile> = client.safeApiCall { get("projects") }

            val failure = assertIs<ApiResult.Failure>(result)
            val httpError = assertIs<ApiError.Http>(failure.error)
            assertEquals(400, httpError.statusCode)
            assertEquals("VALIDATION_ERROR", httpError.code)
            assertEquals("Validation failed", httpError.detail)
            assertEquals(
                mapOf(
                    "title" to "Title is required",
                    "supervisorId" to "Supervisor is required"
                ),
                httpError.fieldErrors
            )
            assertNull(httpError.retryAfterSeconds)
        }
    }

    @Test
    fun preservesProblemDetailWhenFieldErrorsIsExplicitlyNull() = runTest {
        withMockClient(
            handler = {
                respond(
                    content = """
                        {
                          "title": "Conflict",
                          "status": 409,
                          "detail": "Project is closed",
                          "code": "PROJECT_CLOSED",
                          "fieldErrors": null
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.Conflict,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.ProblemJson.toString())
                )
            }
        ) { client ->
            val result: ApiResult<Unit> = client.safeApiCall { get("projects/1") }

            val failure = assertIs<ApiResult.Failure>(result)
            val httpError = assertIs<ApiError.Http>(failure.error)
            assertEquals(409, httpError.statusCode)
            assertEquals("PROJECT_CLOSED", httpError.code)
            assertEquals("Project is closed", httpError.detail)
            assertEquals(emptyMap(), httpError.fieldErrors)
        }
    }

    @Test
    fun usesAuthoritativeHttpStatusOverMismatchedProblemDetailStatus() = runTest {
        withMockClient(
            handler = {
                respond(
                    content = """
                        {
                          "title": "Unauthorized",
                          "status": 200,
                          "detail": "Invalid credentials",
                          "code": "UNAUTHORIZED"
                        }
                    """.trimIndent(),
                    status = HttpStatusCode.Unauthorized,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.ProblemJson.toString())
                )
            }
        ) { client ->
            val result: ApiResult<Unit> = client.safeApiCall { get("me") }

            val failure = assertIs<ApiResult.Failure>(result)
            val httpError = assertIs<ApiError.Http>(failure.error)
            assertEquals(401, httpError.statusCode)
            assertEquals("UNAUTHORIZED", httpError.code)
        }
    }

    @Test
    fun extractsNonNegativeRetryAfterAndIgnoresInvalidValues() = runTest {
        withMockClient(
            handler = {
                respond(
                    content = """{"code": "TOO_MANY_REQUESTS", "detail": "Slow down"}""",
                    status = HttpStatusCode.TooManyRequests,
                    headers = headersOf(
                        HttpHeaders.ContentType to listOf(ContentType.Application.ProblemJson.toString()),
                        HttpHeaders.RetryAfter to listOf("900")
                    )
                )
            }
        ) { client ->
            val failure = assertIs<ApiResult.Failure>(client.safeApiCall<Unit> { get("auth/login") })
            val httpError = assertIs<ApiError.Http>(failure.error)
            assertEquals(429, httpError.statusCode)
            assertEquals("TOO_MANY_REQUESTS", httpError.code)
            assertEquals(900L, httpError.retryAfterSeconds)
        }

        withMockClient(
            handler = {
                respond(
                    content = """{"code": "TOO_MANY_REQUESTS"}""",
                    status = HttpStatusCode.TooManyRequests,
                    headers = headersOf(HttpHeaders.RetryAfter, "-5")
                )
            }
        ) { client ->
            val failure = assertIs<ApiResult.Failure>(client.safeApiCall<Unit> { get("auth/login") })
            assertNull(assertIs<ApiError.Http>(failure.error).retryAfterSeconds)
        }

        withMockClient(
            handler = {
                respond(
                    content = """{"code": "TOO_MANY_REQUESTS"}""",
                    status = HttpStatusCode.TooManyRequests,
                    headers = headersOf(HttpHeaders.RetryAfter, "Wed, 21 Oct 2026 07:28:00 GMT")
                )
            }
        ) { client ->
            val failure = assertIs<ApiResult.Failure>(client.safeApiCall<Unit> { get("auth/login") })
            assertNull(assertIs<ApiError.Http>(failure.error).retryAfterSeconds)
        }
    }

    @Test
    fun fallsBackSafelyWhenErrorBodyIsHtmlOrEmpty() = runTest {
        withMockClient(
            handler = {
                respond(
                    content = "<html><body>502 Bad Gateway</body></html>",
                    status = HttpStatusCode.BadGateway,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Text.Html.toString())
                )
            }
        ) { client ->
            val failure = assertIs<ApiResult.Failure>(client.safeApiCall<Unit> { get("me") })
            val httpError = assertIs<ApiError.Http>(failure.error)
            assertEquals(502, httpError.statusCode)
            assertNull(httpError.code)
            assertEquals("Bad Gateway", httpError.title)
            assertNull(httpError.detail)
        }

        withMockClient(
            handler = { respond(content = "", status = HttpStatusCode.InternalServerError) }
        ) { client ->
            val failure = assertIs<ApiResult.Failure>(client.safeApiCall<Unit> { get("me") })
            val httpError = assertIs<ApiError.Http>(failure.error)
            assertEquals(500, httpError.statusCode)
            assertNull(httpError.code)
            assertNull(httpError.detail)
        }
    }

    @Test
    fun mapsNetworkTimeoutSerializationAndUnexpectedExceptions() = runTest {
        withMockClient(
            handler = { throw IOException("No internet connection") }
        ) { client ->
            val failure = assertIs<ApiResult.Failure>(client.safeApiCall<UserProfile> { get("me") })
            assertIs<ApiError.Network>(failure.error)
        }

        assertIs<ApiError.Network>(
            ApiErrorMapper.fromThrowable(HttpRequestTimeoutException("https://api.justdoneit.pl/api/v1/me", 30_000L))
        )
        assertIs<ApiError.Unexpected>(
            ApiErrorMapper.fromThrowable(IllegalStateException("Unexpected bug"))
        )

        withMockClient(
            handler = {
                respond(
                    content = """{"accessToken":"super-secret-jwt", invalid json""",
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
            }
        ) { client ->
            val failure = assertIs<ApiResult.Failure>(client.safeApiCall<UserProfile> { get("me") })
            val serError = assertIs<ApiError.Serialization>(failure.error)
            assertEquals("Response deserialization failed", serError.message)
            assertEquals(false, serError.message?.contains("super-secret-jwt"))
        }
    }

    @Test
    fun rethrowsCancellationExceptionDuringRequestAndErrorBodyRead() = runTest {
        withMockClient(
            handler = { throw CancellationException("Cancelled during request") }
        ) { client ->
            assertFailsWith<CancellationException> {
                client.safeApiCall<UserProfile> { get("me") }
            }
        }

        withMockClient(
            handler = {
                val cancelledChannel = ByteChannel(autoFlush = true).apply {
                    cancel(CancellationException("Cancelled during error body read"))
                }
                respond(
                    content = cancelledChannel,
                    status = HttpStatusCode.InternalServerError
                )
            }
        ) { client ->
            assertFailsWith<CancellationException> {
                client.safeApiCall<UserProfile> { get("me") }
            }
        }
    }

    @Test
    fun validatesApiClientConfigStrictly() {
        assertFailsWith<IllegalArgumentException> {
            ApiClientConfig(baseUrl = "ftp://example.com")
        }
        assertFailsWith<IllegalArgumentException> {
            ApiClientConfig(baseUrl = "http://10.0.2.2:8080/api/v1")
        }
        assertEquals(
            "http://10.0.2.2:8080/api/v1/",
            ApiClientConfig(baseUrl = "http://10.0.2.2:8080/api/v1", allowCleartextHttp = true).normalizedBaseUrl
        )
        assertFailsWith<IllegalArgumentException> {
            ApiClientConfig(baseUrl = "https://")
        }
        assertFailsWith<IllegalArgumentException> {
            ApiClientConfig(baseUrl = "https://user:pass@api.justdoneit.pl/api/v1")
        }
        assertFailsWith<IllegalArgumentException> {
            ApiClientConfig(baseUrl = "https://api.justdoneit.pl/api/v1?foo=bar")
        }
        assertFailsWith<IllegalArgumentException> {
            ApiClientConfig(baseUrl = "https://api.justdoneit.pl/api/v1", connectTimeoutMillis = 0)
        }
        assertFailsWith<IllegalArgumentException> {
            ApiClientConfig(baseUrl = "https://api.justdoneit.pl/api/v1", socketTimeoutMillis = 0)
        }
        assertFailsWith<IllegalArgumentException> {
            ApiClientConfig(baseUrl = "https://api.justdoneit.pl/api/v1", requestTimeoutMillis = -1)
        }
    }

    @Test
    fun transformsAndObservesApiResultHelpers() {
        var mappedValue: Int? = null
        val mapped = ApiResult.Success("abc")
            .map { it.length }
            .onSuccess { mappedValue = it }
        assertEquals(ApiResult.Success(3), mapped)
        assertEquals(3, mappedValue)

        var capturedError: ApiError? = null
        val failed: ApiResult<Int> = ApiResult.Failure(ApiError.Network("offline"))
            .map { it }
            .onFailure { capturedError = it }
        assertIs<ApiResult.Failure>(failed)
        assertIs<ApiError.Network>(capturedError)
    }

    private companion object {
        const val DEFAULT_BASE_URL = "https://api.justdoneit.pl/api/v1"
    }
}

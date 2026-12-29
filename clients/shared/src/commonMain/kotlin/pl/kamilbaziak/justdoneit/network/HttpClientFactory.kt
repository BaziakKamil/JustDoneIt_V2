/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.network

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.AuthCircuitBreaker
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.accept
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.parseUrl
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import pl.kamilbaziak.justdoneit.model.AuthTokens

expect fun createPlatformHttpClientEngineFactory(): HttpClientEngineFactory<*>

val DefaultApiJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = false
}

data class ApiClientConfig(
    val baseUrl: String,
    val allowCleartextHttp: Boolean = false,
    val connectTimeoutMillis: Long = DEFAULT_CONNECT_TIMEOUT_MS,
    val socketTimeoutMillis: Long = DEFAULT_SOCKET_TIMEOUT_MS,
    val requestTimeoutMillis: Long = DEFAULT_REQUEST_TIMEOUT_MS
) {
    val normalizedBaseUrl: String
    val parsedBaseUrl: Url

    init {
        val trimmed = baseUrl.trim()
        val parsed = requireNotNull(parseUrl(trimmed)) {
            "baseUrl must be a valid HTTP(S) URL"
        }
        val isAllowedScheme = parsed.protocol == URLProtocol.HTTPS ||
            (allowCleartextHttp && parsed.protocol == URLProtocol.HTTP)
        require(isAllowedScheme) {
            if (parsed.protocol == URLProtocol.HTTP) {
                "Cleartext http:// baseUrl requires allowCleartextHttp = true"
            } else {
                "baseUrl must use https:// (or http:// when allowCleartextHttp = true)"
            }
        }
        require(parsed.host.isNotBlank()) { "baseUrl must contain a host" }
        require(parsed.user == null && parsed.password == null) {
            "baseUrl must not contain embedded credentials"
        }
        require(parsed.parameters.isEmpty() && parsed.fragment.isEmpty()) {
            "baseUrl must not contain query parameters or fragments"
        }
        require(connectTimeoutMillis > 0) { "connectTimeoutMillis must be positive" }
        require(socketTimeoutMillis > 0) { "socketTimeoutMillis must be positive" }
        require(requestTimeoutMillis > 0) { "requestTimeoutMillis must be positive" }
        normalizedBaseUrl = trimmed.trimEnd('/') + "/"
        parsedBaseUrl = requireNotNull(parseUrl(normalizedBaseUrl)) {
            "normalizedBaseUrl must be a valid URL"
        }
    }

    /**
     * Checks that [url] shares the exact origin (scheme, host, port) and base path prefix
     * with [parsedBaseUrl], preventing Bearer token exfiltration to third-party hosts or
     * downgraded schemes.
     */
    fun isSameApiOriginAndBasePath(url: Url): Boolean =
        url.protocol == parsedBaseUrl.protocol &&
            url.host.equals(parsedBaseUrl.host, ignoreCase = true) &&
            url.port == parsedBaseUrl.port &&
            url.encodedPath.startsWith(parsedBaseUrl.encodedPath)

    /**
     * Returns the path relative to [parsedBaseUrl] without leading or trailing slashes,
     * or `null` if [url] does not match this API origin and base path.
     */
    fun relativePathOrNull(url: Url): String? {
        if (!isSameApiOriginAndBasePath(url)) return null
        return url.encodedPath.removePrefix(parsedBaseUrl.encodedPath).trim('/')
    }

    companion object {
        const val DEFAULT_CONNECT_TIMEOUT_MS: Long = 15_000L
        const val DEFAULT_SOCKET_TIMEOUT_MS: Long = 30_000L
        const val DEFAULT_REQUEST_TIMEOUT_MS: Long = 30_000L
    }
}

/**
 * Dependency-inversion hook allowing the `auth` layer to plug Bearer token loading,
 * refresh coordination, and endpoint filtering into [HttpClientFactory] without creating
 * a `network -> auth` package cycle.
 */
class HttpBearerAuthConfig(
    val loadTokens: suspend () -> AuthTokens?,
    val refreshTokens: suspend (failedAccessToken: String?) -> AuthTokens?,
    val isProtectedUrl: (Url) -> Boolean
)

/**
 * Creates configured Ktor [HttpClient] instances for the JustDoneIt `/api/v1` API.
 *
 * All request paths MUST be relative without a leading `/` (e.g. `"me"`, `"auth/login"`,
 * `"projects/{id}"`) so Ktor resolves them under [ApiClientConfig.normalizedBaseUrl]
 * instead of the host root.
 */
object HttpClientFactory {
    fun create(
        config: ApiClientConfig,
        json: Json = DefaultApiJson,
        bearerAuthConfig: HttpBearerAuthConfig? = null
    ): HttpClient = HttpClient(createPlatformHttpClientEngineFactory()) {
        configure(config, json, bearerAuthConfig)
    }

    fun create(
        config: ApiClientConfig,
        engine: HttpClientEngine,
        json: Json = DefaultApiJson,
        bearerAuthConfig: HttpBearerAuthConfig? = null
    ): HttpClient = HttpClient(engine) {
        configure(config, json, bearerAuthConfig)
    }

    private fun HttpClientConfig<*>.configure(
        config: ApiClientConfig,
        json: Json,
        bearerAuthConfig: HttpBearerAuthConfig?
    ) {
        expectSuccess = false
        followRedirects = false

        install(ContentNegotiation) {
            json(json)
        }

        install(HttpTimeout) {
            connectTimeoutMillis = config.connectTimeoutMillis
            socketTimeoutMillis = config.socketTimeoutMillis
            requestTimeoutMillis = config.requestTimeoutMillis
        }

        defaultRequest {
            url(config.normalizedBaseUrl)
            accept(ContentType.Application.Json)
            accept(ContentType.Application.ProblemJson)
        }

        if (bearerAuthConfig != null) {
            install(Auth) {
                reAuthorizeOnResponse { response ->
                    response.status == HttpStatusCode.Unauthorized &&
                        !response.call.request.attributes.contains(AuthCircuitBreaker) &&
                        bearerAuthConfig.isProtectedUrl(response.call.request.url)
                }

                bearer {
                    // TokenStorage + TokenRefreshCoordinator are the single source of truth;
                    // disabling Ktor's internal token cache avoids stale JWTs and GlobalScope clear races.
                    cacheTokens = false
                    nonCancellableRefresh = true

                    loadTokens {
                        bearerAuthConfig.loadTokens()?.let { tokens ->
                            BearerTokens(tokens.accessToken, tokens.refreshToken)
                        }
                    }

                    refreshTokens {
                        val failedAccessToken = extractBearerToken(
                            response.call.request.headers[HttpHeaders.Authorization]
                        )
                        val refreshed = bearerAuthConfig.refreshTokens(failedAccessToken)
                        refreshed?.let { BearerTokens(it.accessToken, it.refreshToken) }
                    }

                    sendWithoutRequest { request ->
                        !request.attributes.contains(AuthCircuitBreaker) &&
                            bearerAuthConfig.isProtectedUrl(request.url.build())
                    }
                }
            }
        }
    }

    internal fun extractBearerToken(authorizationHeader: String?): String? {
        if (authorizationHeader == null) return null
        val trimmed = authorizationHeader.trim()
        if (!trimmed.startsWith("Bearer ", ignoreCase = true)) return null
        return trimmed.substring(7).trim().ifEmpty { null }
    }
}

package pl.kamilbaziak.justdoneit.network

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.accept
import io.ktor.http.ContentType
import io.ktor.http.URLProtocol
import io.ktor.http.parseUrl
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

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
    }

    companion object {
        const val DEFAULT_CONNECT_TIMEOUT_MS: Long = 15_000L
        const val DEFAULT_SOCKET_TIMEOUT_MS: Long = 30_000L
        const val DEFAULT_REQUEST_TIMEOUT_MS: Long = 30_000L
    }
}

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
        json: Json = DefaultApiJson
    ): HttpClient = HttpClient(createPlatformHttpClientEngineFactory()) {
        configure(config, json)
    }

    fun create(
        config: ApiClientConfig,
        engine: HttpClientEngine,
        json: Json = DefaultApiJson
    ): HttpClient = HttpClient(engine) {
        configure(config, json)
    }

    private fun HttpClientConfig<*>.configure(
        config: ApiClientConfig,
        json: Json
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
    }
}

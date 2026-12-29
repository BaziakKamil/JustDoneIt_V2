/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.auth

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import kotlinx.serialization.json.Json
import pl.kamilbaziak.justdoneit.model.RefreshRequest
import pl.kamilbaziak.justdoneit.network.ApiClientConfig
import pl.kamilbaziak.justdoneit.network.DefaultApiJson
import pl.kamilbaziak.justdoneit.network.HttpBearerAuthConfig
import pl.kamilbaziak.justdoneit.network.HttpClientFactory
import pl.kamilbaziak.justdoneit.security.TokenStorage
import pl.kamilbaziak.justdoneit.security.createPlatformTokenStorage

/**
 * Wired auth/networking bundle sharing a single Ktor [HttpClient], [TokenStorage],
 * [TokenRefreshCoordinator], and [SessionManager] while keeping the package graph acyclic
 * (`model <- security / network <- auth`).
 */
class AuthenticatedClientBundle(
    val httpClient: HttpClient,
    val authRepository: AuthRepository,
    val sessionManager: SessionManager,
    internal val tokenStorage: TokenStorage,
    internal val tokenRefreshCoordinator: TokenRefreshCoordinator,
    internal val authApi: AuthApi
) : AutoCloseable {
    override fun close() {
        httpClient.close()
    }
}

object AuthSessionFactory {
    fun create(
        config: ApiClientConfig,
        tokenStorage: TokenStorage = createPlatformTokenStorage(),
        engine: HttpClientEngine? = null,
        json: Json = DefaultApiJson
    ): AuthenticatedClientBundle {
        var onExpiredHandler: (Long) -> Unit = {}
        lateinit var authApi: AuthApi

        val coordinator = TokenRefreshCoordinator(
            tokenStorage = tokenStorage,
            onSessionExpired = { expiredGeneration -> onExpiredHandler(expiredGeneration) }
        )

        val bearerAuthConfig = HttpBearerAuthConfig(
            loadTokens = { coordinator.loadTokens() },
            refreshTokens = { failedAccessToken ->
                coordinator.refreshIfNeeded(failedAccessToken) { refreshToken ->
                    authApi.refresh(RefreshRequest(refreshToken))
                }
            },
            isProtectedUrl = { url ->
                val relativePath = config.relativePathOrNull(url)
                relativePath != null && relativePath !in KtorAuthApi.PUBLIC_AUTH_RELATIVE_PATHS
            }
        )

        val httpClient = if (engine != null) {
            HttpClientFactory.create(
                config = config,
                engine = engine,
                json = json,
                bearerAuthConfig = bearerAuthConfig
            )
        } else {
            HttpClientFactory.create(
                config = config,
                json = json,
                bearerAuthConfig = bearerAuthConfig
            )
        }

        authApi = KtorAuthApi(httpClient = httpClient, json = json)
        val authRepository: AuthRepository = DefaultAuthRepository(
            authApi = authApi,
            tokenRefreshCoordinator = coordinator
        )
        val sessionManager = SessionManager(authRepository = authRepository)

        onExpiredHandler = { expiredGeneration ->
            sessionManager.onSessionExpired(expiredGeneration)
        }

        return AuthenticatedClientBundle(
            httpClient = httpClient,
            authRepository = authRepository,
            sessionManager = sessionManager,
            tokenStorage = tokenStorage,
            tokenRefreshCoordinator = coordinator,
            authApi = authApi
        )
    }
}

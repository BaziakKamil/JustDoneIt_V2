/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.di

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import kotlinx.serialization.json.Json
import org.koin.core.module.Module
import org.koin.dsl.module
import org.koin.dsl.onClose
import pl.kamilbaziak.justdoneit.auth.AuthApi
import pl.kamilbaziak.justdoneit.auth.AuthRepository
import pl.kamilbaziak.justdoneit.auth.AuthSessionFactory
import pl.kamilbaziak.justdoneit.auth.AuthenticatedClientBundle
import pl.kamilbaziak.justdoneit.auth.SessionManager
import pl.kamilbaziak.justdoneit.network.ApiClientConfig
import pl.kamilbaziak.justdoneit.network.DefaultApiJson
import pl.kamilbaziak.justdoneit.network.IdempotencyKeyGenerator
import pl.kamilbaziak.justdoneit.network.UuidIdempotencyKeyGenerator
import pl.kamilbaziak.justdoneit.security.TokenStorage
import pl.kamilbaziak.justdoneit.security.createPlatformTokenStorage

/**
 * Provides networking, Ktor [HttpClient] with Bearer refresh coordination, [TokenStorage],
 * [AuthRepository], [SessionManager], and [IdempotencyKeyGenerator].
 *
 * When a caller passes an external [engine] (e.g., `MockEngine` in tests), the caller owns
 * closing that engine because Ktor's `HttpClient.close()` does not close externally supplied
 * engines.
 */
fun sharedNetworkAndAuthModule(
    config: ApiClientConfig,
    tokenStorage: TokenStorage? = null,
    engine: HttpClientEngine? = null,
    json: Json = DefaultApiJson,
    idempotencyKeyGenerator: IdempotencyKeyGenerator = UuidIdempotencyKeyGenerator
): Module = module {
    single { config }
    single { json }
    single<IdempotencyKeyGenerator> { idempotencyKeyGenerator }
    single<TokenStorage> { tokenStorage ?: createPlatformTokenStorage() }
    single<AuthenticatedClientBundle> {
        AuthSessionFactory.create(
            config = get(),
            tokenStorage = get(),
            engine = engine,
            json = get()
        )
    } onClose { it?.close() }
    single<HttpClient> { get<AuthenticatedClientBundle>().httpClient }
    single<AuthApi> { get<AuthenticatedClientBundle>().authApi }
    single<AuthRepository> { get<AuthenticatedClientBundle>().authRepository }
    single<SessionManager> { get<AuthenticatedClientBundle>().sessionManager }
}

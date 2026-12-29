/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.di

import io.ktor.client.engine.HttpClientEngine
import kotlinx.serialization.json.Json
import org.koin.core.module.Module
import pl.kamilbaziak.justdoneit.network.ApiClientConfig
import pl.kamilbaziak.justdoneit.network.DefaultApiJson
import pl.kamilbaziak.justdoneit.network.IdempotencyKeyGenerator
import pl.kamilbaziak.justdoneit.network.UuidIdempotencyKeyGenerator
import pl.kamilbaziak.justdoneit.security.TokenStorage

/**
 * Convenience aggregator returning all shared KMP modules using a platform [TokenStorage],
 * without exposing optional Ktor/Serialization default parameter types to app modules.
 */
fun sharedKmpModules(
    config: ApiClientConfig,
    tokenStorage: TokenStorage
): List<Module> = sharedKmpModules(
    config = config,
    tokenStorage = tokenStorage,
    engine = null,
    json = DefaultApiJson,
    idempotencyKeyGenerator = UuidIdempotencyKeyGenerator
)

/**
 * Convenience aggregator returning all shared KMP modules for Android, iOS, Web, and tests.
 */
fun sharedKmpModules(
    config: ApiClientConfig,
    tokenStorage: TokenStorage? = null,
    engine: HttpClientEngine? = null,
    json: Json = DefaultApiJson,
    idempotencyKeyGenerator: IdempotencyKeyGenerator = UuidIdempotencyKeyGenerator
): List<Module> = listOf(
    sharedNetworkAndAuthModule(
        config = config,
        tokenStorage = tokenStorage,
        engine = engine,
        json = json,
        idempotencyKeyGenerator = idempotencyKeyGenerator
    ),
    sharedDataModule,
    sharedDomainModule
)

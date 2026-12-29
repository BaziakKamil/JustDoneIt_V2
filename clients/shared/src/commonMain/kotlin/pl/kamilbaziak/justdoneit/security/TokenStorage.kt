/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.security

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import pl.kamilbaziak.justdoneit.model.AuthTokens

interface TokenStorage {
    suspend fun load(): AuthTokens?
    suspend fun save(tokens: AuthTokens)
    suspend fun clear()
}

class InMemoryTokenStorage : TokenStorage {
    private val mutex = Mutex()
    private var currentTokens: AuthTokens? = null

    override suspend fun load(): AuthTokens? = mutex.withLock {
        currentTokens
    }

    override suspend fun save(tokens: AuthTokens) {
        mutex.withLock {
            currentTokens = tokens
        }
    }

    override suspend fun clear() {
        mutex.withLock {
            currentTokens = null
        }
    }
}

expect fun createPlatformTokenStorage(): TokenStorage

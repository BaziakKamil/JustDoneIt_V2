/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.security

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import pl.kamilbaziak.justdoneit.model.AuthTokens

class TokenStorageTest {

    @Test
    fun savesRotatesAndClearsTokensInMemory() = runTest {
        val storage: TokenStorage = InMemoryTokenStorage()
        assertNull(storage.load())

        val initial = AuthTokens("access-1", "refresh-1", 900L)
        storage.save(initial)
        assertEquals(initial, storage.load())

        val rotated = AuthTokens("access-2", "refresh-2", 900L)
        storage.save(rotated)
        assertEquals(rotated, storage.load())

        storage.clear()
        assertNull(storage.load())
    }

    @Test
    fun platformTokenStorageSupportsBasicLifecycle() = runTest {
        val storage = createPlatformTokenStorage()
        val tokens = AuthTokens("access-platform", "refresh-platform", 900L)

        storage.save(tokens)
        assertEquals(tokens, storage.load())

        storage.clear()
        assertNull(storage.load())
    }
}

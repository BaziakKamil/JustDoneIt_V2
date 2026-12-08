package pl.justdoneit.auth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RefreshTokenGeneratorTest {

    private val generator = RefreshTokenGenerator()

    @Test
    fun `generates unique 256-bit URL-safe Base64 tokens without padding`() {
        val token1 = generator.generateRawToken()
        val token2 = generator.generateRawToken()

        assertNotEquals(token1, token2)
        assertFalse(token1.contains('='))
        assertTrue(token1.matches(Regex("^[A-Za-z0-9_-]{43}$")))
    }

    @Test
    fun `computes deterministic 64-char lowercase SHA-256 hex`() {
        val token = generator.generateRawToken()
        val hash = generator.sha256Hex(token)

        assertEquals(hash, generator.sha256Hex(token))
        assertTrue(hash.matches(Regex("^[0-9a-f]{64}$")))
    }
}

package pl.justdoneit.config

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Duration

class JwtPropertiesTest {

    @Test
    fun `rejects invalid secret length, blank issuer, and non-positive TTLs`() {
        assertThrows(IllegalArgumentException::class.java) {
            JwtProperties(secret = "a".repeat(31))
        }
        assertThrows(IllegalArgumentException::class.java) {
            JwtProperties(secret = "a".repeat(32), issuer = "  ")
        }
        assertThrows(IllegalArgumentException::class.java) {
            JwtProperties(secret = "a".repeat(32), accessTokenTtl = Duration.ZERO)
        }
        assertThrows(IllegalArgumentException::class.java) {
            JwtProperties(secret = "a".repeat(32), refreshTokenTtl = Duration.ofSeconds(-1))
        }
    }

    @Test
    fun `redacts secret in toString`() {
        val secretValue = "super-secret-value-at-least-32-bytes"
        val props = JwtProperties(secret = secretValue)

        assertFalse(props.toString().contains(secretValue))
        assertTrue(props.toString().contains("secret=***"))
    }
}

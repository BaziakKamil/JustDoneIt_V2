package pl.justdoneit.config

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class CorsPropertiesTest {

    @Test
    fun `rejects wildcard origin when allowCredentials is true`() {
        assertThrows(IllegalArgumentException::class.java) {
            CorsProperties(allowedOrigins = listOf("*"), allowCredentials = true)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CorsProperties(allowedOrigins = listOf("http://localhost:3000", " * "), allowCredentials = true)
        }
    }

    @Test
    fun `rejects null origin, trailing slash, and missing scheme`() {
        assertThrows(IllegalArgumentException::class.java) {
            CorsProperties(allowedOrigins = listOf("null"), allowCredentials = true)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CorsProperties(allowedOrigins = listOf("http://localhost:3000/"), allowCredentials = true)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CorsProperties(allowedOrigins = listOf("localhost:3000"), allowCredentials = true)
        }
    }

    @Test
    fun `sanitizes explicit origins`() {
        val props = CorsProperties(
            allowedOrigins = listOf(" http://localhost:3000 ", "", "https://app.justdoneit.pl"),
            allowCredentials = true
        )
        assertEquals(listOf("http://localhost:3000", "https://app.justdoneit.pl"), props.sanitizedOrigins)
    }
}

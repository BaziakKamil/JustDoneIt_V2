package pl.justdoneit.user

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import pl.justdoneit.shared.PasswordPolicy

class TemporaryPasswordGeneratorTest {

    private val generator = TemporaryPasswordGenerator()

    @Test
    fun `generates unique 16-char passwords containing all character classes within BCrypt byte limit`() {
        val first = generator.generate()
        val second = generator.generate()

        assertEquals(16, first.length)
        assertNotEquals(first, second)
        assertTrue(first.toByteArray(Charsets.UTF_8).size <= PasswordPolicy.BCRYPT_MAX_BYTES)
        assertTrue(first.any { it.isUpperCase() })
        assertTrue(first.any { it.isLowerCase() })
        assertTrue(first.any { it.isDigit() })
        assertTrue(first.any { !it.isLetterOrDigit() })
    }

    @Test
    fun `rejects lengths outside allowed password bounds`() {
        assertThrows(IllegalArgumentException::class.java) { generator.generate(9) }
        assertThrows(IllegalArgumentException::class.java) { generator.generate(73) }
    }
}

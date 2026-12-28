package pl.justdoneit.auth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class PasswordResetCodeGeneratorTest {

    private val generator = PasswordResetCodeGenerator(
        jwtProperties = JwtProperties(
            secret = "unit-test-hmac-secret-at-least-32-bytes-long"
        ),
        passwordResetProperties = PasswordResetProperties()
    )

    @Test
    fun `generates 8-char unambiguous code formatted as XXXX-XXXX with keyed HMAC-SHA256 hash and masked toString`() {
        val userId = UUID.randomUUID()
        val tokenId = UUID.randomUUID()
        val generated = generator.generate(userId, tokenId)

        assertEquals(8, generated.canonicalCode.length)
        assertTrue(Regex("^[A-Z2-9]{4}-[A-Z2-9]{4}$").matches(generated.formattedCode))
        assertEquals(64, generated.codeHash.length)
        assertNotEquals(generated.canonicalCode, generated.codeHash)
        assertEquals(generated.codeHash, generator.computeCodeHash(userId, tokenId, generated.canonicalCode))
        assertTrue(
            generator.constantTimeEquals(
                generated.codeHash,
                generator.computeCodeHash(userId, tokenId, generated.canonicalCode)
            )
        )
        // Domain separation: same code for a different userId or tokenId yields a different hash
        assertNotEquals(generated.codeHash, generator.computeCodeHash(UUID.randomUUID(), tokenId, generated.canonicalCode))
        assertNotEquals(generated.codeHash, generator.computeCodeHash(userId, UUID.randomUUID(), generated.canonicalCode))
        assertFalse(generated.toString().contains(generated.canonicalCode))
        assertFalse(generated.toString().contains(generated.formattedCode))

        val ambiguousChars = setOf('0', 'O', '1', 'I', 'L')
        repeat(50) {
            val sample = generator.generate(userId, UUID.randomUUID())
            assertTrue(sample.canonicalCode.none { it in ambiguousChars })
        }
    }

    @Test
    fun `normalizes formatted, spaced, and lowercase reset codes and rejects invalid inputs`() {
        assertEquals("A7K9M2P4", generator.normalizeOrNull("a7k9-m2p4"))
        assertEquals("A7K9M2P4", generator.normalizeOrNull("  A7K9 M2P4  "))
        assertEquals("A7K9M2P4", generator.normalizeOrNull("A7K9M2P4"))

        assertNull(generator.normalizeOrNull(null))
        assertNull(generator.normalizeOrNull("A7K9-M2P")) // too short
        assertNull(generator.normalizeOrNull("A7K9-M2P45")) // too long
        assertNull(generator.normalizeOrNull("0000-0000")) // ambiguous '0'
        assertNull(generator.normalizeOrNull("OOOO-IIII")) // ambiguous 'O'/'I'
        assertNull(generator.normalizeOrNull("A7K9-M2P\u0000"))
    }
}

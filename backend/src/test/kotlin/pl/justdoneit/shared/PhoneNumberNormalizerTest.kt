package pl.justdoneit.shared

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class PhoneNumberNormalizerTest {

    private val normalizer = PhoneNumberNormalizer()

    @Test
    fun `normalizes polish local number formats to E164`() {
        assertEquals("+48500100200", normalizer.normalize("500100200"))
        assertEquals("+48500100200", normalizer.normalize("  500 100 200  "))
        assertEquals("+48500100200", normalizer.normalize("500-100-200"))
        assertEquals("+48500100200", normalizer.normalize("+48 500 100 200"))
        assertEquals("+48500100200", normalizer.normalize("0048500100200"))
        assertEquals("+48221234567", normalizer.normalize("22 123 45 67"))
    }

    @Test
    fun `normalizes valid international E164 numbers`() {
        assertEquals("+4915123456789", normalizer.normalize("+49 151 23456789"))
    }

    @Test
    fun `rejects invalid or blank phone numbers`() {
        assertNull(normalizer.normalizeOrNull(""))
        assertNull(normalizer.normalizeOrNull("   "))
        assertNull(normalizer.normalizeOrNull("12345"))
        assertNull(normalizer.normalizeOrNull("000000000"))
        assertNull(normalizer.normalizeOrNull("not-a-phone"))

        assertThrows(InvalidPhoneNumberException::class.java) {
            normalizer.normalize("")
        }
        assertThrows(InvalidPhoneNumberException::class.java) {
            normalizer.normalize("invalid")
        }
    }
}

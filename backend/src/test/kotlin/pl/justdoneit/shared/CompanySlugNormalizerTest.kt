package pl.justdoneit.shared

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Locale

class CompanySlugNormalizerTest {

    private val normalizer = CompanySlugNormalizer()

    @Test
    fun `normalizes valid company slugs case-insensitively and trims whitespace`() {
        assertEquals("justdoneit", normalizer.normalize("  JustDoneIt  "))
        assertEquals("bud-max-24", normalizer.normalize("Bud-Max-24"))
        assertEquals("abc", normalizer.normalize("ABC"))
        assertEquals("a".repeat(63), normalizer.normalize("A".repeat(63)))
    }

    @Test
    fun `rejects invalid, too short, too long, hyphen-bounded, underscore, and null-byte slugs`() {
        val invalid = listOf(
            null,
            "",
            "  ",
            "ab",
            "a".repeat(64),
            "-budmax",
            "budmax-",
            "bud_max",
            "bud.max",
            "bud max",
            "bud\u0000max",
            "łódź-remont"
        )
        for (raw in invalid) {
            assertNull(normalizer.normalizeOrNull(raw), "Expected null for slug=$raw")
        }
        assertThrows(IllegalArgumentException::class.java) {
            normalizer.normalize("-bad-")
        }
    }

    @Test
    fun `identifies reserved slugs`() {
        assertTrue(normalizer.isReserved("admin"))
        assertTrue(normalizer.isReserved("platform"))
        assertTrue(normalizer.isReserved("superadmin"))
        assertTrue(normalizer.isReserved("api"))
        assertFalse(normalizer.isReserved("justdoneit"))
        assertFalse(normalizer.isReserved("budmax"))
    }

    @Test
    fun `normalizes identically under Turkish default locale`() {
        val previousLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertEquals("justdoneit-info", normalizer.normalize("JUSTDONEIT-INFO"))
        } finally {
            Locale.setDefault(previousLocale)
        }
    }
}

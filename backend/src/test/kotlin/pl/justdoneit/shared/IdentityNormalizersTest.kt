package pl.justdoneit.shared

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class IdentityNormalizersTest {

    private val usernameNormalizer = UsernameNormalizer()
    private val emailNormalizer = EmailNormalizer()

    @Test
    fun `normalizes valid usernames and rejects invalid ones`() {
        assertEquals("t.nowak", usernameNormalizer.normalize("  T.Nowak  "))
        assertEquals("jan_kowalski-2", usernameNormalizer.normalize("Jan_Kowalski-2"))
        assertEquals("abc", usernameNormalizer.normalize("ABC"))
        assertEquals("a".repeat(64), usernameNormalizer.normalize("A".repeat(64)))

        assertNull(usernameNormalizer.normalizeOrNull(null))
        assertNull(usernameNormalizer.normalizeOrNull(""))
        assertNull(usernameNormalizer.normalizeOrNull("ab"))
        assertNull(usernameNormalizer.normalizeOrNull("a".repeat(65)))
        assertNull(usernameNormalizer.normalizeOrNull(".starts.with.dot"))
        assertNull(usernameNormalizer.normalizeOrNull("-starts-with-dash"))
        assertNull(usernameNormalizer.normalizeOrNull("has space"))
        assertNull(usernameNormalizer.normalizeOrNull("jan@example.com"))
        assertNull(usernameNormalizer.normalizeOrNull("jan\u0000kowalski"))

        assertThrows(IllegalArgumentException::class.java) {
            usernameNormalizer.normalize("x!")
        }
    }

    @Test
    fun `normalizes valid emails and rejects invalid ones`() {
        assertEquals("t.nowak@justdoneit.pl", emailNormalizer.normalize("  T.Nowak@JustDoneIt.PL  "))
        assertEquals("jan+budowa@sub.firma.com.pl", emailNormalizer.normalize("jan+budowa@sub.firma.com.pl"))

        assertNull(emailNormalizer.normalizeOrNull(null))
        assertNull(emailNormalizer.normalizeOrNull(""))
        assertNull(emailNormalizer.normalizeOrNull("not-an-email"))
        assertNull(emailNormalizer.normalizeOrNull("missing-tld@localhost"))
        assertNull(emailNormalizer.normalizeOrNull("has space@example.com"))
        assertNull(emailNormalizer.normalizeOrNull("a@b." + "c".repeat(255)))
        assertNull(emailNormalizer.normalizeOrNull("jan\u0000@example.com"))

        assertThrows(IllegalArgumentException::class.java) {
            emailNormalizer.normalize("invalid")
        }
    }
}

package pl.justdoneit.shared

import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class HttpPreconditionsTest {

    @Test
    fun `builds deterministic strong ETags for projects, stages, and attachments`() {
        val attachmentId = UUID.fromString("00000000-0000-4000-8000-000000000042")
        val sha256 = "a".repeat(64)

        assertEquals("\"p-3\"", HttpPreconditions.projectEtag(3L))
        assertEquals("\"s-7\"", HttpPreconditions.stageEtag(7L))
        assertEquals("\"sha256-$sha256\"", HttpPreconditions.attachmentEtag(attachmentId, sha256))
        assertEquals("\"att-$attachmentId\"", HttpPreconditions.attachmentEtag(attachmentId, null))
        assertEquals("\"att-$attachmentId\"", HttpPreconditions.attachmentEtag(attachmentId, "   "))
    }

    @Test
    fun `matchesIfNoneMatch applies RFC 9110 weak comparison for lists and wildcards`() {
        val current = "\"p-5\""

        assertTrue(HttpPreconditions.matchesIfNoneMatch("\"p-5\"", current))
        assertTrue(HttpPreconditions.matchesIfNoneMatch("W/\"p-5\"", current))
        assertTrue(HttpPreconditions.matchesIfNoneMatch("\"p-1\", W/\"p-5\", \"p-9\"", current))
        assertTrue(HttpPreconditions.matchesIfNoneMatch("*", current))
        assertTrue(HttpPreconditions.matchesIfNoneMatch("  \"p-2\" , \"p-5\"  ", current))

        assertFalse(HttpPreconditions.matchesIfNoneMatch(null, current))
        assertFalse(HttpPreconditions.matchesIfNoneMatch("", current))
        assertFalse(HttpPreconditions.matchesIfNoneMatch("   ", current))
        assertFalse(HttpPreconditions.matchesIfNoneMatch("\"p-4\"", current))
        assertFalse(HttpPreconditions.matchesIfNoneMatch("p-5", current))
        assertFalse(HttpPreconditions.matchesIfNoneMatch("\"p-5", current))
        assertFalse(HttpPreconditions.matchesIfNoneMatch("\"${"a".repeat(1025)}\"", current))
        assertFalse(HttpPreconditions.matchesIfNoneMatch("\"p-5\" garbage", current))
        assertFalse(HttpPreconditions.matchesIfNoneMatch("* \"p-5\"", current))
        assertFalse(HttpPreconditions.matchesIfNoneMatch("*, \"p-5\"", current))
        assertFalse(HttpPreconditions.matchesIfNoneMatch("\"p-5\", *", current))
        assertFalse(HttpPreconditions.matchesIfNoneMatch("w/\"p-5\"", current))
        assertFalse(HttpPreconditions.matchesIfNoneMatch("\"p-\u0007\"", current))
        assertFalse(HttpPreconditions.matchesIfNoneMatch(",,,", current))
    }

    @Test
    fun `assertIfMatch applies RFC 9110 strong comparison and allows omitted header`() {
        assertDoesNotThrow {
            HttpPreconditions.assertIfMatch(null, "\"p-2\"")
            HttpPreconditions.assertIfMatch("\"p-2\"", "\"p-2\"")
            HttpPreconditions.assertIfMatch("\"p-1\", \"p-2\"", "\"p-2\"")
            HttpPreconditions.assertIfMatch("\"s-3\"", "\"s-3\"", "\"p-2\"")
            HttpPreconditions.assertIfMatch("*", "\"p-2\"")
        }

        // Weak tags MUST never satisfy strong If-Match comparison
        assertThrows(PreconditionFailedException::class.java) {
            HttpPreconditions.assertIfMatch("W/\"p-2\"", "\"p-2\"")
        }
        assertThrows(PreconditionFailedException::class.java) {
            HttpPreconditions.assertIfMatch("W/\"s-3\", \"other\"", "\"s-3\"", "\"p-2\"")
        }
        // Blank, stale, malformed, or oversized headers fail with 412
        assertThrows(PreconditionFailedException::class.java) {
            HttpPreconditions.assertIfMatch("", "\"p-2\"")
        }
        assertThrows(PreconditionFailedException::class.java) {
            HttpPreconditions.assertIfMatch("   ", "\"p-2\"")
        }
        assertThrows(PreconditionFailedException::class.java) {
            HttpPreconditions.assertIfMatch("\"p-1\"", "\"p-2\"")
        }
        assertThrows(PreconditionFailedException::class.java) {
            HttpPreconditions.assertIfMatch("p-2", "\"p-2\"")
        }
        assertThrows(PreconditionFailedException::class.java) {
            HttpPreconditions.assertIfMatch("\"${"x".repeat(1025)}\"", "\"p-2\"")
        }
        assertThrows(PreconditionFailedException::class.java) {
            HttpPreconditions.assertIfMatch("*, \"p-2\"", "\"p-2\"")
        }
        assertThrows(PreconditionFailedException::class.java) {
            HttpPreconditions.assertIfMatch("w/\"p-2\"", "\"p-2\"")
        }
        assertThrows(PreconditionFailedException::class.java) {
            HttpPreconditions.assertIfMatch("\"p-\n2\"", "\"p-2\"")
        }
    }
}

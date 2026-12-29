/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PasswordValidationTest {

    @Test
    fun acceptsValidPasswordOfAtLeastTenCharactersAndAtMost72Utf8Bytes() {
        val result = evaluatePassword(
            newPassword = "StrongPass123!",
            confirmation = "StrongPass123!",
            currentPassword = "OldPassword1!"
        )
        assertTrue(result.hasMinLength)
        assertTrue(result.withinMaxUtf8Bytes)
        assertEquals(true, result.differsFromCurrent)
        assertTrue(result.matchesConfirmation)
        assertTrue(result.isValid)
    }

    @Test
    fun rejectsEmptyWhitespaceOnlyAndShortPasswords() {
        assertFalse(evaluatePassword("", "").isValid)
        assertFalse(evaluatePassword("          ", "          ").isValid)
        assertFalse(evaluatePassword("Short123!", "Short123!").hasMinLength)

        val exact10 = "abcdefghij"
        val exact10Result = evaluatePassword(exact10, exact10)
        assertTrue(exact10Result.hasMinLength)
        assertTrue(exact10Result.isValid)
        assertNull(exact10Result.differsFromCurrent)
    }

    @Test
    fun enforces72Utf8ByteLimitIncludingMultiBytePolishAndEmojiCharacters() {
        val exact72 = "a".repeat(72)
        assertTrue(evaluatePassword(exact72, exact72).withinMaxUtf8Bytes)

        val over73 = "a".repeat(73)
        assertFalse(evaluatePassword(over73, over73).withinMaxUtf8Bytes)

        // 'ą' is 2 bytes in UTF-8: 36 chars = 72 bytes passes, 37 chars = 74 bytes fails
        val polishExact72 = "ą".repeat(36)
        assertTrue(evaluatePassword(polishExact72, polishExact72).withinMaxUtf8Bytes)
        assertTrue(evaluatePassword(polishExact72, polishExact72).isValid)

        val polishOverLimit = "ą".repeat(37)
        assertEquals(37, polishOverLimit.length)
        assertFalse(evaluatePassword(polishOverLimit, polishOverLimit).withinMaxUtf8Bytes)
        assertFalse(evaluatePassword(polishOverLimit, polishOverLimit).isValid)

        // 4-byte emoji: 19 emojis = 76 bytes -> fails
        val emojiOverLimit = "\uD83D\uDD11".repeat(19)
        assertFalse(evaluatePassword(emojiOverLimit, emojiOverLimit).withinMaxUtf8Bytes)
    }

    @Test
    fun rejectsPasswordMatchingCurrentPasswordOrDifferentConfirmation() {
        val sameAsCurrent = evaluatePassword(
            newPassword = "SamePassword1!",
            confirmation = "SamePassword1!",
            currentPassword = "SamePassword1!"
        )
        assertEquals(false, sameAsCurrent.differsFromCurrent)
        assertFalse(sameAsCurrent.isValid)

        val mismatch = evaluatePassword(
            newPassword = "NewPassword123!",
            confirmation = "NewPassword124!"
        )
        assertFalse(mismatch.matchesConfirmation)
        assertFalse(mismatch.isValid)
    }

    @Test
    fun normalizesResetCodeStrictlyToAsciiAlphanumericAndFormatsDisplay() {
        assertEquals("AB2CDEF3", normalizeResetCodeInput("ab2c-def3-extra"))
        // Non-ASCII characters (including 'ß' which Unicode uppercase turns into 'SS') are stripped
        assertEquals("A2", normalizeResetCodeInput("aßą2ć-"))
        assertEquals("AB2C-DEF3", formatResetCodeDisplay("ab2cdef3"))
        assertEquals("AB2C", formatResetCodeDisplay("ab2c"))
        assertEquals("AB2C-D", formatResetCodeDisplay("ab2cd"))
    }
}

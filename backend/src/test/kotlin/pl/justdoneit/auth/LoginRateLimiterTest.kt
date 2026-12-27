package pl.justdoneit.auth

import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import pl.justdoneit.shared.TooManyRequestsException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

class LoginRateLimiterTest {

    @Test
    fun `blocks on 6th attempt within 15-minute window, ceils Retry-After, and allows again after window expires`() {
        val clock = MutableClock(Instant.parse("2026-12-09T12:00:00Z"))
        val limiter = LoginRateLimiter(
            properties = LoginRateLimitProperties(maxAttempts = 5, window = Duration.ofMinutes(15)),
            clock = clock
        )

        repeat(5) {
            assertDoesNotThrow { limiter.acquireLoginPermit("10.0.0.1", "j.kowalski", true) }
            limiter.recordLoginFailure("10.0.0.1", "j.kowalski", true)
            clock.advance(Duration.ofSeconds(10))
        }
        clock.advance(Duration.ofMillis(500))

        val exception = assertThrows(TooManyRequestsException::class.java) {
            limiter.acquireLoginPermit("10.0.0.1", "j.kowalski", true)
        }
        assertEquals(850L, exception.retryAfterSeconds)

        // Other IP or username is isolated
        assertDoesNotThrow { limiter.acquireLoginPermit("10.0.0.2", "j.kowalski", true) }
        limiter.recordLoginSuccess("10.0.0.2", "j.kowalski", true)
        assertDoesNotThrow { limiter.acquireLoginPermit("10.0.0.1", "m.nowak", true) }
        limiter.recordLoginSuccess("10.0.0.1", "m.nowak", true)

        // After Retry-After seconds elapse, oldest failure has expired and next attempt is allowed
        clock.advance(Duration.ofSeconds(exception.retryAfterSeconds))
        assertDoesNotThrow { limiter.acquireLoginPermit("10.0.0.1", "j.kowalski", true) }
    }

    @Test
    fun `preserves recent failures across sliding window boundary without premature Caffeine eviction`() {
        val clock = MutableClock(Instant.parse("2026-12-09T12:00:00Z"))
        val limiter = LoginRateLimiter(
            properties = LoginRateLimitProperties(maxAttempts = 5, window = Duration.ofMinutes(15)),
            clock = clock
        )

        limiter.acquireLoginPermit("10.0.0.1", "j.kowalski", true)
        limiter.recordLoginFailure("10.0.0.1", "j.kowalski", true)

        clock.advance(Duration.ofMinutes(14))
        repeat(4) {
            limiter.acquireLoginPermit("10.0.0.1", "j.kowalski", true)
            limiter.recordLoginFailure("10.0.0.1", "j.kowalski", true)
        }

        clock.advance(Duration.ofSeconds(61))
        assertDoesNotThrow { limiter.acquireLoginPermit("10.0.0.1", "j.kowalski", true) }
        limiter.recordLoginFailure("10.0.0.1", "j.kowalski", true)

        assertThrows(TooManyRequestsException::class.java) {
            limiter.acquireLoginPermit("10.0.0.1", "j.kowalski", true)
        }
    }

    @Test
    fun `blocks single-IP password spraying across different usernames and distributed per-username brute force`() {
        val clock = MutableClock(Instant.parse("2026-12-09T12:00:00Z"))
        val limiter = LoginRateLimiter(
            properties = LoginRateLimitProperties(
                maxAttempts = 5,
                maxAttemptsPerIp = 8,
                maxAttemptsPerUsername = 6,
                window = Duration.ofMinutes(15)
            ),
            clock = clock
        )

        // Single-IP spraying across 8 distinct usernames hits per-IP limit on 9th
        repeat(8) { i ->
            val username = "worker_$i"
            limiter.acquireLoginPermit("10.0.0.50", username, true)
            limiter.recordLoginFailure("10.0.0.50", username, true)
        }
        assertThrows(TooManyRequestsException::class.java) {
            limiter.acquireLoginPermit("10.0.0.50", "worker_99", true)
        }

        // Distributed brute force from 6 distinct IPs against 1 username hits per-username limit on 7th
        repeat(6) { i ->
            val ip = "10.0.1.$i"
            limiter.acquireLoginPermit(ip, "target_user", true)
            limiter.recordLoginFailure(ip, "target_user", true)
        }
        assertThrows(TooManyRequestsException::class.java) {
            limiter.acquireLoginPermit("10.0.1.99", "target_user", true)
        }
    }

    @Test
    fun `blocks concurrent in-flight burst beyond maxAttempts and releases on unexpected error`() {
        val clock = MutableClock(Instant.parse("2026-12-09T12:00:00Z"))
        val limiter = LoginRateLimiter(
            properties = LoginRateLimitProperties(maxAttempts = 5, window = Duration.ofMinutes(15)),
            clock = clock
        )

        repeat(5) {
            assertDoesNotThrow { limiter.acquireLoginPermit("10.0.0.1", "j.kowalski", true) }
        }

        assertThrows(TooManyRequestsException::class.java) {
            limiter.acquireLoginPermit("10.0.0.1", "j.kowalski", true)
        }

        limiter.releaseLoginOnUnexpectedError("10.0.0.1", "j.kowalski", true)
        assertDoesNotThrow { limiter.acquireLoginPermit("10.0.0.1", "j.kowalski", true) }
    }

    @Test
    fun `throttles change-password per user and auth endpoints per IP`() {
        val clock = MutableClock(Instant.parse("2026-12-09T12:00:00Z"))
        val limiter = LoginRateLimiter(
            properties = LoginRateLimitProperties(
                maxAttempts = 5,
                authEndpointMaxRequestsPerMinute = 3
            ),
            clock = clock
        )

        val userId = UUID.randomUUID()
        repeat(5) {
            limiter.acquireChangePasswordPermit(userId)
            limiter.recordChangePasswordFailure(userId)
        }
        assertThrows(TooManyRequestsException::class.java) {
            limiter.acquireChangePasswordPermit(userId)
        }

        repeat(3) {
            assertDoesNotThrow { limiter.checkAuthEndpointRateLimit("10.0.0.5", "refresh") }
        }
        assertThrows(TooManyRequestsException::class.java) {
            limiter.checkAuthEndpointRateLimit("10.0.0.5", "refresh")
        }
    }

    @Test
    fun `throttles forgot-password and reset-confirm without burning IP quota when secondary bucket rejects`() {
        val clock = MutableClock(Instant.parse("2026-12-09T12:00:00Z"))
        val limiter = LoginRateLimiter(
            properties = LoginRateLimitProperties(
                forgotPasswordMaxRequestsPerWindow = 2,
                resetConfirmMaxRequestsPerWindow = 3,
                resetConfirmMaxRequestsPerIpAndIdentifier = 2,
                window = Duration.ofMinutes(15)
            ),
            clock = clock
        )

        // Exhaust identifier bucket for target@example.com from 2 distinct IPs
        assertDoesNotThrow { limiter.checkForgotPasswordRateLimit("10.0.1.1", "target@example.com", true) }
        assertDoesNotThrow { limiter.checkForgotPasswordRateLimit("10.0.1.2", "target@example.com", true) }

        // Rejected from a 3rd IP must NOT burn 10.0.1.3's IP quota for other identifiers
        assertThrows(TooManyRequestsException::class.java) {
            limiter.checkForgotPasswordRateLimit("10.0.1.3", "target@example.com", true)
        }
        assertDoesNotThrow { limiter.checkForgotPasswordRateLimit("10.0.1.3", "other1@example.com", true) }
        assertDoesNotThrow { limiter.checkForgotPasswordRateLimit("10.0.1.3", "other2@example.com", true) }
        assertThrows(TooManyRequestsException::class.java) {
            limiter.checkForgotPasswordRateLimit("10.0.1.3", "other3@example.com", true)
        }

        // Invalid contact skips identifier bucket but still counts against IP bucket
        assertDoesNotThrow { limiter.checkForgotPasswordRateLimit("10.0.1.4", "not-valid", false) }
        assertDoesNotThrow { limiter.checkForgotPasswordRateLimit("10.0.1.4", "not-valid", false) }
        assertThrows(TooManyRequestsException::class.java) {
            limiter.checkForgotPasswordRateLimit("10.0.1.4", "not-valid", false)
        }

        // Reset confirm composite rejection must not consume extra IP quota
        assertDoesNotThrow { limiter.checkResetConfirmRateLimit("10.0.2.1", "a@example.com") }
        assertDoesNotThrow { limiter.checkResetConfirmRateLimit("10.0.2.1", "a@example.com") }
        assertThrows(TooManyRequestsException::class.java) {
            limiter.checkResetConfirmRateLimit("10.0.2.1", "a@example.com")
        }
        // IP bucket still has 1 remaining slot (max 3, used 2)
        assertDoesNotThrow { limiter.checkResetConfirmRateLimit("10.0.2.1", "b@example.com") }
        assertThrows(TooManyRequestsException::class.java) {
            limiter.checkResetConfirmRateLimit("10.0.2.1", "c@example.com")
        }

        // After window expires, quotas reset
        clock.advance(Duration.ofMinutes(15).plusSeconds(1))
        assertDoesNotThrow { limiter.checkResetConfirmRateLimit("10.0.2.1", "a@example.com") }
    }

    private class MutableClock(private var current: Instant) : Clock() {
        fun advance(duration: Duration) {
            current = current.plus(duration)
        }

        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = current
    }
}

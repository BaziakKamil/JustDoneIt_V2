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
            assertDoesNotThrow { limiter.acquireLoginPermit("10.0.0.1", "+48500100200", true) }
            limiter.recordLoginFailure("10.0.0.1", "+48500100200", true)
            clock.advance(Duration.ofSeconds(10))
        }
        clock.advance(Duration.ofMillis(500))

        val exception = assertThrows(TooManyRequestsException::class.java) {
            limiter.acquireLoginPermit("10.0.0.1", "+48500100200", true)
        }
        assertEquals(850L, exception.retryAfterSeconds)

        // Other IP or phone is isolated
        assertDoesNotThrow { limiter.acquireLoginPermit("10.0.0.2", "+48500100200", true) }
        limiter.recordLoginSuccess("10.0.0.2", "+48500100200", true)
        assertDoesNotThrow { limiter.acquireLoginPermit("10.0.0.1", "+48500100299", true) }
        limiter.recordLoginSuccess("10.0.0.1", "+48500100299", true)

        // After Retry-After seconds elapse, oldest failure has expired and next attempt is allowed
        clock.advance(Duration.ofSeconds(exception.retryAfterSeconds))
        assertDoesNotThrow { limiter.acquireLoginPermit("10.0.0.1", "+48500100200", true) }
    }

    @Test
    fun `preserves recent failures across sliding window boundary without premature Caffeine eviction`() {
        val clock = MutableClock(Instant.parse("2026-12-09T12:00:00Z"))
        val limiter = LoginRateLimiter(
            properties = LoginRateLimitProperties(maxAttempts = 5, window = Duration.ofMinutes(15)),
            clock = clock
        )

        limiter.acquireLoginPermit("10.0.0.1", "+48500100200", true)
        limiter.recordLoginFailure("10.0.0.1", "+48500100200", true)

        clock.advance(Duration.ofMinutes(14))
        repeat(4) {
            limiter.acquireLoginPermit("10.0.0.1", "+48500100200", true)
            limiter.recordLoginFailure("10.0.0.1", "+48500100200", true)
        }

        clock.advance(Duration.ofSeconds(61))
        assertDoesNotThrow { limiter.acquireLoginPermit("10.0.0.1", "+48500100200", true) }
        limiter.recordLoginFailure("10.0.0.1", "+48500100200", true)

        assertThrows(TooManyRequestsException::class.java) {
            limiter.acquireLoginPermit("10.0.0.1", "+48500100200", true)
        }
    }

    @Test
    fun `blocks single-IP password spraying across different phones and distributed per-phone brute force`() {
        val clock = MutableClock(Instant.parse("2026-12-09T12:00:00Z"))
        val limiter = LoginRateLimiter(
            properties = LoginRateLimitProperties(
                maxAttempts = 5,
                maxAttemptsPerIp = 8,
                maxAttemptsPerPhone = 6,
                window = Duration.ofMinutes(15)
            ),
            clock = clock
        )

        // Single-IP spraying across 8 distinct phones hits per-IP limit on 9th
        repeat(8) { i ->
            val phone = "+4850010000$i"
            limiter.acquireLoginPermit("10.0.0.50", phone, true)
            limiter.recordLoginFailure("10.0.0.50", phone, true)
        }
        assertThrows(TooManyRequestsException::class.java) {
            limiter.acquireLoginPermit("10.0.0.50", "+48500100099", true)
        }

        // Distributed brute force from 6 distinct IPs against 1 phone hits per-phone limit on 7th
        repeat(6) { i ->
            val ip = "10.0.1.$i"
            limiter.acquireLoginPermit(ip, "+48500999000", true)
            limiter.recordLoginFailure(ip, "+48500999000", true)
        }
        assertThrows(TooManyRequestsException::class.java) {
            limiter.acquireLoginPermit("10.0.1.99", "+48500999000", true)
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
            assertDoesNotThrow { limiter.acquireLoginPermit("10.0.0.1", "+48500100200", true) }
        }

        assertThrows(TooManyRequestsException::class.java) {
            limiter.acquireLoginPermit("10.0.0.1", "+48500100200", true)
        }

        limiter.releaseLoginOnUnexpectedError("10.0.0.1", "+48500100200", true)
        assertDoesNotThrow { limiter.acquireLoginPermit("10.0.0.1", "+48500100200", true) }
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

    private class MutableClock(private var current: Instant) : Clock() {
        fun advance(duration: Duration) {
            current = current.plus(duration)
        }

        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = current
    }
}

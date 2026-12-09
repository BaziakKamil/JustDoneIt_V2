package pl.justdoneit.auth

import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import pl.justdoneit.config.LoginRateLimitProperties
import pl.justdoneit.shared.TooManyRequestsException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class LoginRateLimiterTest {

    @Test
    fun `blocks on 6th attempt within 15-minute window, ceils Retry-After, and allows again after window expires`() {
        val clock = MutableClock(Instant.parse("2026-12-09T12:00:00Z"))
        val limiter = LoginRateLimiter(
            properties = LoginRateLimitProperties(maxAttempts = 5, window = Duration.ofMinutes(15)),
            clock = clock
        )

        repeat(5) {
            assertDoesNotThrow { limiter.acquirePermit("10.0.0.1", "+48500100200") }
            limiter.recordFailure("10.0.0.1", "+48500100200")
            clock.advance(Duration.ofSeconds(10))
        }
        // Advance 500ms so remaining is 849.5s -> ceil must be 850s
        clock.advance(Duration.ofMillis(500))

        val exception = assertThrows(TooManyRequestsException::class.java) {
            limiter.acquirePermit("10.0.0.1", "+48500100200")
        }
        assertEquals(850L, exception.retryAfterSeconds)

        // Other IP or phone is isolated
        assertDoesNotThrow { limiter.acquirePermit("10.0.0.2", "+48500100200") }
        limiter.recordSuccess("10.0.0.2", "+48500100200")
        assertDoesNotThrow { limiter.acquirePermit("10.0.0.1", "+48500100299") }
        limiter.recordSuccess("10.0.0.1", "+48500100299")

        // After Retry-After seconds elapse, oldest failure has expired and next attempt is allowed
        clock.advance(Duration.ofSeconds(exception.retryAfterSeconds))
        assertDoesNotThrow { limiter.acquirePermit("10.0.0.1", "+48500100200") }
    }

    @Test
    fun `preserves recent failures across sliding window boundary without premature Caffeine eviction`() {
        val clock = MutableClock(Instant.parse("2026-12-09T12:00:00Z"))
        val limiter = LoginRateLimiter(
            properties = LoginRateLimitProperties(maxAttempts = 5, window = Duration.ofMinutes(15)),
            clock = clock
        )

        // Failure #1 at T=0:00
        limiter.acquirePermit("10.0.0.1", "+48500100200")
        limiter.recordFailure("10.0.0.1", "+48500100200")

        // Failures #2-#5 at T=14:00 (must refresh cache write timestamp!)
        clock.advance(Duration.ofMinutes(14))
        repeat(4) {
            limiter.acquirePermit("10.0.0.1", "+48500100200")
            limiter.recordFailure("10.0.0.1", "+48500100200")
        }

        // At T=15:01, Failure #1 expired, but Failures #2-#5 from T=14:00 must STILL be tracked!
        clock.advance(Duration.ofSeconds(61))
        assertDoesNotThrow { limiter.acquirePermit("10.0.0.1", "+48500100200") }
        limiter.recordFailure("10.0.0.1", "+48500100200")

        // Now we have 5 active failures (4 from T=14:00 + 1 from T=15:01) -> next attempt MUST be blocked
        assertThrows(TooManyRequestsException::class.java) {
            limiter.acquirePermit("10.0.0.1", "+48500100200")
        }
    }

    @Test
    fun `blocks concurrent in-flight burst beyond maxAttempts and releases on unexpected error`() {
        val clock = MutableClock(Instant.parse("2026-12-09T12:00:00Z"))
        val limiter = LoginRateLimiter(
            properties = LoginRateLimitProperties(maxAttempts = 5, window = Duration.ofMinutes(15)),
            clock = clock
        )

        // 5 concurrent logins in-flight (before BCrypt finishes)
        repeat(5) {
            assertDoesNotThrow { limiter.acquirePermit("10.0.0.1", "+48500100200") }
        }

        // 6th concurrent login is immediately rejected with 429
        assertThrows(TooManyRequestsException::class.java) {
            limiter.acquirePermit("10.0.0.1", "+48500100200")
        }

        // Releasing one slot due to unexpected error frees capacity
        limiter.releaseOnUnexpectedError("10.0.0.1", "+48500100200")
        assertDoesNotThrow { limiter.acquirePermit("10.0.0.1", "+48500100200") }
    }

    @Test
    fun `resets counter after successful login`() {
        val clock = MutableClock(Instant.parse("2026-12-09T12:00:00Z"))
        val limiter = LoginRateLimiter(
            properties = LoginRateLimitProperties(maxAttempts = 5, window = Duration.ofMinutes(15)),
            clock = clock
        )

        repeat(4) {
            limiter.acquirePermit("10.0.0.1", "+48500100200")
            limiter.recordFailure("10.0.0.1", "+48500100200")
        }
        limiter.acquirePermit("10.0.0.1", "+48500100200")
        limiter.recordSuccess("10.0.0.1", "+48500100200")

        repeat(5) {
            assertDoesNotThrow { limiter.acquirePermit("10.0.0.1", "+48500100200") }
            limiter.recordFailure("10.0.0.1", "+48500100200")
        }
        assertThrows(TooManyRequestsException::class.java) {
            limiter.acquirePermit("10.0.0.1", "+48500100200")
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

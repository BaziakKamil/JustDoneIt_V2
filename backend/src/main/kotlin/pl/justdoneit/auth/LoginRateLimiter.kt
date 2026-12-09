package pl.justdoneit.auth

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import org.springframework.stereotype.Component
import pl.justdoneit.config.LoginRateLimitProperties
import pl.justdoneit.shared.TooManyRequestsException
import pl.justdoneit.shared.toCaffeineTicker
import java.time.Clock
import java.time.Duration
import java.time.Instant

@Component
class LoginRateLimiter(
    private val properties: LoginRateLimitProperties,
    private val clock: Clock
) {
    private val attemptsCache: Cache<String, AttemptState> = Caffeine.newBuilder()
        .maximumSize(MAX_TRACKED_KEYS)
        .expireAfterWrite(properties.window)
        .ticker(clock.toCaffeineTicker())
        .build()

    fun acquirePermit(clientIp: String, phoneKey: String) {
        val key = buildKey(clientIp, phoneKey)
        val now = clock.instant()
        val cutoff = now.minus(properties.window)
        var retryAfterSeconds: Long? = null

        attemptsCache.asMap().compute(key) { _, existing ->
            val activeFailures = existing?.failedAttempts?.filter { it.isAfter(cutoff) }.orEmpty()
            val inFlight = existing?.inFlight ?: 0
            if (activeFailures.size + inFlight >= properties.maxAttempts) {
                retryAfterSeconds = computeRetryAfterSeconds(now, activeFailures)
                AttemptState(failedAttempts = activeFailures, inFlight = inFlight)
            } else {
                AttemptState(failedAttempts = activeFailures, inFlight = inFlight + 1)
            }
        }

        retryAfterSeconds?.let { throw TooManyRequestsException(retryAfterSeconds = it) }
    }

    fun recordFailure(clientIp: String, phoneKey: String) {
        val key = buildKey(clientIp, phoneKey)
        val now = clock.instant()
        val cutoff = now.minus(properties.window)

        attemptsCache.asMap().compute(key) { _, existing ->
            val activeFailures = existing?.failedAttempts?.filter { it.isAfter(cutoff) }.orEmpty()
            val remainingInFlight = maxOf(0, (existing?.inFlight ?: 0) - 1)
            AttemptState(failedAttempts = activeFailures + now, inFlight = remainingInFlight)
        }
    }

    fun recordSuccess(clientIp: String, phoneKey: String) {
        val key = buildKey(clientIp, phoneKey)
        attemptsCache.asMap().compute(key) { _, existing ->
            val remainingInFlight = maxOf(0, (existing?.inFlight ?: 0) - 1)
            if (remainingInFlight == 0) {
                null
            } else {
                AttemptState(failedAttempts = emptyList(), inFlight = remainingInFlight)
            }
        }
    }

    fun releaseOnUnexpectedError(clientIp: String, phoneKey: String) {
        val key = buildKey(clientIp, phoneKey)
        val cutoff = clock.instant().minus(properties.window)
        attemptsCache.asMap().computeIfPresent(key) { _, existing ->
            val activeFailures = existing.failedAttempts.filter { it.isAfter(cutoff) }
            val remainingInFlight = maxOf(0, existing.inFlight - 1)
            if (activeFailures.isEmpty() && remainingInFlight == 0) {
                null
            } else {
                AttemptState(failedAttempts = activeFailures, inFlight = remainingInFlight)
            }
        }
    }

    fun clear() {
        attemptsCache.invalidateAll()
    }

    private fun computeRetryAfterSeconds(now: Instant, activeFailures: List<Instant>): Long {
        val oldest = activeFailures.firstOrNull() ?: return 1L
        val remaining = Duration.between(now, oldest.plus(properties.window))
        val ceilSeconds = remaining.seconds + if (remaining.nano > 0) 1L else 0L
        return maxOf(1L, ceilSeconds)
    }

    private fun buildKey(clientIp: String, phoneKey: String): String =
        "${clientIp.trim()}|${phoneKey.trim().lowercase()}"

    private data class AttemptState(
        val failedAttempts: List<Instant>,
        val inFlight: Int
    )

    companion object {
        private const val MAX_TRACKED_KEYS = 100_000L
    }
}

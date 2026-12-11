package pl.justdoneit.auth

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import org.springframework.stereotype.Component
import pl.justdoneit.shared.TooManyRequestsException
import pl.justdoneit.shared.toCaffeineTicker
import java.net.Inet6Address
import java.net.InetAddress
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID

@Component
class LoginRateLimiter(
    private val properties: LoginRateLimitProperties,
    private val clock: Clock
) {
    private val ipAndPhoneBucket = SlidingWindowBucket(properties.maxAttempts, properties.window, clock)
    private val ipBucket = SlidingWindowBucket(properties.maxAttemptsPerIp, properties.window, clock)
    private val phoneBucket = SlidingWindowBucket(properties.maxAttemptsPerPhone, properties.window, clock)
    private val changePasswordBucket = SlidingWindowBucket(properties.maxAttempts, properties.window, clock)
    private val authEndpointIpBucket = FixedCountWindowBucket(
        maxRequests = properties.authEndpointMaxRequestsPerMinute,
        window = Duration.ofMinutes(1),
        clock = clock
    )

    fun acquireLoginPermit(clientIp: String, phoneKey: String, isNormalizedPhone: Boolean) {
        val ipKey = normalizeIpKey(clientIp)
        val normalizedPhoneKey = normalizeKey(phoneKey)
        val compositeKey = "$ipKey|$normalizedPhoneKey"

        ipBucket.acquire(ipKey)
        try {
            if (isNormalizedPhone) {
                phoneBucket.acquire(normalizedPhoneKey)
            }
            try {
                ipAndPhoneBucket.acquire(compositeKey)
            } catch (ex: RuntimeException) {
                if (isNormalizedPhone) {
                    phoneBucket.releaseUnexpected(normalizedPhoneKey)
                }
                throw ex
            }
        } catch (ex: RuntimeException) {
            ipBucket.releaseUnexpected(ipKey)
            throw ex
        }
    }

    fun recordLoginFailure(clientIp: String, phoneKey: String, isNormalizedPhone: Boolean) {
        val ipKey = normalizeIpKey(clientIp)
        val normalizedPhoneKey = normalizeKey(phoneKey)
        ipAndPhoneBucket.recordFailure("$ipKey|$normalizedPhoneKey")
        ipBucket.recordFailure(ipKey)
        if (isNormalizedPhone) {
            phoneBucket.recordFailure(normalizedPhoneKey)
        }
    }

    fun recordLoginSuccess(clientIp: String, phoneKey: String, isNormalizedPhone: Boolean) {
        val ipKey = normalizeIpKey(clientIp)
        val normalizedPhoneKey = normalizeKey(phoneKey)
        ipAndPhoneBucket.recordSuccess("$ipKey|$normalizedPhoneKey")
        ipBucket.releaseUnexpected(ipKey)
        if (isNormalizedPhone) {
            phoneBucket.releaseUnexpected(normalizedPhoneKey)
        }
    }

    fun releaseLoginOnUnexpectedError(clientIp: String, phoneKey: String, isNormalizedPhone: Boolean) {
        val ipKey = normalizeIpKey(clientIp)
        val normalizedPhoneKey = normalizeKey(phoneKey)
        ipAndPhoneBucket.releaseUnexpected("$ipKey|$normalizedPhoneKey")
        ipBucket.releaseUnexpected(ipKey)
        if (isNormalizedPhone) {
            phoneBucket.releaseUnexpected(normalizedPhoneKey)
        }
    }

    fun acquireChangePasswordPermit(userId: UUID) {
        changePasswordBucket.acquire(userId.toString())
    }

    fun recordChangePasswordFailure(userId: UUID) {
        changePasswordBucket.recordFailure(userId.toString())
    }

    fun recordChangePasswordSuccess(userId: UUID) {
        changePasswordBucket.recordSuccess(userId.toString())
    }

    fun releaseChangePasswordOnUnexpectedError(userId: UUID) {
        changePasswordBucket.releaseUnexpected(userId.toString())
    }

    fun checkAuthEndpointRateLimit(clientIp: String, endpoint: String) {
        authEndpointIpBucket.checkAndRecord("${normalizeIpKey(clientIp)}|$endpoint")
    }

    fun clear() {
        ipAndPhoneBucket.clear()
        ipBucket.clear()
        phoneBucket.clear()
        changePasswordBucket.clear()
        authEndpointIpBucket.clear()
    }

    private fun normalizeKey(value: String): String = value.trim().lowercase()

    internal fun normalizeIpKey(rawIp: String): String {
        val trimmed = rawIp.trim().substringBefore('%')
        if (trimmed.isEmpty()) return "unknown"
        return try {
            val address = InetAddress.ofLiteral(trimmed)
            val bytes = address.address
            // Unwrap IPv4-mapped IPv6 (::ffff:a.b.c.d) to canonical IPv4; mask IPv6 to /64 prefix
            if (address is Inet6Address && bytes.size == 16) {
                val masked = bytes.copyOf()
                for (i in 8 until 16) {
                    masked[i] = 0
                }
                "${InetAddress.getByAddress(masked).hostAddress}/64"
            } else {
                address.hostAddress
            }
        } catch (_: Exception) {
            normalizeKey(trimmed)
        }
    }

    private class SlidingWindowBucket(
        private val maxAttempts: Int,
        private val window: Duration,
        private val clock: Clock
    ) {
        private val cache: Cache<String, AttemptState> = Caffeine.newBuilder()
            .maximumSize(MAX_TRACKED_KEYS)
            .expireAfterWrite(window)
            .ticker(clock.toCaffeineTicker())
            .build()

        fun acquire(key: String) {
            val now = clock.instant()
            val cutoff = now.minus(window)
            var retryAfterSeconds: Long? = null

            cache.asMap().compute(key) { _, existing ->
                val activeFailures = existing?.failedAttempts?.filter { it.isAfter(cutoff) }.orEmpty()
                val inFlight = existing?.inFlight ?: 0
                if (activeFailures.size + inFlight >= maxAttempts) {
                    retryAfterSeconds = computeRetryAfterSeconds(now, activeFailures)
                    AttemptState(failedAttempts = activeFailures, inFlight = inFlight)
                } else {
                    AttemptState(failedAttempts = activeFailures, inFlight = inFlight + 1)
                }
            }

            retryAfterSeconds?.let { throw TooManyRequestsException(retryAfterSeconds = it) }
        }

        fun recordFailure(key: String) {
            val now = clock.instant()
            val cutoff = now.minus(window)
            cache.asMap().compute(key) { _, existing ->
                val activeFailures = existing?.failedAttempts?.filter { it.isAfter(cutoff) }.orEmpty()
                val remainingInFlight = maxOf(0, (existing?.inFlight ?: 0) - 1)
                AttemptState(failedAttempts = activeFailures + now, inFlight = remainingInFlight)
            }
        }

        fun recordSuccess(key: String) {
            cache.asMap().compute(key) { _, existing ->
                val remainingInFlight = maxOf(0, (existing?.inFlight ?: 0) - 1)
                if (remainingInFlight == 0) null else AttemptState(emptyList(), remainingInFlight)
            }
        }

        fun releaseUnexpected(key: String) {
            val cutoff = clock.instant().minus(window)
            cache.asMap().computeIfPresent(key) { _, existing ->
                val activeFailures = existing.failedAttempts.filter { it.isAfter(cutoff) }
                val remainingInFlight = maxOf(0, existing.inFlight - 1)
                if (activeFailures.isEmpty() && remainingInFlight == 0) {
                    null
                } else {
                    AttemptState(activeFailures, remainingInFlight)
                }
            }
        }

        fun clear() = cache.invalidateAll()

        private fun computeRetryAfterSeconds(now: Instant, activeFailures: List<Instant>): Long {
            val oldest = activeFailures.firstOrNull() ?: return 1L
            val remaining = Duration.between(now, oldest.plus(window))
            val ceilSeconds = remaining.seconds + if (remaining.nano > 0) 1L else 0L
            return maxOf(1L, ceilSeconds)
        }
    }

    private class FixedCountWindowBucket(
        private val maxRequests: Int,
        private val window: Duration,
        private val clock: Clock
    ) {
        private val cache: Cache<String, List<Instant>> = Caffeine.newBuilder()
            .maximumSize(MAX_TRACKED_KEYS)
            .expireAfterWrite(window)
            .ticker(clock.toCaffeineTicker())
            .build()

        fun checkAndRecord(key: String) {
            val now = clock.instant()
            val cutoff = now.minus(window)
            var retryAfterSeconds: Long? = null

            cache.asMap().compute(key) { _, existing ->
                val active = existing?.filter { it.isAfter(cutoff) }.orEmpty()
                if (active.size >= maxRequests) {
                    val remaining = Duration.between(now, active.first().plus(window))
                    val ceilSeconds = remaining.seconds + if (remaining.nano > 0) 1L else 0L
                    retryAfterSeconds = maxOf(1L, ceilSeconds)
                    active
                } else {
                    active + now
                }
            }

            retryAfterSeconds?.let {
                throw TooManyRequestsException(
                    retryAfterSeconds = it,
                    message = "Too many requests. Please try again later."
                )
            }
        }

        fun clear() = cache.invalidateAll()
    }

    private data class AttemptState(
        val failedAttempts: List<Instant>,
        val inFlight: Int
    )

    companion object {
        private const val MAX_TRACKED_KEYS = 100_000L
    }
}

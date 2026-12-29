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
import java.util.Locale
import java.util.UUID

@Component
class LoginRateLimiter(
    private val properties: LoginRateLimitProperties,
    private val clock: Clock
) {
    private val ipAndUsernameBucket = SlidingWindowBucket<IpTenantUserKey>(properties.maxAttempts, properties.window, clock)
    private val ipBucket = SlidingWindowBucket<String>(properties.maxAttemptsPerIp, properties.window, clock)
    private val usernameBucket = SlidingWindowBucket<TenantUserKey>(properties.maxAttemptsPerUsername, properties.window, clock)
    private val changePasswordBucket = SlidingWindowBucket<UUID>(properties.maxAttempts, properties.window, clock)
    private val authEndpointIpBucket = FixedCountWindowBucket<IpEndpointKey>(
        maxRequests = properties.authEndpointMaxRequestsPerMinute,
        window = Duration.ofMinutes(1),
        clock = clock
    )
    private val forgotPasswordIpBucket = FixedCountWindowBucket<String>(
        maxRequests = properties.forgotPasswordMaxRequestsPerWindow,
        window = properties.window,
        clock = clock
    )
    private val resetConfirmIpBucket = FixedCountWindowBucket<String>(
        maxRequests = properties.resetConfirmMaxRequestsPerWindow,
        window = properties.window,
        clock = clock
    )
    private val resetConfirmCompositeBucket = FixedCountWindowBucket<IpTenantUserKey>(
        maxRequests = properties.resetConfirmMaxRequestsPerIpAndIdentifier,
        window = properties.window,
        clock = clock
    )

    fun acquireLoginPermit(
        clientIp: String,
        usernameKey: String,
        isNormalizedUsername: Boolean,
        tenantKey: String = PLATFORM_TENANT_KEY
    ) {
        val ipKey = normalizeIpKey(clientIp)
        val tenantUserKey = TenantUserKey(normalizeKey(tenantKey), normalizeKey(usernameKey))
        val compositeKey = IpTenantUserKey(ipKey, tenantUserKey.tenant, tenantUserKey.user)

        ipBucket.acquire(ipKey)
        try {
            if (isNormalizedUsername) {
                usernameBucket.acquire(tenantUserKey)
            }
            try {
                ipAndUsernameBucket.acquire(compositeKey)
            } catch (ex: RuntimeException) {
                if (isNormalizedUsername) {
                    usernameBucket.releaseUnexpected(tenantUserKey)
                }
                throw ex
            }
        } catch (ex: RuntimeException) {
            ipBucket.releaseUnexpected(ipKey)
            throw ex
        }
    }

    fun recordLoginFailure(
        clientIp: String,
        usernameKey: String,
        isNormalizedUsername: Boolean,
        tenantKey: String = PLATFORM_TENANT_KEY
    ) {
        val ipKey = normalizeIpKey(clientIp)
        val tenantUserKey = TenantUserKey(normalizeKey(tenantKey), normalizeKey(usernameKey))
        ipAndUsernameBucket.recordFailure(IpTenantUserKey(ipKey, tenantUserKey.tenant, tenantUserKey.user))
        ipBucket.recordFailure(ipKey)
        if (isNormalizedUsername) {
            usernameBucket.recordFailure(tenantUserKey)
        }
    }

    fun recordLoginSuccess(
        clientIp: String,
        usernameKey: String,
        isNormalizedUsername: Boolean,
        tenantKey: String = PLATFORM_TENANT_KEY
    ) {
        val ipKey = normalizeIpKey(clientIp)
        val tenantUserKey = TenantUserKey(normalizeKey(tenantKey), normalizeKey(usernameKey))
        ipAndUsernameBucket.recordSuccess(IpTenantUserKey(ipKey, tenantUserKey.tenant, tenantUserKey.user))
        ipBucket.releaseUnexpected(ipKey)
        if (isNormalizedUsername) {
            usernameBucket.releaseUnexpected(tenantUserKey)
        }
    }

    fun releaseLoginOnUnexpectedError(
        clientIp: String,
        usernameKey: String,
        isNormalizedUsername: Boolean,
        tenantKey: String = PLATFORM_TENANT_KEY
    ) {
        val ipKey = normalizeIpKey(clientIp)
        val tenantUserKey = TenantUserKey(normalizeKey(tenantKey), normalizeKey(usernameKey))
        ipAndUsernameBucket.releaseUnexpected(IpTenantUserKey(ipKey, tenantUserKey.tenant, tenantUserKey.user))
        ipBucket.releaseUnexpected(ipKey)
        if (isNormalizedUsername) {
            usernameBucket.releaseUnexpected(tenantUserKey)
        }
    }

    fun acquireChangePasswordPermit(userId: UUID) {
        changePasswordBucket.acquire(userId)
    }

    fun recordChangePasswordFailure(userId: UUID) {
        changePasswordBucket.recordFailure(userId)
    }

    fun recordChangePasswordSuccess(userId: UUID) {
        changePasswordBucket.recordSuccess(userId)
    }

    fun releaseChangePasswordOnUnexpectedError(userId: UUID) {
        changePasswordBucket.releaseUnexpected(userId)
    }

    fun checkAuthEndpointRateLimit(clientIp: String, endpoint: String) {
        authEndpointIpBucket.checkAndRecord(IpEndpointKey(normalizeIpKey(clientIp), endpoint))
    }

    fun checkForgotPasswordRateLimit(clientIp: String) {
        forgotPasswordIpBucket.checkAndRecord(normalizeIpKey(clientIp))
    }

    fun checkResetConfirmRateLimit(
        clientIp: String,
        identifierKey: String,
        tenantKey: String = PLATFORM_TENANT_KEY
    ) {
        val ipKey = normalizeIpKey(clientIp)
        resetConfirmIpBucket.checkAndRecord(ipKey)
        resetConfirmCompositeBucket.checkAndRecord(
            IpTenantUserKey(ipKey, normalizeKey(tenantKey), normalizeKey(identifierKey))
        )
    }

    fun clear() {
        ipAndUsernameBucket.clear()
        ipBucket.clear()
        usernameBucket.clear()
        changePasswordBucket.clear()
        authEndpointIpBucket.clear()
        forgotPasswordIpBucket.clear()
        resetConfirmIpBucket.clear()
        resetConfirmCompositeBucket.clear()
    }

    private fun normalizeKey(value: String): String = value.trim().lowercase(Locale.ROOT)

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

    private data class TenantUserKey(val tenant: String, val user: String)
    private data class IpTenantUserKey(val ip: String, val tenant: String, val user: String)
    private data class IpEndpointKey(val ip: String, val endpoint: String)

    private class SlidingWindowBucket<K : Any>(
        private val maxAttempts: Int,
        private val window: Duration,
        private val clock: Clock
    ) {
        private val cache: Cache<K, AttemptState> = Caffeine.newBuilder()
            .maximumSize(MAX_TRACKED_KEYS)
            .expireAfterWrite(window)
            .ticker(clock.toCaffeineTicker())
            .build()

        fun acquire(key: K) {
            val now = clock.instant()
            val cutoff = now.minus(window)
            var retryAfterSeconds: Long? = null

            cache.asMap().compute(key) { _, existing ->
                val activeFailures = existing?.failedAttempts?.filter { it.isAfter(cutoff) }.orEmpty()
                val inFlight = existing?.inFlight ?: 0
                if (activeFailures.size + inFlight >= maxAttempts) {
                    retryAfterSeconds = computeRetryAfterSeconds(now, activeFailures.firstOrNull(), window)
                    AttemptState(failedAttempts = activeFailures, inFlight = inFlight)
                } else {
                    AttemptState(failedAttempts = activeFailures, inFlight = inFlight + 1)
                }
            }

            retryAfterSeconds?.let { throw TooManyRequestsException(retryAfterSeconds = it) }
        }

        fun recordFailure(key: K) {
            val now = clock.instant()
            val cutoff = now.minus(window)
            cache.asMap().compute(key) { _, existing ->
                val activeFailures = existing?.failedAttempts?.filter { it.isAfter(cutoff) }.orEmpty()
                val remainingInFlight = maxOf(0, (existing?.inFlight ?: 0) - 1)
                AttemptState(failedAttempts = activeFailures + now, inFlight = remainingInFlight)
            }
        }

        fun recordSuccess(key: K) {
            cache.asMap().compute(key) { _, existing ->
                val remainingInFlight = maxOf(0, (existing?.inFlight ?: 0) - 1)
                if (remainingInFlight == 0) null else AttemptState(emptyList(), remainingInFlight)
            }
        }

        fun releaseUnexpected(key: K) {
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
    }

    private class FixedCountWindowBucket<K : Any>(
        private val maxRequests: Int,
        private val window: Duration,
        private val clock: Clock
    ) {
        private val cache: Cache<K, List<Instant>> = Caffeine.newBuilder()
            .maximumSize(MAX_TRACKED_KEYS)
            .expireAfterWrite(window)
            .ticker(clock.toCaffeineTicker())
            .build()

        fun checkAndRecord(key: K) {
            val now = clock.instant()
            val cutoff = now.minus(window)
            var retryAfterSeconds: Long? = null

            cache.asMap().compute(key) { _, existing ->
                val active = existing?.filter { it.isAfter(cutoff) }.orEmpty()
                if (active.size >= maxRequests) {
                    retryAfterSeconds = computeRetryAfterSeconds(now, active.firstOrNull(), window)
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
        const val PLATFORM_TENANT_KEY = "__platform__"
        const val INVALID_TENANT_KEY = "__invalid__"
        private const val MAX_TRACKED_KEYS = 100_000L

        private fun computeRetryAfterSeconds(now: Instant, oldest: Instant?, window: Duration): Long {
            if (oldest == null) return 1L
            val remaining = Duration.between(now, oldest.plus(window))
            val ceilSeconds = remaining.seconds + if (remaining.nano > 0) 1L else 0L
            return maxOf(1L, ceilSeconds)
        }
    }
}

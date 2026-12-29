package pl.justdoneit.auth

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import org.springframework.stereotype.Component
import pl.justdoneit.shared.UserRole
import pl.justdoneit.shared.toCaffeineTicker
import pl.justdoneit.user.UserRepository
import java.time.Clock
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

data class UserAuthState(
    val userId: UUID,
    val companyId: UUID?,
    val role: UserRole,
    val isActive: Boolean,
    val companyActive: Boolean,
    val mustChangePassword: Boolean,
    val tokenVersion: Long
)

@Component
class UserAuthStateCache(
    private val userRepository: UserRepository,
    authCacheProperties: AuthCacheProperties,
    clock: Clock
) {
    private val cache: Cache<UUID, CachedAuthState> = Caffeine.newBuilder()
        .maximumSize(MAX_CACHED_USERS)
        .expireAfterWrite(authCacheProperties.userStateCacheTtl)
        .ticker(clock.toCaffeineTicker())
        .build()

    // Single monotonic invalidation epoch guards against a concurrent getOrLoad caching pre-eviction DB reads with O(1) memory.
    private val evictionEpoch = AtomicLong(0L)

    fun getOrLoad(userId: UUID): UserAuthState? {
        cache.getIfPresent(userId)?.let { return it.state }

        val epochBeforeLoad = evictionEpoch.get()
        val loaded = loadSnapshot(userId)

        val entry = CachedAuthState(loaded)
        val stored = cache.asMap().compute(userId) { _, existing ->
            if (evictionEpoch.get() == epochBeforeLoad) entry else existing
        }
        if (stored === entry && evictionEpoch.get() != epochBeforeLoad) {
            cache.asMap().remove(userId, entry)
        }
        return loaded
    }

    fun evict(userId: UUID) {
        evictionEpoch.incrementAndGet()
        cache.asMap().remove(userId)
    }

    fun evictCompany(companyId: UUID) {
        evictionEpoch.incrementAndGet()
        cache.asMap().entries.removeIf { entry ->
            entry.value.state?.companyId == companyId
        }
    }

    fun evictAll() {
        evictionEpoch.incrementAndGet()
        cache.invalidateAll()
    }

    // Identity-based wrapper (intentionally not a data class) so remove(key, entry) only evicts this exact load.
    private class CachedAuthState(val state: UserAuthState?)

    private fun loadSnapshot(userId: UUID): UserAuthState? {
        val row = userRepository.findAuthStateSnapshotById(userId).firstOrNull() ?: return null
        return UserAuthState(
            userId = row[0] as UUID,
            companyId = row[1] as UUID?,
            role = row[2] as UserRole,
            isActive = row[3] as Boolean,
            companyActive = row[4] as Boolean,
            mustChangePassword = row[5] as Boolean,
            tokenVersion = (row[6] as Number).toLong()
        )
    }

    companion object {
        private const val MAX_CACHED_USERS = 10_000L
    }
}

package pl.justdoneit.auth

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import org.springframework.stereotype.Component
import pl.justdoneit.shared.UserRole
import pl.justdoneit.shared.toCaffeineTicker
import pl.justdoneit.user.UserRepository
import java.time.Clock
import java.util.Optional
import java.util.UUID

data class UserAuthState(
    val userId: UUID,
    val role: UserRole,
    val isActive: Boolean,
    val mustChangePassword: Boolean,
    val tokenVersion: Long
)

@Component
class UserAuthStateCache(
    private val userRepository: UserRepository,
    authCacheProperties: AuthCacheProperties,
    clock: Clock
) {
    private val cache: Cache<UUID, Optional<UserAuthState>> = Caffeine.newBuilder()
        .maximumSize(MAX_CACHED_USERS)
        .expireAfterWrite(authCacheProperties.userStateCacheTtl)
        .ticker(clock.toCaffeineTicker())
        .build()

    fun getOrLoad(userId: UUID): UserAuthState? =
        cache.get(userId) { id ->
            val user = userRepository.findById(id).orElse(null)
            Optional.ofNullable(
                user?.let {
                    UserAuthState(
                        userId = it.id,
                        role = it.role,
                        isActive = it.isActive,
                        mustChangePassword = it.mustChangePassword,
                        tokenVersion = it.tokenVersion
                    )
                }
            )
        }.orElse(null)

    fun evict(userId: UUID) {
        cache.invalidate(userId)
    }

    fun evictAll() {
        cache.invalidateAll()
    }

    companion object {
        private const val MAX_CACHED_USERS = 10_000L
    }
}

package pl.justdoneit.auth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import pl.justdoneit.config.AuthCacheProperties
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserRepository
import pl.justdoneit.user.UserRole
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Optional

class UserAuthStateCacheTest {

    @Test
    fun `caches user auth state for configured TTL and reloads after expiration or explicit eviction`() {
        val clock = MutableClock(Instant.parse("2026-12-09T12:00:00Z"))
        val userRepository = mock(UserRepository::class.java)
        val user = UserEntity(
            fullName = "Jan Kowalski",
            phone = "+48500111222",
            specialization = "hydraulik",
            role = UserRole.WORKER,
            passwordHash = "hash",
            isActive = true
        )
        `when`(userRepository.findById(user.id)).thenReturn(Optional.of(user))

        val cache = UserAuthStateCache(
            userRepository = userRepository,
            authCacheProperties = AuthCacheProperties(userStateCacheTtl = Duration.ofSeconds(30)),
            clock = clock
        )

        // First load hits DB, second load within TTL hits cache
        assertTrue(checkNotNull(cache.getOrLoad(user.id)).isActive)
        assertTrue(checkNotNull(cache.getOrLoad(user.id)).isActive)
        verify(userRepository, times(1)).findById(user.id)

        // Explicit eviction forces reload immediately
        user.isActive = false
        cache.evict(user.id)
        assertFalse(checkNotNull(cache.getOrLoad(user.id)).isActive)
        verify(userRepository, times(2)).findById(user.id)

        // Advancing past 30s TTL forces reload
        user.isActive = true
        clock.advance(Duration.ofSeconds(31))
        assertEquals(true, checkNotNull(cache.getOrLoad(user.id)).isActive)
        verify(userRepository, times(3)).findById(user.id)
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

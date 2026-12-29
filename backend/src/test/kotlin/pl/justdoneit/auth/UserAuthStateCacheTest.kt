package pl.justdoneit.auth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import pl.justdoneit.shared.UserRole
import pl.justdoneit.user.UserRepository
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

class UserAuthStateCacheTest {

    @Test
    fun `caches user auth state for configured TTL and reloads after expiration or explicit eviction`() {
        val clock = MutableClock(Instant.parse("2026-12-09T12:00:00Z"))
        val userRepository = mock(UserRepository::class.java)
        val userId = UUID.randomUUID()
        val companyId = UUID.randomUUID()
        var isActive = true
        var companyActive = true

        `when`(userRepository.findAuthStateSnapshotById(userId)).thenAnswer {
            listOf(arrayOf<Any?>(userId, companyId, UserRole.WORKER, isActive, companyActive, false, 0L))
        }

        val cache = UserAuthStateCache(
            userRepository = userRepository,
            authCacheProperties = AuthCacheProperties(userStateCacheTtl = Duration.ofSeconds(30)),
            clock = clock
        )

        // First load hits DB, second load within TTL hits cache
        assertTrue(checkNotNull(cache.getOrLoad(userId)).isActive)
        assertTrue(checkNotNull(cache.getOrLoad(userId)).companyActive)
        verify(userRepository, times(1)).findAuthStateSnapshotById(userId)

        // Explicit user eviction forces reload immediately
        isActive = false
        cache.evict(userId)
        assertFalse(checkNotNull(cache.getOrLoad(userId)).isActive)
        verify(userRepository, times(2)).findAuthStateSnapshotById(userId)

        // Company eviction forces reload for users in that company
        companyActive = false
        cache.evictCompany(companyId)
        assertFalse(checkNotNull(cache.getOrLoad(userId)).companyActive)
        verify(userRepository, times(3)).findAuthStateSnapshotById(userId)

        // Advancing past 30s TTL forces reload
        isActive = true
        companyActive = true
        clock.advance(Duration.ofSeconds(31))
        assertEquals(true, checkNotNull(cache.getOrLoad(userId)).isActive)
        assertTrue(checkNotNull(cache.getOrLoad(userId)).companyActive)
        verify(userRepository, times(4)).findAuthStateSnapshotById(userId)
    }

    @Test
    fun `does not cache stale snapshot when evictCompany runs concurrently during DB load`() {
        val clock = MutableClock(Instant.parse("2026-12-09T12:00:00Z"))
        val userRepository = mock(UserRepository::class.java)
        val userId = UUID.randomUUID()
        val companyId = UUID.randomUUID()
        lateinit var cache: UserAuthStateCache
        var loadCount = 0

        `when`(userRepository.findAuthStateSnapshotById(userId)).thenAnswer {
            loadCount += 1
            if (loadCount == 1) {
                // Simulate suspension committing + evictCompany running before first load returns
                cache.evictCompany(companyId)
                listOf(arrayOf<Any?>(userId, companyId, UserRole.WORKER, true, true, false, 0L))
            } else {
                listOf(arrayOf<Any?>(userId, companyId, UserRole.WORKER, true, false, false, 1L))
            }
        }

        cache = UserAuthStateCache(
            userRepository = userRepository,
            authCacheProperties = AuthCacheProperties(userStateCacheTtl = Duration.ofSeconds(30)),
            clock = clock
        )

        // First call returns the read row, but must NOT populate the cache because epoch advanced
        cache.getOrLoad(userId)
        val reloaded = checkNotNull(cache.getOrLoad(userId))
        assertFalse(reloaded.companyActive)
        assertEquals(1L, reloaded.tokenVersion)
        verify(userRepository, times(2)).findAuthStateSnapshotById(userId)
    }

    @Test
    fun `does not cache stale snapshot when evict runs concurrently during DB load`() {
        val clock = MutableClock(Instant.parse("2026-12-09T12:00:00Z"))
        val userRepository = mock(UserRepository::class.java)
        val userId = UUID.randomUUID()
        val companyId = UUID.randomUUID()
        lateinit var cache: UserAuthStateCache
        var loadCount = 0

        `when`(userRepository.findAuthStateSnapshotById(userId)).thenAnswer {
            loadCount += 1
            if (loadCount == 1) {
                // Simulate deactivation committing + evict running before first load returns
                cache.evict(userId)
                listOf(arrayOf<Any?>(userId, companyId, UserRole.WORKER, true, true, false, 0L))
            } else {
                listOf(arrayOf<Any?>(userId, companyId, UserRole.WORKER, false, true, false, 1L))
            }
        }

        cache = UserAuthStateCache(
            userRepository = userRepository,
            authCacheProperties = AuthCacheProperties(userStateCacheTtl = Duration.ofSeconds(30)),
            clock = clock
        )

        // First call returns the read row, but must NOT populate the cache because epoch advanced
        cache.getOrLoad(userId)
        val reloaded = checkNotNull(cache.getOrLoad(userId))
        assertFalse(reloaded.isActive)
        assertEquals(1L, reloaded.tokenVersion)
        verify(userRepository, times(2)).findAuthStateSnapshotById(userId)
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

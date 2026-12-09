package pl.justdoneit.auth

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.time.Clock
import java.time.Instant
import java.util.UUID

@Service
class UserSessionService(
    private val refreshTokenRepository: RefreshTokenRepository,
    private val userAuthStateCache: UserAuthStateCache,
    private val clock: Clock
) {
    @Transactional
    fun invalidateUserSessions(userId: UUID, now: Instant? = null) {
        refreshTokenRepository.revokeAllByUserId(userId, now ?: clock.instant())
        evictCacheAfterCommit(userId)
    }

    private fun evictCacheAfterCommit(userId: UUID) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(object : TransactionSynchronization {
                override fun afterCommit() {
                    userAuthStateCache.evict(userId)
                }
            })
        } else {
            userAuthStateCache.evict(userId)
        }
    }
}

package pl.justdoneit.auth

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import pl.justdoneit.shared.UserSessionInvalidator
import java.time.Clock
import java.time.Instant
import java.util.UUID

@Service
class UserSessionService(
    private val refreshTokenRepository: RefreshTokenRepository,
    private val userAuthStateCache: UserAuthStateCache,
    private val clock: Clock
) : UserSessionInvalidator {

    @Transactional
    override fun invalidateUserSessions(userId: UUID, now: Instant?) {
        refreshTokenRepository.revokeAllByUserId(userId, now ?: clock.instant())
        evictAuthStateCache(userId)
    }

    override fun evictAuthStateCache(userId: UUID) {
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

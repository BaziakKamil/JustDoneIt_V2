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
    private val passwordResetTokenRepository: PasswordResetTokenRepository,
    private val refreshTokenRepository: RefreshTokenRepository,
    private val userAuthStateCache: UserAuthStateCache,
    private val clock: Clock
) : UserSessionInvalidator {

    @Transactional
    override fun invalidateUserSessions(userId: UUID, now: Instant?) {
        val effectiveNow = now ?: clock.instant()
        // Lock order: users -> password_reset_tokens -> refresh_tokens
        passwordResetTokenRepository.revokeAllActiveByUserId(userId, effectiveNow)
        refreshTokenRepository.revokeAllByUserId(userId, effectiveNow)
        evictAuthStateCache(userId)
    }

    @Transactional
    override fun revokePasswordResetTokens(userId: UUID, now: Instant?) {
        passwordResetTokenRepository.revokeAllActiveByUserId(userId, now ?: clock.instant())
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

package pl.justdoneit.auth

import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.temporal.ChronoUnit

@Component
class PasswordResetTokenCleanupJob(
    private val passwordResetTokenRepository: PasswordResetTokenRepository,
    private val clock: Clock
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(cron = "0 30 3 * * *", zone = "UTC")
    @Transactional
    fun purgeExpiredTokens() {
        val cutoff = clock.instant().minus(RETENTION_HOURS_AFTER_EXPIRY, ChronoUnit.HOURS)
        val deletedCount = passwordResetTokenRepository.deleteExpiredOrUsedBefore(cutoff)
        if (deletedCount > 0) {
            log.info("Purged {} expired or used password reset tokens older than {}", deletedCount, cutoff)
        }
    }

    companion object {
        private const val RETENTION_HOURS_AFTER_EXPIRY = 24L
    }
}

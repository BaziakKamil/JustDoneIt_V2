package pl.justdoneit.auth

import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.temporal.ChronoUnit

@Component
class RefreshTokenCleanupJob(
    private val refreshTokenRepository: RefreshTokenRepository,
    private val clock: Clock
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(cron = "0 0 3 * * *", zone = "UTC")
    @Transactional
    fun purgeExpiredTokens() {
        val cutoff = clock.instant().minus(RETENTION_DAYS_AFTER_EXPIRY, ChronoUnit.DAYS)
        val deletedCount = refreshTokenRepository.deleteExpiredBefore(cutoff)
        if (deletedCount > 0) {
            log.info("Purged {} expired refresh tokens older than {}", deletedCount, cutoff)
        }
    }

    companion object {
        private const val RETENTION_DAYS_AFTER_EXPIRY = 7L
    }
}

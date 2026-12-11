package pl.justdoneit.shared

import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Clock

@Component
class IdempotencyRecordCleanupJob(
    private val idempotencyRecordRepository: IdempotencyRecordRepository,
    private val clock: Clock
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(cron = "0 15 * * * *", zone = "UTC")
    @Transactional
    fun purgeExpiredRecords() {
        val now = clock.instant()
        val deletedCount = idempotencyRecordRepository.deleteExpiredBefore(now)
        if (deletedCount > 0) {
            log.info("Purged {} expired idempotency records before {}", deletedCount, now)
        }
    }
}

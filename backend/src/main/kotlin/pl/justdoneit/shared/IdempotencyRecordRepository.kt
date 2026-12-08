package pl.justdoneit.shared

import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant
import java.util.UUID

interface IdempotencyRecordRepository : JpaRepository<IdempotencyRecordEntity, UUID> {
    fun findByUserIdAndEndpointAndIdempotencyKey(
        userId: UUID,
        endpoint: String,
        idempotencyKey: String
    ): IdempotencyRecordEntity?

    fun deleteByExpiresAtBefore(cutoff: Instant): Long
}

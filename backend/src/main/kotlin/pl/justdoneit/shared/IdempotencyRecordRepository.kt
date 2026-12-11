package pl.justdoneit.shared

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.time.Instant
import java.util.UUID

interface IdempotencyRecordRepository : JpaRepository<IdempotencyRecordEntity, UUID> {
    fun findByUserIdAndEndpointAndIdempotencyKey(
        userId: UUID,
        endpoint: String,
        idempotencyKey: String
    ): IdempotencyRecordEntity?

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM IdempotencyRecordEntity r WHERE r.id = :id AND r.expiresAt <= :now")
    fun deleteByIdAndExpiresAtLessThanEqual(id: UUID, now: Instant): Int

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM IdempotencyRecordEntity r WHERE r.expiresAt < :cutoff")
    fun deleteExpiredBefore(cutoff: Instant): Int
}

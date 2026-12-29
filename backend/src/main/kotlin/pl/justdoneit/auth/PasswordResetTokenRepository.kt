package pl.justdoneit.auth

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.time.Instant
import java.util.UUID

interface PasswordResetTokenRepository : JpaRepository<PasswordResetTokenEntity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
        """
        SELECT t FROM PasswordResetTokenEntity t
        WHERE t.userId = :userId
          AND t.usedAt IS NULL
        ORDER BY t.createdAt DESC
        """
    )
    fun findActiveByUserIdForUpdate(userId: UUID): List<PasswordResetTokenEntity>

    fun existsByUserIdAndCreatedAtAfter(userId: UUID, since: Instant): Boolean

    fun countByUserIdAndCreatedAtAfter(userId: UUID, since: Instant): Long

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
        """
        UPDATE PasswordResetTokenEntity t
        SET t.usedAt = :now
        WHERE t.userId = :userId
          AND t.usedAt IS NULL
        """
    )
    fun revokeAllActiveByUserId(userId: UUID, now: Instant): Int

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
        """
        UPDATE PasswordResetTokenEntity t
        SET t.usedAt = :now
        WHERE t.usedAt IS NULL
          AND t.userId IN (SELECT u.id FROM UserEntity u WHERE u.companyId = :companyId)
        """
    )
    fun revokeAllActiveByCompanyId(companyId: UUID, now: Instant): Int

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
        """
        DELETE FROM PasswordResetTokenEntity t
        WHERE t.expiresAt < :cutoff
           OR (t.usedAt IS NOT NULL AND t.usedAt < :cutoff)
        """
    )
    fun deleteExpiredOrUsedBefore(cutoff: Instant): Int
}

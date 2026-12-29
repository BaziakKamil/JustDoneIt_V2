package pl.justdoneit.auth

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.time.Instant
import java.util.UUID

interface RefreshTokenRepository : JpaRepository<RefreshTokenEntity, UUID> {
    fun findByTokenHash(tokenHash: String): RefreshTokenEntity?

    @Query("SELECT t.userId FROM RefreshTokenEntity t WHERE t.tokenHash = :tokenHash")
    fun findUserIdByTokenHash(tokenHash: String): UUID?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM RefreshTokenEntity t WHERE t.tokenHash = :tokenHash")
    fun findByTokenHashForUpdate(tokenHash: String): RefreshTokenEntity?

    fun findAllByFamilyId(familyId: UUID): List<RefreshTokenEntity>

    fun findAllByUserIdAndRevokedAtIsNull(userId: UUID): List<RefreshTokenEntity>

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE RefreshTokenEntity t SET t.revokedAt = :now WHERE t.familyId = :familyId AND t.revokedAt IS NULL")
    fun revokeAllByFamilyId(familyId: UUID, now: Instant): Int

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE RefreshTokenEntity t SET t.revokedAt = :now WHERE t.userId = :userId AND t.revokedAt IS NULL")
    fun revokeAllByUserId(userId: UUID, now: Instant): Int

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
        """
        UPDATE RefreshTokenEntity t
        SET t.revokedAt = :now
        WHERE t.revokedAt IS NULL
          AND t.userId IN (SELECT u.id FROM UserEntity u WHERE u.companyId = :companyId)
        """
    )
    fun revokeAllByCompanyId(companyId: UUID, now: Instant): Int

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM RefreshTokenEntity t WHERE t.expiresAt < :cutoff")
    fun deleteExpiredBefore(cutoff: Instant): Int
}

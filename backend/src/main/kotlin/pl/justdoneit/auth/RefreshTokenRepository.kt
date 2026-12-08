package pl.justdoneit.auth

import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant
import java.util.UUID

interface RefreshTokenRepository : JpaRepository<RefreshTokenEntity, UUID> {
    fun findByTokenHash(tokenHash: String): RefreshTokenEntity?
    fun findAllByFamilyId(familyId: UUID): List<RefreshTokenEntity>
    fun findAllByUserIdAndRevokedAtIsNull(userId: UUID): List<RefreshTokenEntity>
    fun deleteByExpiresAtBefore(cutoff: Instant): Long
}

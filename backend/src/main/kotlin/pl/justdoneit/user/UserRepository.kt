package pl.justdoneit.user

import jakarta.persistence.LockModeType
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import pl.justdoneit.shared.UserRole
import java.time.Instant
import java.util.UUID

interface UserRepository : JpaRepository<UserEntity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM UserEntity u WHERE u.id = :id")
    fun findByIdForUpdate(id: UUID): UserEntity?

    fun findByIdAndCompanyId(id: UUID, companyId: UUID): UserEntity?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM UserEntity u WHERE u.id = :id AND u.companyId = :companyId")
    fun findByIdAndCompanyIdForUpdate(id: UUID, companyId: UUID): UserEntity?

    fun findByCompanyIdAndUsername(companyId: UUID, username: String): UserEntity?

    fun findByCompanyIdIsNullAndUsername(username: String): UserEntity?

    @Query("SELECT u.id FROM UserEntity u WHERE u.companyId = :companyId AND u.email = :email")
    fun findIdByCompanyIdAndEmail(companyId: UUID, email: String): UUID?

    @Query("SELECT u.id FROM UserEntity u WHERE u.companyId IS NULL AND u.email = :email")
    fun findIdByCompanyIdIsNullAndEmail(email: String): UUID?

    @Query("SELECT u.id FROM UserEntity u WHERE u.companyId = :companyId AND u.phone = :phone")
    fun findIdByCompanyIdAndPhone(companyId: UUID, phone: String): UUID?

    @Query("SELECT u.id FROM UserEntity u WHERE u.companyId IS NULL AND u.phone = :phone")
    fun findIdByCompanyIdIsNullAndPhone(phone: String): UUID?

    @Query(
        """
        SELECT u.id, u.companyId, u.role, u.isActive,
               CASE WHEN u.companyId IS NULL THEN TRUE ELSE COALESCE(c.isActive, FALSE) END,
               u.mustChangePassword, u.tokenVersion
        FROM UserEntity u
        LEFT JOIN CompanyEntity c ON u.companyId = c.id
        WHERE u.id = :id
        """
    )
    fun findAuthStateSnapshotById(id: UUID): List<Array<Any?>>

    @Query(
        """
        SELECT new pl.justdoneit.shared.UserDisplayInfo(u.id, u.fullName, u.specialization)
        FROM UserEntity u
        WHERE u.id IN :ids
        """
    )
    fun findDisplayInfosByIdIn(ids: Collection<UUID>): List<pl.justdoneit.shared.UserDisplayInfo>

    fun existsByCompanyIdAndUsername(companyId: UUID, username: String): Boolean
    fun existsByCompanyIdAndUsernameAndIdNot(companyId: UUID, username: String, id: UUID): Boolean
    fun existsByCompanyIdAndEmail(companyId: UUID, email: String): Boolean
    fun existsByCompanyIdAndEmailAndIdNot(companyId: UUID, email: String, id: UUID): Boolean
    fun existsByCompanyIdAndPhone(companyId: UUID, phone: String): Boolean
    fun existsByCompanyIdAndPhoneAndIdNot(companyId: UUID, phone: String, id: UUID): Boolean

    fun existsByRole(role: UserRole): Boolean
    fun existsByCompanyIdIsNotNull(): Boolean

    fun findAllByIdInAndCompanyId(ids: Collection<UUID>, companyId: UUID): List<UserEntity>

    fun countByCompanyId(companyId: UUID): Long

    fun countByCompanyIdAndIsActiveTrue(companyId: UUID): Long

    @Query(
        """
        SELECT u.companyId, COUNT(u), SUM(CASE WHEN u.isActive = TRUE THEN 1 ELSE 0 END)
        FROM UserEntity u
        WHERE u.companyId IN :companyIds
        GROUP BY u.companyId
        """
    )
    fun countUsersByCompanyIds(companyIds: Collection<UUID>): List<Array<Any>>

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE UserEntity u SET u.tokenVersion = u.tokenVersion + 1, u.updatedAt = :now WHERE u.companyId = :companyId")
    fun incrementTokenVersionByCompanyId(companyId: UUID, now: Instant): Int

    @Query(
        """
        SELECT u FROM UserEntity u
        WHERE u.companyId = :companyId
          AND (:isActive IS NULL OR u.isActive = :isActive)
          AND (:role IS NULL OR u.role = :role)
          AND (
            :hasSearch = FALSE
            OR LOWER(u.username) LIKE :searchPattern ESCAPE '\'
            OR LOWER(u.fullName) LIKE :searchPattern ESCAPE '\'
            OR (:includeContactSearch = TRUE AND u.email IS NOT NULL AND LOWER(u.email) LIKE :searchPattern ESCAPE '\')
            OR (:includeContactSearch = TRUE AND u.phone IS NOT NULL AND LOWER(u.phone) LIKE :searchPattern ESCAPE '\')
            OR LOWER(u.specialization) LIKE :searchPattern ESCAPE '\'
          )
        """
    )
    fun searchUsers(
        companyId: UUID,
        isActive: Boolean?,
        role: UserRole?,
        hasSearch: Boolean,
        includeContactSearch: Boolean,
        searchPattern: String,
        pageable: Pageable
    ): Page<UserEntity>
}

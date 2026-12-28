package pl.justdoneit.user

import jakarta.persistence.LockModeType
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import pl.justdoneit.shared.UserRole
import java.util.UUID

interface UserRepository : JpaRepository<UserEntity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM UserEntity u WHERE u.id = :id")
    fun findByIdForUpdate(id: UUID): UserEntity?

    fun findByUsername(username: String): UserEntity?

    @Query("SELECT u.id FROM UserEntity u WHERE u.email = :email")
    fun findIdByEmail(email: String): UUID?

    @Query("SELECT u.id FROM UserEntity u WHERE u.phone = :phone")
    fun findIdByPhone(phone: String): UUID?

    @Query(
        """
        SELECT new pl.justdoneit.shared.UserDisplayInfo(u.id, u.fullName, u.specialization)
        FROM UserEntity u
        WHERE u.id IN :ids
        """
    )
    fun findDisplayInfosByIdIn(ids: Collection<UUID>): List<pl.justdoneit.shared.UserDisplayInfo>

    fun existsByUsername(username: String): Boolean
    fun existsByUsernameAndIdNot(username: String, id: UUID): Boolean
    fun existsByEmail(email: String): Boolean
    fun existsByEmailAndIdNot(email: String, id: UUID): Boolean
    fun existsByPhone(phone: String): Boolean
    fun existsByPhoneAndIdNot(phone: String, id: UUID): Boolean

    @Query(
        """
        SELECT u FROM UserEntity u
        WHERE (:isActive IS NULL OR u.isActive = :isActive)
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
        isActive: Boolean?,
        role: UserRole?,
        hasSearch: Boolean,
        includeContactSearch: Boolean,
        searchPattern: String,
        pageable: Pageable
    ): Page<UserEntity>
}

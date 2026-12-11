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

    fun findByPhone(phone: String): UserEntity?
    fun existsByPhone(phone: String): Boolean
    fun existsByPhoneAndIdNot(phone: String, id: UUID): Boolean

    @Query(
        """
        SELECT u FROM UserEntity u
        WHERE (:isActive IS NULL OR u.isActive = :isActive)
          AND (:role IS NULL OR u.role = :role)
          AND (
            :hasSearch = FALSE
            OR LOWER(u.fullName) LIKE :searchPattern ESCAPE '\'
            OR LOWER(u.phone) LIKE :searchPattern ESCAPE '\'
            OR LOWER(u.specialization) LIKE :searchPattern ESCAPE '\'
          )
        """
    )
    fun searchUsers(
        isActive: Boolean?,
        role: UserRole?,
        hasSearch: Boolean,
        searchPattern: String,
        pageable: Pageable
    ): Page<UserEntity>
}

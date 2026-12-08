package pl.justdoneit.user

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface UserRepository : JpaRepository<UserEntity, UUID> {
    fun findByPhone(phone: String): UserEntity?
    fun existsByPhone(phone: String): Boolean
}

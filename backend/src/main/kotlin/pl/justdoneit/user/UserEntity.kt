package pl.justdoneit.user

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table
import pl.justdoneit.shared.BaseUuidEntity
import pl.justdoneit.shared.UserRole
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "users")
class UserEntity(
    id: UUID = UUID.randomUUID(),

    @Column(name = "company_id", nullable = true, updatable = false)
    val companyId: UUID? = null,

    @Column(name = "username", nullable = false, length = 64)
    var username: String,

    @Column(name = "full_name", nullable = false, length = 255)
    var fullName: String,

    @Column(name = "email", nullable = true, length = 255)
    var email: String? = null,

    @Column(name = "phone", nullable = true, length = 32)
    var phone: String? = null,

    @Column(name = "specialization", nullable = false, length = 255)
    var specialization: String,

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 32)
    var role: UserRole,

    @Column(name = "password_hash", nullable = false, length = 255)
    var passwordHash: String,

    @Column(name = "must_change_password", nullable = false)
    var mustChangePassword: Boolean = false,

    @Column(name = "is_active", nullable = false)
    var isActive: Boolean = true,

    @Column(name = "token_version", nullable = false)
    var tokenVersion: Long = 0L,

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now(),

    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = createdAt
) : BaseUuidEntity(id)

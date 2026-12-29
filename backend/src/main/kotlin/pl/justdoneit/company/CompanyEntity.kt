package pl.justdoneit.company

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Table
import pl.justdoneit.shared.BaseUuidEntity
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "companies")
class CompanyEntity(
    id: UUID = UUID.randomUUID(),

    @Column(name = "slug", nullable = false, unique = true, length = 64)
    val slug: String,

    @Column(name = "name", nullable = false, length = 255)
    var name: String,

    @Column(name = "is_active", nullable = false)
    var isActive: Boolean = true,

    @Column(name = "max_users")
    var maxUsers: Int? = null,

    @Column(name = "max_projects")
    var maxProjects: Int? = null,

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now(),

    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = createdAt
) : BaseUuidEntity(id)

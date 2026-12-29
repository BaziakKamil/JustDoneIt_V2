package pl.justdoneit.project

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table
import jakarta.persistence.Version
import pl.justdoneit.shared.BaseUuidEntity
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

@Entity
@Table(name = "projects")
class ProjectEntity(
    id: UUID = UUID.randomUUID(),

    @Column(name = "company_id", nullable = false, updatable = false)
    val companyId: UUID,

    @Column(name = "title", nullable = false, length = 255)
    var title: String,

    @Column(name = "address", nullable = false, length = 500)
    var address: String,

    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    var description: String,

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    var status: ProjectStatus = ProjectStatus.PLANNED,

    @Column(name = "closure_reason", columnDefinition = "TEXT")
    var closureReason: String? = null,

    @Column(name = "start_date")
    var startDate: LocalDate? = null,

    @Column(name = "planned_end_date")
    var plannedEndDate: LocalDate? = null,

    @Column(name = "supervisor_id", nullable = false)
    var supervisorId: UUID,

    @Column(name = "created_by_id", nullable = false, updatable = false)
    val createdById: UUID,

    @Column(name = "closed_at")
    var closedAt: Instant? = null,

    @Column(name = "closed_by_id")
    var closedById: UUID? = null,

    @Version
    @Column(name = "version", nullable = false)
    var version: Long = 0L,

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now(),

    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = createdAt
) : BaseUuidEntity(id)

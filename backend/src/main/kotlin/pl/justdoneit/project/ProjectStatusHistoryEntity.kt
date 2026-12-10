package pl.justdoneit.project

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table
import pl.justdoneit.shared.BaseUuidEntity
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "project_status_history")
class ProjectStatusHistoryEntity(
    id: UUID = UUID.randomUUID(),

    @Column(name = "project_id", nullable = false, updatable = false)
    val projectId: UUID,

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", updatable = false, length = 32)
    val fromStatus: ProjectStatus?,

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, updatable = false, length = 32)
    val toStatus: ProjectStatus,

    @Column(name = "changed_by_id", nullable = false, updatable = false)
    val changedById: UUID,

    @Column(name = "reason", updatable = false, columnDefinition = "TEXT")
    val reason: String? = null,

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now()
) : BaseUuidEntity(id)

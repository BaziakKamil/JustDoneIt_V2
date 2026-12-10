package pl.justdoneit.project.stage

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table
import pl.justdoneit.shared.BaseUuidEntity
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "stage_assignments")
class StageAssignmentEntity(
    id: UUID = UUID.randomUUID(),

    @Column(name = "stage_id", nullable = false, updatable = false)
    val stageId: UUID,

    @Column(name = "user_id", nullable = false, updatable = false)
    val userId: UUID,

    @Column(name = "assigned_by_id")
    var assignedById: UUID? = null,

    @Enumerated(EnumType.STRING)
    @Column(name = "assignment_source", nullable = false, length = 32)
    var assignmentSource: AssignmentSource,

    @Column(name = "started_at")
    var startedAt: Instant? = null,

    @Column(name = "finished_at")
    var finishedAt: Instant? = null
) : BaseUuidEntity(id) {
    fun reactivate(assignedById: UUID?, assignmentSource: AssignmentSource) {
        this.finishedAt = null
        this.startedAt = null
        this.assignedById = assignedById
        this.assignmentSource = assignmentSource
    }
}

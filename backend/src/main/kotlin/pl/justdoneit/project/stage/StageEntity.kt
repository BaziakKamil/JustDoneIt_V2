package pl.justdoneit.project.stage

import jakarta.persistence.CollectionTable
import jakarta.persistence.Column
import jakarta.persistence.ElementCollection
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.JoinColumn
import jakarta.persistence.OrderColumn
import jakarta.persistence.Table
import jakarta.persistence.Version
import pl.justdoneit.shared.BaseUuidEntity
import java.time.Instant
import java.util.UUID

enum class StageStatus {
    PENDING,
    IN_PROGRESS,
    COMPLETED
}

enum class AssignmentSource {
    ASSIGNED,
    SELF_CLAIMED
}

@Entity
@Table(name = "stages")
class StageEntity(
    id: UUID = UUID.randomUUID(),

    @Column(name = "project_id", nullable = false, updatable = false)
    val projectId: UUID,

    @Column(name = "title", nullable = false, length = 255)
    var title: String,

    @Column(name = "description", columnDefinition = "TEXT")
    var description: String? = null,

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "stage_tools", joinColumns = [JoinColumn(name = "stage_id")])
    @OrderColumn(name = "tool_order")
    @Column(name = "tool_name", nullable = false, length = 200)
    var toolsToBring: MutableList<String> = mutableListOf(),

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    var status: StageStatus = StageStatus.PENDING,

    @Column(name = "started_at")
    var startedAt: Instant? = null,

    @Column(name = "completed_at")
    var completedAt: Instant? = null,

    @Column(name = "completion_summary", columnDefinition = "TEXT")
    var completionSummary: String? = null,

    @Column(name = "sort_order", nullable = false)
    var sortOrder: Int = 1,

    @Version
    @Column(name = "version", nullable = false)
    var version: Long = 0L,

    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = completedAt ?: startedAt ?: Instant.now()
) : BaseUuidEntity(id)

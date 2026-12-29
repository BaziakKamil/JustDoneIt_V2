package pl.justdoneit.materialrequest

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table
import pl.justdoneit.shared.BaseUuidEntity
import java.time.Instant
import java.util.UUID

enum class MaterialRequestStatus {
    OPEN,
    PREPARED,
    RESOLVED
}

object MaterialRequestErrorCodes {
    const val MATERIAL_REQUEST_NOT_FOUND = "MATERIAL_REQUEST_NOT_FOUND"
    const val INVALID_MATERIAL_REQUEST_TRANSITION = "INVALID_MATERIAL_REQUEST_TRANSITION"
}

@Entity
@Table(name = "material_requests")
class MaterialRequestEntity(
    id: UUID = UUID.randomUUID(),

    @Column(name = "project_id", nullable = false, updatable = false)
    val projectId: UUID,

    @Column(name = "stage_id", updatable = false)
    val stageId: UUID? = null,

    @Column(name = "requested_by_id", nullable = false, updatable = false)
    val requestedById: UUID,

    @Column(name = "target_supervisor_id", nullable = false, updatable = false)
    val targetSupervisorId: UUID,

    @Column(name = "item_name", nullable = false, updatable = false, length = 255)
    val itemName: String,

    @Column(name = "quantity_note", updatable = false, length = 500)
    val quantityNote: String? = null,

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    var status: MaterialRequestStatus = MaterialRequestStatus.OPEN,

    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now(),

    @Column(name = "resolved_at")
    var resolvedAt: Instant? = null,

    @Column(name = "resolved_by_id")
    var resolvedById: UUID? = null,

    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = resolvedAt ?: createdAt
) : BaseUuidEntity(id)

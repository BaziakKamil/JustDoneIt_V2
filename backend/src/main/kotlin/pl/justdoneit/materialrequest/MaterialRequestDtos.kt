package pl.justdoneit.materialrequest

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.time.Instant
import java.util.UUID

data class CreateMaterialRequestRequest(
    @field:NotBlank(message = "Item name is required")
    @field:Size(max = 255, message = "Item name is too long")
    val itemName: String,

    @field:Size(max = 500, message = "Quantity note is too long")
    val quantityNote: String? = null,

    @field:Schema(description = "Optional stage ID within the project")
    val stageId: UUID? = null
)

data class UpdateMaterialRequestStatusRequest(
    @field:Schema(description = "Target status: PREPARED or RESOLVED")
    val status: MaterialRequestStatus
)

data class MaterialRequestResponse(
    val id: UUID,
    val projectId: UUID,
    val stageId: UUID?,
    val requestedById: UUID,
    val targetSupervisorId: UUID,
    val itemName: String,
    val quantityNote: String?,
    val status: MaterialRequestStatus,
    val createdAt: Instant,
    val resolvedAt: Instant?,
    val resolvedById: UUID?
)

fun MaterialRequestEntity.toResponse(): MaterialRequestResponse = MaterialRequestResponse(
    id = id,
    projectId = projectId,
    stageId = stageId,
    requestedById = requestedById,
    targetSupervisorId = targetSupervisorId,
    itemName = itemName,
    quantityNote = quantityNote,
    status = status,
    createdAt = createdAt,
    resolvedAt = resolvedAt,
    resolvedById = resolvedById
)

package pl.justdoneit.materialrequest

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import pl.justdoneit.shared.UserDisplayInfo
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
    val requestedByFullName: String? = null,
    val targetSupervisorId: UUID,
    val targetSupervisorFullName: String? = null,
    val itemName: String,
    val quantityNote: String?,
    val status: MaterialRequestStatus,
    val createdAt: Instant,
    val updatedAt: Instant = createdAt,
    val resolvedAt: Instant?,
    val resolvedById: UUID?,
    val resolvedByFullName: String? = null
)

fun MaterialRequestEntity.toResponse(
    usersById: Map<UUID, UserDisplayInfo> = emptyMap()
): MaterialRequestResponse = MaterialRequestResponse(
    id = id,
    projectId = projectId,
    stageId = stageId,
    requestedById = requestedById,
    requestedByFullName = usersById[requestedById]?.fullName,
    targetSupervisorId = targetSupervisorId,
    targetSupervisorFullName = usersById[targetSupervisorId]?.fullName,
    itemName = itemName,
    quantityNote = quantityNote,
    status = status,
    createdAt = createdAt,
    updatedAt = updatedAt,
    resolvedAt = resolvedAt,
    resolvedById = resolvedById,
    resolvedByFullName = resolvedById?.let { usersById[it]?.fullName }
)

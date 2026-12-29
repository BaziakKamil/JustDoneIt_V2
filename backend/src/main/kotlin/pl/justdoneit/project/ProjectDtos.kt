package pl.justdoneit.project

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import pl.justdoneit.project.stage.AssignmentSource
import pl.justdoneit.project.stage.StageAssignmentEntity
import pl.justdoneit.project.stage.StageEntity
import pl.justdoneit.project.stage.StageStatus
import pl.justdoneit.shared.UserDisplayInfo
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

data class CreateProjectRequest(
    @field:NotBlank(message = "Title is required")
    @field:Size(max = 255, message = "Title is too long")
    val title: String,

    @field:NotBlank(message = "Address is required")
    @field:Size(max = 500, message = "Address is too long")
    val address: String,

    @field:NotBlank(message = "Description is required")
    @field:Size(max = 5000, message = "Description is too long")
    val description: String,

    val supervisorId: UUID,

    val startDate: LocalDate? = null,
    val plannedEndDate: LocalDate? = null,

    @field:Size(max = 255, message = "Main stage title is too long")
    val mainStageTitle: String? = null,

    @field:Size(max = 5000, message = "Main stage description is too long")
    val mainStageDescription: String? = null,

    @field:Size(max = 100, message = "At most 100 tools can be listed")
    val toolsToBring: List<
        @NotNull(message = "Tool name must not be null")
        @Size(max = 200, message = "Tool name must not exceed 200 characters")
        String
    > = emptyList()
)

data class UpdateProjectRequest(
    @field:Size(max = 255, message = "Title is too long")
    val title: String? = null,

    @field:Size(max = 500, message = "Address is too long")
    val address: String? = null,

    @field:Size(max = 5000, message = "Description is too long")
    val description: String? = null,

    val startDate: LocalDate? = null,
    val plannedEndDate: LocalDate? = null,
    val clearStartDate: Boolean = false,
    val clearPlannedEndDate: Boolean = false,
    val supervisorId: UUID? = null
)

data class UpdateStageRequest(
    @field:Size(max = 255, message = "Stage title is too long")
    val title: String? = null,

    @field:Schema(description = "Omit or send null to keep unchanged; send blank string \"\" to clear")
    @field:Size(max = 5000, message = "Stage description is too long")
    val description: String? = null,

    @field:Size(max = 100, message = "At most 100 tools can be listed")
    val toolsToBring: List<
        @NotNull(message = "Tool name must not be null")
        @Size(max = 200, message = "Tool name must not exceed 200 characters")
        String
    >? = null
)

data class AssignUsersRequest(
    @field:NotEmpty(message = "At least one userId is required")
    @field:Size(max = 50, message = "At most 50 users can be assigned at once")
    val userIds: List<@NotNull(message = "User ID must not be null") UUID>
)

data class CompleteStageRequest(
    @field:Size(max = 5000, message = "Completion summary is too long")
    val completionSummary: String? = null
)

data class ChangeProjectStatusRequest(
    @field:Schema(description = "Target project status (DELAYED, PLANNED from DELAYED when no stage started, IN_PROGRESS, or irreversible CLOSED)")
    val status: ProjectStatus,

    @field:Schema(description = "Required when status is CLOSED")
    @field:Size(max = 2000, message = "Closure reason is too long")
    val closureReason: String? = null,

    @field:Schema(description = "Optional audit reason when transitioning to DELAYED or IN_PROGRESS")
    @field:Size(max = 2000, message = "Reason is too long")
    val reason: String? = null,

    @field:Schema(description = "Stage to reopen when transitioning COMPLETED -> IN_PROGRESS (optional for single-stage projects, required for multi-stage)")
    val stageId: UUID? = null
)

data class ProjectSummaryResponse(
    val id: UUID,
    val title: String,
    val address: String,
    val status: ProjectStatus,
    val startDate: LocalDate?,
    val plannedEndDate: LocalDate?,
    val supervisorId: UUID,
    val supervisorFullName: String? = null,
    val mainStageId: UUID? = null,
    val activeAssignmentsCount: Int = 0,
    val openMaterialRequestsCount: Int = 0,
    val version: Long = 0L,
    val createdAt: Instant,
    val updatedAt: Instant
)

data class StageAssignmentResponse(
    val id: UUID,
    val stageId: UUID,
    val userId: UUID,
    val userFullName: String? = null,
    val userSpecialization: String? = null,
    val assignedById: UUID?,
    val assignedByFullName: String? = null,
    val assignmentSource: AssignmentSource,
    val startedAt: Instant?,
    val finishedAt: Instant?
)

data class StageResponse(
    val id: UUID,
    val projectId: UUID,
    val title: String,
    val description: String?,
    val toolsToBring: List<String>,
    val status: StageStatus,
    val startedAt: Instant?,
    val completedAt: Instant?,
    val completionSummary: String?,
    val sortOrder: Int,
    val version: Long = 0L,
    val updatedAt: Instant,
    val assignments: List<StageAssignmentResponse>
)

data class ProjectCountersResponse(
    val totalStages: Int,
    val completedStages: Int,
    val activeAssignmentsCount: Int
)

data class ProjectDetailsResponse(
    val id: UUID,
    val title: String,
    val address: String,
    val description: String,
    val status: ProjectStatus,
    val closureReason: String?,
    val startDate: LocalDate?,
    val plannedEndDate: LocalDate?,
    val supervisorId: UUID,
    val supervisorFullName: String? = null,
    val createdById: UUID,
    val createdByFullName: String? = null,
    val closedAt: Instant?,
    val closedById: UUID?,
    val closedByFullName: String? = null,
    val version: Long = 0L,
    val createdAt: Instant,
    val updatedAt: Instant,
    val stages: List<StageResponse>,
    val counters: ProjectCountersResponse
)

data class ConditionalProjectDetailsResult(
    val etag: String,
    val serverTime: Instant,
    val details: ProjectDetailsResponse?
)

fun ProjectEntity.toSummaryResponse(
    supervisorFullName: String? = null,
    mainStageId: UUID? = null,
    activeAssignmentsCount: Int = 0,
    openMaterialRequestsCount: Int = 0
): ProjectSummaryResponse = ProjectSummaryResponse(
    id = id,
    title = title,
    address = address,
    status = status,
    startDate = startDate,
    plannedEndDate = plannedEndDate,
    supervisorId = supervisorId,
    supervisorFullName = supervisorFullName,
    mainStageId = mainStageId,
    activeAssignmentsCount = activeAssignmentsCount,
    openMaterialRequestsCount = openMaterialRequestsCount,
    version = version,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun ProjectEntity.toDetailsResponse(
    stages: List<StageResponse>,
    counters: ProjectCountersResponse,
    usersById: Map<UUID, UserDisplayInfo> = emptyMap()
): ProjectDetailsResponse = ProjectDetailsResponse(
    id = id,
    title = title,
    address = address,
    description = description,
    status = status,
    closureReason = closureReason,
    startDate = startDate,
    plannedEndDate = plannedEndDate,
    supervisorId = supervisorId,
    supervisorFullName = usersById[supervisorId]?.fullName,
    createdById = createdById,
    createdByFullName = usersById[createdById]?.fullName,
    closedAt = closedAt,
    closedById = closedById,
    closedByFullName = closedById?.let { usersById[it]?.fullName },
    version = version,
    createdAt = createdAt,
    updatedAt = updatedAt,
    stages = stages,
    counters = counters
)

fun StageAssignmentEntity.toResponse(
    usersById: Map<UUID, UserDisplayInfo> = emptyMap()
): StageAssignmentResponse {
    val assignee = usersById[userId]
    return StageAssignmentResponse(
        id = id,
        stageId = stageId,
        userId = userId,
        userFullName = assignee?.fullName,
        userSpecialization = assignee?.specialization,
        assignedById = assignedById,
        assignedByFullName = assignedById?.let { usersById[it]?.fullName },
        assignmentSource = assignmentSource,
        startedAt = startedAt,
        finishedAt = finishedAt
    )
}

fun StageEntity.toResponse(
    assignments: List<StageAssignmentEntity>,
    usersById: Map<UUID, UserDisplayInfo> = emptyMap()
): StageResponse = StageResponse(
    id = id,
    projectId = projectId,
    title = title,
    description = description,
    toolsToBring = toolsToBring.toList(),
    status = status,
    startedAt = startedAt,
    completedAt = completedAt,
    completionSummary = completionSummary,
    sortOrder = sortOrder,
    version = version,
    updatedAt = updatedAt,
    assignments = assignments.map { it.toResponse(usersById) }
)

/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.model

import kotlinx.serialization.Serializable

@Serializable
data class CreateProjectRequest(
    val title: String,
    val address: String,
    val description: String,
    val supervisorId: String,
    val startDate: String? = null,
    val plannedEndDate: String? = null,
    val mainStageTitle: String? = null,
    val mainStageDescription: String? = null,
    val toolsToBring: List<String> = emptyList()
)

@Serializable
data class UpdateProjectRequest(
    val title: String? = null,
    val address: String? = null,
    val description: String? = null,
    val startDate: String? = null,
    val plannedEndDate: String? = null,
    val clearStartDate: Boolean = false,
    val clearPlannedEndDate: Boolean = false,
    val supervisorId: String? = null
)

@Serializable
data class UpdateStageRequest(
    val title: String? = null,
    val description: String? = null,
    val toolsToBring: List<String>? = null
)

@Serializable
data class AssignUsersRequest(
    val userIds: List<String>
)

@Serializable
data class CompleteStageRequest(
    val completionSummary: String? = null
)

@Serializable
data class ChangeProjectStatusRequest(
    val status: ProjectStatus,
    val closureReason: String? = null,
    val reason: String? = null,
    val stageId: String? = null
)

@Serializable
data class ProjectSummary(
    val id: String,
    val title: String,
    val address: String,
    val status: ProjectStatus,
    val startDate: String? = null,
    val plannedEndDate: String? = null,
    val supervisorId: String,
    val supervisorFullName: String? = null,
    val mainStageId: String? = null,
    val activeAssignmentsCount: Int = 0,
    val openMaterialRequestsCount: Int = 0,
    val createdAt: String,
    val updatedAt: String
)

@Serializable
data class StageAssignment(
    val id: String,
    val stageId: String,
    val userId: String,
    val userFullName: String? = null,
    val userSpecialization: String? = null,
    val assignedById: String? = null,
    val assignedByFullName: String? = null,
    val assignmentSource: AssignmentSource,
    val startedAt: String? = null,
    val finishedAt: String? = null
) {
    val isActive: Boolean
        get() = finishedAt == null
}

@Serializable
data class StageDetails(
    val id: String,
    val projectId: String,
    val title: String,
    val description: String? = null,
    val toolsToBring: List<String> = emptyList(),
    val status: StageStatus,
    val startedAt: String? = null,
    val completedAt: String? = null,
    val completionSummary: String? = null,
    val sortOrder: Int,
    val assignments: List<StageAssignment> = emptyList()
)

@Serializable
data class ProjectCounters(
    val totalStages: Int,
    val completedStages: Int,
    val activeAssignmentsCount: Int
)

@Serializable
data class ProjectDetails(
    val id: String,
    val title: String,
    val address: String,
    val description: String,
    val status: ProjectStatus,
    val closureReason: String? = null,
    val startDate: String? = null,
    val plannedEndDate: String? = null,
    val supervisorId: String,
    val supervisorFullName: String? = null,
    val createdById: String,
    val createdByFullName: String? = null,
    val closedAt: String? = null,
    val closedById: String? = null,
    val closedByFullName: String? = null,
    val createdAt: String,
    val updatedAt: String,
    val stages: List<StageDetails> = emptyList(),
    val counters: ProjectCounters
) {
    val isClosed: Boolean
        get() = status == ProjectStatus.CLOSED

    val mainStage: StageDetails?
        get() = stages.minByOrNull { it.sortOrder }
}

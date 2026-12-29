/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.data

import pl.kamilbaziak.justdoneit.model.AssignUsersRequest
import pl.kamilbaziak.justdoneit.model.ChangeProjectStatusRequest
import pl.kamilbaziak.justdoneit.model.CompleteStageRequest
import pl.kamilbaziak.justdoneit.model.CreateProjectRequest
import pl.kamilbaziak.justdoneit.model.PageResponse
import pl.kamilbaziak.justdoneit.model.ProjectDetails
import pl.kamilbaziak.justdoneit.model.ProjectStatus
import pl.kamilbaziak.justdoneit.model.ProjectSummary
import pl.kamilbaziak.justdoneit.model.ProjectView
import pl.kamilbaziak.justdoneit.model.StageAssignment
import pl.kamilbaziak.justdoneit.model.StageDetails
import pl.kamilbaziak.justdoneit.model.UpdateProjectRequest
import pl.kamilbaziak.justdoneit.model.UpdateStageRequest
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiErrorCodes
import pl.kamilbaziak.justdoneit.network.ApiResult

interface ProjectsRepository {
    suspend fun listProjects(
        view: ProjectView = ProjectView.ACTIVE,
        assignedToMe: Boolean? = null,
        supervisorId: String? = null,
        search: String? = null,
        page: Int = 0,
        size: Int = DEFAULT_PAGE_SIZE,
        sort: String? = null
    ): ApiResult<PageResponse<ProjectSummary>>

    suspend fun createProject(request: CreateProjectRequest): ApiResult<ProjectDetails>

    suspend fun getProjectDetails(projectId: String): ApiResult<ProjectDetails>

    suspend fun updateProject(
        projectId: String,
        request: UpdateProjectRequest
    ): ApiResult<ProjectDetails>

    suspend fun changeProjectStatus(
        projectId: String,
        request: ChangeProjectStatusRequest
    ): ApiResult<ProjectDetails>

    suspend fun closeProject(
        projectId: String,
        closureReason: String
    ): ApiResult<ProjectDetails>

    suspend fun updateStage(
        projectId: String,
        stageId: String,
        request: UpdateStageRequest
    ): ApiResult<StageDetails>

    suspend fun claimStage(
        projectId: String,
        stageId: String
    ): ApiResult<StageAssignment>

    suspend fun assignUsers(
        projectId: String,
        stageId: String,
        userIds: List<String>
    ): ApiResult<List<StageAssignment>>

    suspend fun unassignUser(
        projectId: String,
        stageId: String,
        userId: String
    ): ApiResult<Unit>

    suspend fun startStage(
        projectId: String,
        stageId: String
    ): ApiResult<StageDetails>

    suspend fun completeStage(
        projectId: String,
        stageId: String,
        completionSummary: String? = null
    ): ApiResult<StageDetails>

    companion object {
        const val DEFAULT_PAGE_SIZE = DEFAULT_API_PAGE_SIZE
    }
}

class DefaultProjectsRepository(
    private val projectsApi: ProjectsApi
) : ProjectsRepository {

    override suspend fun listProjects(
        view: ProjectView,
        assignedToMe: Boolean?,
        supervisorId: String?,
        search: String?,
        page: Int,
        size: Int,
        sort: String?
    ): ApiResult<PageResponse<ProjectSummary>> = projectsApi.listProjects(
        view = view,
        assignedToMe = assignedToMe,
        supervisorId = supervisorId,
        search = search,
        page = page,
        size = size,
        sort = sort
    )

    override suspend fun createProject(request: CreateProjectRequest): ApiResult<ProjectDetails> =
        projectsApi.createProject(request)

    override suspend fun getProjectDetails(projectId: String): ApiResult<ProjectDetails> =
        projectsApi.getProjectDetails(projectId)

    override suspend fun updateProject(
        projectId: String,
        request: UpdateProjectRequest
    ): ApiResult<ProjectDetails> = projectsApi.updateProject(projectId, request)

    override suspend fun changeProjectStatus(
        projectId: String,
        request: ChangeProjectStatusRequest
    ): ApiResult<ProjectDetails> {
        if (request.status == ProjectStatus.CLOSED) {
            val cleanReason = request.closureReason?.trim().orEmpty()
            if (cleanReason.isEmpty()) {
                return closureReasonRequiredFailure()
            }
            return projectsApi.changeProjectStatus(
                projectId,
                request.copy(closureReason = cleanReason)
            )
        }
        return projectsApi.changeProjectStatus(projectId, request)
    }

    override suspend fun closeProject(
        projectId: String,
        closureReason: String
    ): ApiResult<ProjectDetails> {
        val cleanReason = closureReason.trim()
        if (cleanReason.isEmpty()) {
            return closureReasonRequiredFailure()
        }
        return projectsApi.changeProjectStatus(
            projectId = projectId,
            request = ChangeProjectStatusRequest(
                status = ProjectStatus.CLOSED,
                closureReason = cleanReason
            )
        )
    }

    override suspend fun updateStage(
        projectId: String,
        stageId: String,
        request: UpdateStageRequest
    ): ApiResult<StageDetails> = projectsApi.updateStage(projectId, stageId, request)

    override suspend fun claimStage(
        projectId: String,
        stageId: String
    ): ApiResult<StageAssignment> = projectsApi.claimStage(projectId, stageId)

    override suspend fun assignUsers(
        projectId: String,
        stageId: String,
        userIds: List<String>
    ): ApiResult<List<StageAssignment>> {
        val cleanIds = userIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanIds.isEmpty()) {
            return validationFailure(
                field = "userIds",
                message = "At least one userId is required",
                detail = "At least one user must be selected"
            )
        }
        return projectsApi.assignUsers(projectId, stageId, AssignUsersRequest(cleanIds))
    }

    override suspend fun unassignUser(
        projectId: String,
        stageId: String,
        userId: String
    ): ApiResult<Unit> = projectsApi.unassignUser(projectId, stageId, userId)

    override suspend fun startStage(
        projectId: String,
        stageId: String
    ): ApiResult<StageDetails> = projectsApi.startStage(projectId, stageId)

    override suspend fun completeStage(
        projectId: String,
        stageId: String,
        completionSummary: String?
    ): ApiResult<StageDetails> {
        val normalizedSummary = completionSummary?.trim()?.takeIf { it.isNotEmpty() }
        val request = normalizedSummary?.let { CompleteStageRequest(completionSummary = it) }
        return projectsApi.completeStage(projectId, stageId, request)
    }

    private fun closureReasonRequiredFailure(): ApiResult.Failure = ApiResult.Failure(
        ApiError.Http(
            statusCode = HTTP_BAD_REQUEST,
            code = ApiErrorCodes.CLOSURE_REASON_REQUIRED,
            title = "Bad Request",
            detail = "Closure reason is required when closing a project",
            fieldErrors = mapOf("closureReason" to "Closure reason is required")
        )
    )
}

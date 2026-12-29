/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.data

import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import pl.kamilbaziak.justdoneit.model.AssignUsersRequest
import pl.kamilbaziak.justdoneit.model.ChangeProjectStatusRequest
import pl.kamilbaziak.justdoneit.model.CompleteStageRequest
import pl.kamilbaziak.justdoneit.model.CreateProjectRequest
import pl.kamilbaziak.justdoneit.model.PageResponse
import pl.kamilbaziak.justdoneit.model.ProjectDetails
import pl.kamilbaziak.justdoneit.model.ProjectSummary
import pl.kamilbaziak.justdoneit.model.ProjectView
import pl.kamilbaziak.justdoneit.model.StageAssignment
import pl.kamilbaziak.justdoneit.model.StageDetails
import pl.kamilbaziak.justdoneit.model.UpdateProjectRequest
import pl.kamilbaziak.justdoneit.model.UpdateStageRequest
import pl.kamilbaziak.justdoneit.network.ApiResult
import pl.kamilbaziak.justdoneit.network.DefaultApiJson
import pl.kamilbaziak.justdoneit.network.safeApiCall

interface ProjectsApi {
    suspend fun listProjects(
        view: ProjectView? = null,
        assignedToMe: Boolean? = null,
        supervisorId: String? = null,
        search: String? = null,
        page: Int? = null,
        size: Int? = null,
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
        request: AssignUsersRequest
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
        request: CompleteStageRequest? = null
    ): ApiResult<StageDetails>
}

class KtorProjectsApi(
    private val httpClient: HttpClient,
    private val json: Json = DefaultApiJson
) : ProjectsApi {

    override suspend fun listProjects(
        view: ProjectView?,
        assignedToMe: Boolean?,
        supervisorId: String?,
        search: String?,
        page: Int?,
        size: Int?,
        sort: String?
    ): ApiResult<PageResponse<ProjectSummary>> = httpClient.safeApiCall(json) {
        get {
            url { appendValidatedSegments("projects") }
            view?.let { parameter("view", it.name) }
            assignedToMe?.let { parameter("assignedToMe", it) }
            supervisorId?.takeIf { it.isNotBlank() }?.let { parameter("supervisorId", it.trim()) }
            search?.takeIf { it.isNotBlank() }?.let { parameter("search", it.trim()) }
            applyPagination(page, size, sort)
        }
    }

    override suspend fun createProject(request: CreateProjectRequest): ApiResult<ProjectDetails> =
        httpClient.safeApiCall(json) {
            post {
                url { appendValidatedSegments("projects") }
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }

    override suspend fun getProjectDetails(projectId: String): ApiResult<ProjectDetails> =
        httpClient.safeApiCall(json) {
            get {
                url { appendValidatedSegments("projects", projectId) }
            }
        }

    override suspend fun updateProject(
        projectId: String,
        request: UpdateProjectRequest
    ): ApiResult<ProjectDetails> = httpClient.safeApiCall(json) {
        patch {
            url { appendValidatedSegments("projects", projectId) }
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    override suspend fun changeProjectStatus(
        projectId: String,
        request: ChangeProjectStatusRequest
    ): ApiResult<ProjectDetails> = httpClient.safeApiCall(json) {
        patch {
            url { appendValidatedSegments("projects", projectId, "status") }
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    override suspend fun updateStage(
        projectId: String,
        stageId: String,
        request: UpdateStageRequest
    ): ApiResult<StageDetails> = httpClient.safeApiCall(json) {
        patch {
            url { appendValidatedSegments("projects", projectId, "stages", stageId) }
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    override suspend fun claimStage(
        projectId: String,
        stageId: String
    ): ApiResult<StageAssignment> = httpClient.safeApiCall(json) {
        post {
            url { appendValidatedSegments("projects", projectId, "stages", stageId, "claim") }
        }
    }

    override suspend fun assignUsers(
        projectId: String,
        stageId: String,
        request: AssignUsersRequest
    ): ApiResult<List<StageAssignment>> = httpClient.safeApiCall(json) {
        post {
            url { appendValidatedSegments("projects", projectId, "stages", stageId, "assignments") }
            contentType(ContentType.Application.Json)
            setBody(request)
        }
    }

    override suspend fun unassignUser(
        projectId: String,
        stageId: String,
        userId: String
    ): ApiResult<Unit> = httpClient.safeApiCall(json) {
        delete {
            url {
                appendValidatedSegments(
                    "projects",
                    projectId,
                    "stages",
                    stageId,
                    "assignments",
                    userId
                )
            }
        }
    }

    override suspend fun startStage(
        projectId: String,
        stageId: String
    ): ApiResult<StageDetails> = httpClient.safeApiCall(json) {
        post {
            url { appendValidatedSegments("projects", projectId, "stages", stageId, "start") }
        }
    }

    override suspend fun completeStage(
        projectId: String,
        stageId: String,
        request: CompleteStageRequest?
    ): ApiResult<StageDetails> = httpClient.safeApiCall(json) {
        post {
            url { appendValidatedSegments("projects", projectId, "stages", stageId, "complete") }
            if (request != null) {
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }
    }
}

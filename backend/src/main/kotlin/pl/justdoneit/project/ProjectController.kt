package pl.justdoneit.project

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.HttpPreconditions
import pl.justdoneit.shared.PageResponse
import java.time.Instant
import java.util.UUID

@RestController
@RequestMapping("/api/v1/projects")
@Tag(name = "Projects & Stages", description = "Projects, stages, open pool claiming, assignments, and workflow transitions")
class ProjectController(
    private val projectService: ProjectService,
    private val stageAssignmentService: StageAssignmentService,
    private val projectWorkflowService: ProjectWorkflowService
) {
    @GetMapping
    @Operation(summary = "List visible projects with view filters, delta sync, search, and pagination")
    fun listProjects(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @Parameter(description = "Project list view: ALL, ACTIVE, POOL, COMPLETED, CLOSED (default ALL)")
        @RequestParam(required = false) view: ProjectView?,
        @RequestParam(required = false) assignedToMe: Boolean?,
        @RequestParam(required = false) supervisorId: UUID?,
        @Parameter(description = "Case-insensitive search by title, address, or description (max 100 chars)")
        @RequestParam(required = false) search: String?,
        @Parameter(description = "Optional ISO-8601 Instant cursor for delta sync (inclusive on updatedAt; clients should subtract a small overlap window such as 5s and deduplicate by ID)")
        @RequestParam(required = false) updatedSince: Instant?,
        @Parameter(description = "Zero-based page index (default 0)")
        @RequestParam(required = false) page: Int?,
        @Parameter(description = "Page size between 1 and 100 (default 20)")
        @RequestParam(required = false) size: Int?,
        @Parameter(description = "Sort format 'field,asc|desc' (default createdAt,desc). Allowed: createdAt, updatedAt, title, plannedEndDate, startDate, status")
        @RequestParam(required = false) sort: String?
    ): ResponseEntity<PageResponse<ProjectSummaryResponse>> {
        val response = projectService.listProjects(
            actor = principal,
            view = view,
            assignedToMe = assignedToMe,
            supervisorId = supervisorId,
            search = search,
            updatedSince = updatedSince,
            page = page,
            size = size,
            sort = sort
        )
        val builder = ResponseEntity.ok()
        response.serverTime?.let { builder.header(HttpPreconditions.SERVER_TIME_HEADER, it.toString()) }
        return builder.body(response)
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPERVISOR')")
    @Operation(summary = "Create project with its main stage")
    fun createProject(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @Valid @RequestBody request: CreateProjectRequest
    ): ResponseEntity<ProjectDetailsResponse> {
        val created = projectService.createProject(principal, request)
        return ResponseEntity.status(HttpStatus.CREATED)
            .eTag(HttpPreconditions.projectEtag(created.version))
            .body(created)
    }

    @GetMapping("/{projectId}")
    @Operation(summary = "Get project details, stages, assignments, and counters (supports ETag / If-None-Match)")
    fun getProjectDetails(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @RequestHeader(name = HttpHeaders.IF_NONE_MATCH, required = false) ifNoneMatch: String?
    ): ResponseEntity<ProjectDetailsResponse> {
        val result = projectService.getProjectDetails(principal, projectId, ifNoneMatch)
        if (result.details == null) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED)
                .eTag(result.etag)
                .header(HttpHeaders.CACHE_CONTROL, HttpPreconditions.PRIVATE_NO_CACHE)
                .header(HttpPreconditions.SERVER_TIME_HEADER, result.serverTime.toString())
                .build()
        }
        return ResponseEntity.ok()
            .eTag(result.etag)
            .header(HttpHeaders.CACHE_CONTROL, HttpPreconditions.PRIVATE_NO_CACHE)
            .header(HttpPreconditions.SERVER_TIME_HEADER, result.serverTime.toString())
            .body(result.details)
    }

    @PatchMapping("/{projectId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPERVISOR')")
    @Operation(summary = "Update project metadata or supervisor (ADMIN only for supervisor; optional If-Match)")
    fun updateProject(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) ifMatch: String?,
        @Valid @RequestBody request: UpdateProjectRequest
    ): ResponseEntity<ProjectDetailsResponse> {
        val updated = projectService.updateProject(principal, projectId, request, ifMatch)
        return ResponseEntity.ok()
            .eTag(HttpPreconditions.projectEtag(updated.version))
            .body(updated)
    }

    @PatchMapping("/{projectId}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPERVISOR')")
    @Operation(summary = "Transition project status (DELAYED, IN_PROGRESS, or irreversible CLOSED; optional If-Match)")
    fun changeProjectStatus(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) ifMatch: String?,
        @Valid @RequestBody request: ChangeProjectStatusRequest
    ): ResponseEntity<ProjectDetailsResponse> {
        val updated = projectWorkflowService.changeProjectStatus(principal, projectId, request, ifMatch)
        return ResponseEntity.ok()
            .eTag(HttpPreconditions.projectEtag(updated.version))
            .body(updated)
    }

    @PatchMapping("/{projectId}/stages/{stageId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPERVISOR')")
    @Operation(summary = "Update stage title, description, or tools to bring (optional If-Match)")
    fun updateStage(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @PathVariable stageId: UUID,
        @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) ifMatch: String?,
        @Valid @RequestBody request: UpdateStageRequest
    ): ResponseEntity<StageResponse> {
        val updated = projectService.updateStage(principal, projectId, stageId, request, ifMatch)
        return ResponseEntity.ok()
            .eTag(HttpPreconditions.stageEtag(updated.version))
            .body(updated)
    }

    @PostMapping("/{projectId}/stages/{stageId}/claim")
    @Operation(summary = "Self-claim an open POOL stage (idempotent for current assignee)")
    fun claimStage(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @PathVariable stageId: UUID
    ): StageAssignmentResponse = stageAssignmentService.claimStage(principal, projectId, stageId)

    @PostMapping("/{projectId}/stages/{stageId}/assignments")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPERVISOR')")
    @Operation(summary = "Assign one or more active users to a stage")
    fun assignUsers(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @PathVariable stageId: UUID,
        @Valid @RequestBody request: AssignUsersRequest
    ): List<StageAssignmentResponse> = stageAssignmentService.assignUsers(principal, projectId, stageId, request)

    @DeleteMapping("/{projectId}/stages/{stageId}/assignments/{userId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPERVISOR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Unassign a user from a stage")
    fun unassignUser(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @PathVariable stageId: UUID,
        @PathVariable userId: UUID
    ) {
        stageAssignmentService.unassignUser(principal, projectId, stageId, userId)
    }

    @PostMapping("/{projectId}/stages/{stageId}/start")
    @Operation(summary = "Start stage work (supports Idempotency-Key and optional If-Match)")
    fun startStage(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @PathVariable stageId: UUID,
        @Parameter(description = "Optional idempotency key (max 255 chars, 7d TTL)")
        @RequestHeader(name = "Idempotency-Key", required = false) idempotencyKey: String?,
        @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) ifMatch: String?
    ): ResponseEntity<StageResponse> {
        val result = projectWorkflowService.startStage(principal, projectId, stageId, idempotencyKey, ifMatch)
        return ResponseEntity.status(result.statusCode)
            .eTag(HttpPreconditions.stageEtag(result.body.version))
            .body(result.body)
    }

    @PostMapping("/{projectId}/stages/{stageId}/complete")
    @Operation(summary = "Complete stage work (supports Idempotency-Key and optional If-Match)")
    fun completeStage(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @PathVariable stageId: UUID,
        @Parameter(description = "Optional idempotency key (max 255 chars, 7d TTL)")
        @RequestHeader(name = "Idempotency-Key", required = false) idempotencyKey: String?,
        @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) ifMatch: String?,
        @io.swagger.v3.oas.annotations.parameters.RequestBody(required = false, description = "Optional completion summary")
        @Valid @RequestBody(required = false) request: CompleteStageRequest?
    ): ResponseEntity<StageResponse> {
        val result = projectWorkflowService.completeStage(principal, projectId, stageId, request, idempotencyKey, ifMatch)
        return ResponseEntity.status(result.statusCode)
            .eTag(HttpPreconditions.stageEtag(result.body.version))
            .body(result.body)
    }
}

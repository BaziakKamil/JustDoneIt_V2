package pl.justdoneit.project

import io.swagger.v3.oas.annotations.Parameter
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.PageResponse
import java.util.UUID

@RestController
@RequestMapping("/api/v1/projects")
class ProjectController(
    private val projectService: ProjectService,
    private val stageAssignmentService: StageAssignmentService
) {
    @GetMapping
    fun listProjects(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @Parameter(description = "Project list view: ALL, ACTIVE, POOL, COMPLETED, CLOSED (default ALL)")
        @RequestParam(required = false) view: ProjectView?,
        @RequestParam(required = false) assignedToMe: Boolean?,
        @RequestParam(required = false) supervisorId: UUID?,
        @Parameter(description = "Case-insensitive search by title, address, or description (max 100 chars)")
        @RequestParam(required = false) search: String?,
        @Parameter(description = "Zero-based page index (default 0)")
        @RequestParam(required = false) page: Int?,
        @Parameter(description = "Page size between 1 and 100 (default 20)")
        @RequestParam(required = false) size: Int?,
        @Parameter(description = "Sort format 'field,asc|desc'. Allowed: createdAt, updatedAt, title, plannedEndDate, startDate, status")
        @RequestParam(required = false) sort: String?
    ): PageResponse<ProjectSummaryResponse> = projectService.listProjects(
        actor = principal,
        view = view,
        assignedToMe = assignedToMe,
        supervisorId = supervisorId,
        search = search,
        page = page,
        size = size,
        sort = sort
    )

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPERVISOR')")
    @ResponseStatus(HttpStatus.CREATED)
    fun createProject(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @Valid @RequestBody request: CreateProjectRequest
    ): ProjectDetailsResponse = projectService.createProject(principal, request)

    @GetMapping("/{projectId}")
    fun getProjectDetails(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID
    ): ProjectDetailsResponse = projectService.getProjectDetails(principal, projectId)

    @PatchMapping("/{projectId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPERVISOR')")
    fun updateProject(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @Valid @RequestBody request: UpdateProjectRequest
    ): ProjectDetailsResponse = projectService.updateProject(principal, projectId, request)

    @PatchMapping("/{projectId}/stages/{stageId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPERVISOR')")
    fun updateStage(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @PathVariable stageId: UUID,
        @Valid @RequestBody request: UpdateStageRequest
    ): StageResponse = projectService.updateStage(principal, projectId, stageId, request)

    @PostMapping("/{projectId}/stages/{stageId}/claim")
    fun claimStage(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @PathVariable stageId: UUID
    ): StageAssignmentResponse = stageAssignmentService.claimStage(principal, projectId, stageId)

    @PostMapping("/{projectId}/stages/{stageId}/assignments")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPERVISOR')")
    fun assignUsers(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @PathVariable stageId: UUID,
        @Valid @RequestBody request: AssignUsersRequest
    ): List<StageAssignmentResponse> = stageAssignmentService.assignUsers(principal, projectId, stageId, request)

    @DeleteMapping("/{projectId}/stages/{stageId}/assignments/{userId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPERVISOR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun unassignUser(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @PathVariable stageId: UUID,
        @PathVariable userId: UUID
    ) {
        stageAssignmentService.unassignUser(principal, projectId, stageId, userId)
    }
}

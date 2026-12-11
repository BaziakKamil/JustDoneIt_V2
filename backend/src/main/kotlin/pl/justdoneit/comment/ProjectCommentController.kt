package pl.justdoneit.comment

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.MediaType
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.PageResponse
import java.util.UUID

@RestController
@RequestMapping("/api/v1/projects/{projectId}/comments")
@Tag(name = "Comments", description = "Append-only project comments")
class ProjectCommentController(
    private val projectCommentService: ProjectCommentService
) {
    @GetMapping
    @Operation(summary = "List comments for a project with pagination")
    fun listComments(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @Parameter(description = "Zero-based page index (default 0)")
        @RequestParam(required = false) page: Int?,
        @Parameter(description = "Page size between 1 and 100 (default 20)")
        @RequestParam(required = false) size: Int?,
        @Parameter(description = "Sort format 'field,asc|desc' (default createdAt,desc). Allowed: createdAt")
        @RequestParam(required = false) sort: String?
    ): PageResponse<ProjectCommentResponse> = projectCommentService.listComments(
        actor = principal,
        projectId = projectId,
        page = page,
        size = size,
        sort = sort
    )

    @PostMapping
    @Operation(summary = "Add a comment to a project (supports Idempotency-Key header; append-only)")
    @ApiResponses(
        ApiResponse(responseCode = "201", description = "Created"),
        ApiResponse(
            responseCode = "409",
            description = "Project closed or idempotency key reused with different payload",
            content = [Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = Schema(implementation = ProblemDetail::class))]
        )
    )
    fun createComment(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @Parameter(description = "Optional idempotency key (max 255 chars, 24h TTL)")
        @RequestHeader(name = "Idempotency-Key", required = false) idempotencyKey: String?,
        @Valid @RequestBody request: CreateProjectCommentRequest
    ): ResponseEntity<ProjectCommentResponse> {
        val result = projectCommentService.createComment(
            actor = principal,
            projectId = projectId,
            request = request,
            idempotencyKey = idempotencyKey
        )
        return ResponseEntity.status(result.statusCode).body(result.body)
    }
}

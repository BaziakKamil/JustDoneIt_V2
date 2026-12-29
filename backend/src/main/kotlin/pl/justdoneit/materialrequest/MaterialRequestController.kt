package pl.justdoneit.materialrequest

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
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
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
@RequestMapping("/api/v1/projects/{projectId}/material-requests")
@Tag(name = "Material Requests", description = "Material shortage requests and resolution workflow")
class MaterialRequestController(
    private val materialRequestService: MaterialRequestService
) {
    @GetMapping
    @Operation(summary = "List material requests for a project with optional status filter and pagination")
    fun listMaterialRequests(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @RequestParam(required = false) status: MaterialRequestStatus?,
        @Parameter(description = "Zero-based page index (default 0)")
        @RequestParam(required = false) page: Int?,
        @Parameter(description = "Page size between 1 and 100 (default 20)")
        @RequestParam(required = false) size: Int?,
        @Parameter(description = "Sort format 'field,asc|desc' (default createdAt,desc). Allowed: createdAt, updatedAt, status, itemName")
        @RequestParam(required = false) sort: String?
    ): PageResponse<MaterialRequestResponse> = materialRequestService.listMaterialRequests(
        actor = principal,
        projectId = projectId,
        status = status,
        page = page,
        size = size,
        sort = sort
    )

    @PostMapping
    @Operation(summary = "Create a material shortage request (supports Idempotency-Key header)")
    @ApiResponses(
        ApiResponse(responseCode = "201", description = "Created"),
        ApiResponse(
            responseCode = "409",
            description = "Project closed or idempotency key reused with different payload",
            content = [Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE, schema = Schema(implementation = ProblemDetail::class))]
        )
    )
    fun createMaterialRequest(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @Parameter(description = "Optional idempotency key (max 255 chars, 7d TTL)")
        @RequestHeader(name = "Idempotency-Key", required = false) idempotencyKey: String?,
        @Valid @RequestBody request: CreateMaterialRequestRequest
    ): ResponseEntity<MaterialRequestResponse> {
        val result = materialRequestService.createMaterialRequest(
            actor = principal,
            projectId = projectId,
            request = request,
            idempotencyKey = idempotencyKey
        )
        return ResponseEntity.status(result.statusCode).body(result.body)
    }

    @PatchMapping("/{requestId}/status")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPERVISOR')")
    @Operation(summary = "Update material request status (PREPARED or RESOLVED)")
    fun updateMaterialRequestStatus(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @PathVariable requestId: UUID,
        @Valid @RequestBody request: UpdateMaterialRequestStatusRequest
    ): MaterialRequestResponse = materialRequestService.updateStatus(
        actor = principal,
        projectId = projectId,
        requestId = requestId,
        request = request
    )
}

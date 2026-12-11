package pl.justdoneit.attachment

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.headers.Header
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.core.io.Resource
import org.springframework.http.ContentDisposition
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RequestPart
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.PageResponse
import java.nio.charset.StandardCharsets
import java.util.UUID

@RestController
@RequestMapping("/api/v1/projects/{projectId}/attachments")
@Tag(name = "Attachments", description = "Project PDF plans and construction site photos (max 15 MB)")
class AttachmentController(
    private val attachmentService: AttachmentService
) {
    @GetMapping
    @Operation(summary = "List attachments for a project with optional type filter and pagination")
    fun listAttachments(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @RequestParam(required = false) type: AttachmentType?,
        @Parameter(description = "Zero-based page index (default 0)")
        @RequestParam(required = false) page: Int?,
        @Parameter(description = "Page size between 1 and 100 (default 20)")
        @RequestParam(required = false) size: Int?,
        @Parameter(description = "Sort format 'field,asc|desc' (default createdAt,desc). Allowed: createdAt, fileName, fileSizeBytes, type")
        @RequestParam(required = false) sort: String?
    ): PageResponse<AttachmentResponse> = attachmentService.listAttachments(
        actor = principal,
        projectId = projectId,
        type = type,
        page = page,
        size = size,
        sort = sort
    )

    @PostMapping(consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Upload an attachment (PDF for PLAN_PDF, JPEG/PNG/WebP for photos; max 15 MB)")
    fun uploadAttachment(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @RequestPart("file") file: MultipartFile,
        @Parameter(description = "Attachment category (sent as multipart form field or query parameter)")
        @RequestParam("type") type: AttachmentType,
        @Parameter(description = "Optional stage ID within the project (multipart form field or query parameter)")
        @RequestParam("stageId", required = false) stageId: UUID?
    ): AttachmentResponse = attachmentService.uploadAttachment(
        actor = principal,
        projectId = projectId,
        type = type,
        stageId = stageId,
        file = file
    )

    @GetMapping("/{attachmentId}/content")
    @Operation(summary = "Download attachment binary content with verified Content-Type and Content-Disposition")
    @ApiResponse(
        responseCode = "200",
        description = "Binary file stream",
        headers = [
            Header(
                name = HttpHeaders.CONTENT_DISPOSITION,
                description = "RFC 5987 attachment filename header (exposed via CORS)",
                schema = Schema(type = "string")
            )
        ]
    )
    fun downloadAttachment(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @PathVariable attachmentId: UUID
    ): ResponseEntity<Resource> {
        val content = attachmentService.getAttachmentContent(principal, projectId, attachmentId)
        val disposition = ContentDisposition.attachment()
            .filename(content.fileName, StandardCharsets.UTF_8)
            .build()
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(content.mimeType))
            .contentLength(content.fileSizeBytes)
            .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
            .header("Content-Security-Policy", "default-src 'none'; sandbox")
            .body(content.resource)
    }

    @DeleteMapping("/{attachmentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete an attachment and its stored file (forbidden when project is CLOSED)")
    fun deleteAttachment(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @PathVariable attachmentId: UUID
    ) {
        attachmentService.deleteAttachment(principal, projectId, attachmentId)
    }
}

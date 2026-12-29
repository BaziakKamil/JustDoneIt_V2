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
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RequestPart
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.HttpPreconditions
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
    @Operation(summary = "Upload an attachment (PDF for PLAN_PDF, JPEG/PNG/WebP for photos; max 15 MB; supports Idempotency-Key)")
    fun uploadAttachment(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @RequestPart("file") file: MultipartFile,
        @Parameter(description = "Attachment category (sent as multipart form field or query parameter)")
        @RequestParam("type") type: AttachmentType,
        @Parameter(description = "Optional stage ID within the project (multipart form field or query parameter)")
        @RequestParam("stageId", required = false) stageId: UUID?,
        @Parameter(description = "Optional idempotency key (max 255 chars, 7d TTL)")
        @RequestHeader(name = "Idempotency-Key", required = false) idempotencyKey: String?
    ): ResponseEntity<AttachmentResponse> {
        val result = attachmentService.uploadAttachment(
            actor = principal,
            projectId = projectId,
            type = type,
            stageId = stageId,
            file = file,
            idempotencyKey = idempotencyKey
        )
        return ResponseEntity.status(result.statusCode)
            .eTag(HttpPreconditions.attachmentEtag(result.body.id, result.body.contentSha256))
            .body(result.body)
    }

    @GetMapping("/{attachmentId}/content")
    @Operation(summary = "Download attachment binary content with verified Content-Type, Content-Disposition, and ETag/304")
    @ApiResponse(
        responseCode = "200",
        description = "Binary file stream",
        headers = [
            Header(
                name = HttpHeaders.CONTENT_DISPOSITION,
                description = "RFC 5987 attachment filename header (exposed via CORS)",
                schema = Schema(type = "string")
            ),
            Header(
                name = HttpHeaders.ETAG,
                description = "Strong content ETag (sha256-based; exposed via CORS)",
                schema = Schema(type = "string")
            )
        ]
    )
    @ApiResponse(responseCode = "304", description = "Not Modified when If-None-Match matches current ETag")
    fun downloadAttachment(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable projectId: UUID,
        @PathVariable attachmentId: UUID,
        @RequestHeader(name = HttpHeaders.IF_NONE_MATCH, required = false) ifNoneMatch: String?
    ): ResponseEntity<Resource> {
        val download = attachmentService.getAttachmentContent(principal, projectId, attachmentId, ifNoneMatch)
        val content = download.content
            ?: return ResponseEntity.status(HttpStatus.NOT_MODIFIED)
                .eTag(download.etag)
                .header(HttpHeaders.CACHE_CONTROL, HttpPreconditions.PRIVATE_NO_CACHE)
                .build()
        val disposition = ContentDisposition.attachment()
            .filename(content.fileName, StandardCharsets.UTF_8)
            .build()
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(content.mimeType))
            .contentLength(content.fileSizeBytes)
            .eTag(download.etag)
            .header(HttpHeaders.CACHE_CONTROL, HttpPreconditions.PRIVATE_NO_CACHE)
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

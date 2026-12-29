package pl.justdoneit.attachment

import org.slf4j.LoggerFactory
import org.springframework.data.domain.Sort
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import org.springframework.web.multipart.MultipartFile
import pl.justdoneit.project.ProjectAccessGuard
import pl.justdoneit.project.ProjectEntity
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.ConflictException
import pl.justdoneit.shared.ForbiddenException
import pl.justdoneit.shared.HttpPreconditions
import pl.justdoneit.shared.IdempotencyService
import pl.justdoneit.shared.IdempotentExecutionResult
import pl.justdoneit.shared.PageRequestFactory
import pl.justdoneit.shared.PageResponse
import pl.justdoneit.shared.PayloadTooLargeException
import pl.justdoneit.shared.ResourceNotFoundException
import pl.justdoneit.shared.UserDisplayLookup
import pl.justdoneit.shared.ValidationException
import pl.justdoneit.shared.toPageResponse
import java.security.MessageDigest
import java.time.Clock
import java.util.HexFormat
import java.util.UUID

@Service
class AttachmentService(
    private val attachmentRepository: AttachmentRepository,
    private val projectAccessGuard: ProjectAccessGuard,
    private val userDisplayLookup: UserDisplayLookup,
    private val attachmentFileValidator: AttachmentFileValidator,
    private val fileStorageService: FileStorageService,
    private val storageProperties: StorageProperties,
    private val idempotencyService: IdempotencyService,
    private val clock: Clock
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Transactional(readOnly = true)
    fun listAttachments(
        actor: AuthenticatedUser,
        projectId: UUID,
        type: AttachmentType?,
        page: Int?,
        size: Int?,
        sort: String?
    ): PageResponse<AttachmentResponse> {
        val project = projectAccessGuard.requireVisibleProject(actor, projectId)
        projectAccessGuard.requireParticipantOrManager(actor, project)

        val pageable = PageRequestFactory.create(
            page = page,
            size = size,
            sort = sort,
            defaultSort = DEFAULT_SORT,
            allowedSortFields = ALLOWED_SORT_FIELDS
        )

        val resultPage = if (type != null) {
            attachmentRepository.findAllByProjectIdAndType(project.id, type, pageable)
        } else {
            attachmentRepository.findAllByProjectId(project.id, pageable)
        }
        val usersById = userDisplayLookup.findByIds(resultPage.content.map { it.uploadedById })
        return resultPage.map { it.toResponse(usersById) }.toPageResponse()
    }

    fun uploadAttachment(
        actor: AuthenticatedUser,
        projectId: UUID,
        type: AttachmentType,
        stageId: UUID?,
        file: MultipartFile,
        idempotencyKey: String? = null
    ): IdempotentExecutionResult<AttachmentResponse> {
        val endpoint = "POST /api/v1/projects/$projectId/attachments"
        val normalizedKey = idempotencyKey?.let { idempotencyService.validateKey(it) }

        // Fast read-only authorization & validation before performing up to 15 MB of disk I/O outside any DB transaction
        val preCheckedProject = projectAccessGuard.requireVisibleProject(actor, projectId)
        authorizeUpload(actor, preCheckedProject, type, stageId)
        val validated = attachmentFileValidator.validateAndInspect(file, type)

        // Avoid disk writes on legitimate idempotent replays (including after project is CLOSED or full).
        if (normalizedKey != null && idempotencyService.hasActiveRecord(actor.userId, endpoint, normalizedKey)) {
            val hashed = hashStreamBounded(file, AttachmentFileValidator.MAX_FILE_SIZE_BYTES)
            val replayPayload = ValidatedAttachmentUploadPayload(
                type = type,
                stageId = stageId,
                fileName = validated.sanitizedFileName,
                mimeType = validated.detectedMimeType,
                fileSizeBytes = hashed.bytesWritten,
                contentSha256 = hashed.sha256Hex
            )
            idempotencyService.tryReplay(
                userId = actor.userId,
                endpoint = endpoint,
                rawKey = normalizedKey,
                requestPayload = replayPayload,
                responseType = AttachmentResponse::class.java
            )?.let { return it }
        }

        // Fast-fail before disk I/O when no active idempotency record exists (prevents disk-write amplification).
        projectAccessGuard.assertNotClosed(preCheckedProject)
        assertProjectQuotaAvailable(preCheckedProject.id, validated.fileSizeBytes)

        val attachmentId = UUID.randomUUID()
        val storageKey = "${preCheckedProject.companyId}/${preCheckedProject.id}/$attachmentId"

        val stored = file.inputStream.use { input ->
            fileStorageService.store(storageKey, input, AttachmentFileValidator.MAX_FILE_SIZE_BYTES)
        }

        val payload = ValidatedAttachmentUploadPayload(
            type = type,
            stageId = stageId,
            fileName = validated.sanitizedFileName,
            mimeType = validated.detectedMimeType,
            fileSizeBytes = stored.bytesWritten,
            contentSha256 = stored.sha256Hex
        )

        return try {
            val result = idempotencyService.execute(
                userId = actor.userId,
                endpoint = endpoint,
                rawKey = normalizedKey,
                requestPayload = payload,
                responseType = AttachmentResponse::class.java,
                successStatus = HttpStatus.CREATED.value(),
                preCheck = {
                    val visibleProject = projectAccessGuard.requireVisibleProject(actor, projectId)
                    authorizeUpload(actor, visibleProject, type, stageId)
                }
            ) {
                // Re-verify all invariants under FOR UPDATE lock to eliminate TOCTOU races (CLOSED, supervisor change, quota)
                val lockedProject = projectAccessGuard.requireVisibleProjectForUpdate(actor, projectId)
                authorizeUpload(actor, lockedProject, type, stageId)
                projectAccessGuard.assertNotClosed(lockedProject)
                assertProjectQuotaAvailable(lockedProject.id, stored.bytesWritten)

                val now = clock.instant()
                val saved = attachmentRepository.saveAndFlush(
                    AttachmentEntity(
                        id = attachmentId,
                        projectId = lockedProject.id,
                        stageId = stageId,
                        type = type,
                        fileName = validated.sanitizedFileName,
                        mimeType = validated.detectedMimeType,
                        fileSizeBytes = stored.bytesWritten,
                        storageKey = storageKey,
                        contentSha256 = stored.sha256Hex,
                        uploadedById = actor.userId,
                        createdAt = now
                    )
                )
                projectAccessGuard.touchProject(lockedProject, now)
                val usersById = userDisplayLookup.findByIds(listOf(saved.uploadedById))
                saved.toResponse(usersById)
            }
            if (result.body.id != attachmentId) {
                deleteQuietly(storageKey)
            }
            result
        } catch (ex: Exception) {
            deleteQuietly(storageKey)
            throw ex
        }
    }

    @Transactional(readOnly = true)
    fun getAttachmentContent(
        actor: AuthenticatedUser,
        projectId: UUID,
        attachmentId: UUID,
        ifNoneMatch: String? = null
    ): AttachmentDownloadResult {
        // Enforce tenant & participant visibility before evaluating ETag so 304 never leaks existence.
        val project = projectAccessGuard.requireVisibleProject(actor, projectId)
        projectAccessGuard.requireParticipantOrManager(actor, project)

        val attachment = attachmentRepository.findByIdAndProjectId(attachmentId, project.id)
            ?: throw ResourceNotFoundException("Attachment not found", AttachmentErrorCodes.ATTACHMENT_NOT_FOUND)

        val etag = HttpPreconditions.attachmentEtag(attachment.id, attachment.contentSha256)
        if (HttpPreconditions.matchesIfNoneMatch(ifNoneMatch, etag)) {
            return AttachmentDownloadResult(etag = etag, content = null)
        }

        val resource = fileStorageService.loadAsResource(attachment.storageKey)
        return AttachmentDownloadResult(
            etag = etag,
            content = AttachmentContent(
                fileName = attachment.fileName,
                mimeType = attachment.mimeType,
                fileSizeBytes = attachment.fileSizeBytes,
                resource = resource
            )
        )
    }

    @Transactional
    fun deleteAttachment(
        actor: AuthenticatedUser,
        projectId: UUID,
        attachmentId: UUID
    ) {
        val project = projectAccessGuard.requireVisibleProjectForUpdate(actor, projectId)
        projectAccessGuard.requireParticipantOrManager(actor, project)
        projectAccessGuard.assertNotClosed(project)

        val attachment = attachmentRepository.findByIdAndProjectIdForUpdate(attachmentId, project.id)
            ?: throw ResourceNotFoundException("Attachment not found", AttachmentErrorCodes.ATTACHMENT_NOT_FOUND)

        if (!projectAccessGuard.isManager(actor, project) && attachment.uploadedById != actor.userId) {
            throw ForbiddenException("Workers can only delete their own attachments")
        }

        val storageKey = attachment.storageKey
        attachmentRepository.delete(attachment)
        attachmentRepository.flush()
        projectAccessGuard.touchProject(project, clock.instant())

        registerAfterCommitDelete(storageKey)
    }

    private fun authorizeUpload(
        actor: AuthenticatedUser,
        project: ProjectEntity,
        type: AttachmentType,
        stageId: UUID?
    ) {
        projectAccessGuard.requireParticipantOrManager(actor, project)
        if (type == AttachmentType.PLAN_PDF && !projectAccessGuard.isManager(actor, project)) {
            throw ForbiddenException("Only ADMIN or project SUPERVISOR can upload PLAN_PDF attachments")
        }
        if (stageId != null) {
            projectAccessGuard.requireStageInProject(project.id, stageId)
        }
    }

    private fun hashStreamBounded(file: MultipartFile, maxBytes: Long): StoredFileResult {
        val digest = MessageDigest.getInstance(SHA_256)
        val buffer = ByteArray(HASH_BUFFER_SIZE)
        var total = 0L
        file.inputStream.use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    throw PayloadTooLargeException(
                        message = "Uploaded file exceeds the maximum allowed size of 15 MB"
                    )
                }
                digest.update(buffer, 0, read)
            }
        }
        if (total == 0L) {
            throw ValidationException(mapOf("file" to "Uploaded file must not be empty"))
        }
        return StoredFileResult(
            bytesWritten = total,
            sha256Hex = HexFormat.of().formatHex(digest.digest())
        )
    }

    private fun assertProjectQuotaAvailable(projectId: UUID, incomingBytes: Long) {
        val currentCount = attachmentRepository.countByProjectId(projectId)
        if (currentCount >= storageProperties.maxAttachmentsPerProject) {
            throw ConflictException(
                code = AttachmentErrorCodes.ATTACHMENT_QUOTA_EXCEEDED,
                message = "Project attachment count limit (${storageProperties.maxAttachmentsPerProject}) exceeded"
            )
        }
        val currentBytes = attachmentRepository.sumFileSizeBytesByProjectId(projectId)
        if (currentBytes + incomingBytes > storageProperties.maxProjectStorageBytes) {
            throw ConflictException(
                code = AttachmentErrorCodes.ATTACHMENT_QUOTA_EXCEEDED,
                message = "Project attachment storage quota exceeded"
            )
        }
    }

    private fun registerAfterCommitDelete(storageKey: String) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            deleteQuietly(storageKey)
            return
        }
        TransactionSynchronizationManager.registerSynchronization(
            object : TransactionSynchronization {
                override fun afterCommit() {
                    deleteQuietly(storageKey)
                }
            }
        )
    }

    private fun deleteQuietly(storageKey: String) {
        try {
            fileStorageService.deleteIfExists(storageKey)
        } catch (ex: Exception) {
            log.warn("Failed to remove attachment file from storage: {}", storageKey, ex)
        }
    }

    private data class ValidatedAttachmentUploadPayload(
        val type: AttachmentType,
        val stageId: UUID?,
        val fileName: String,
        val mimeType: String,
        val fileSizeBytes: Long,
        val contentSha256: String
    )

    companion object {
        private const val SHA_256 = "SHA-256"
        private const val HASH_BUFFER_SIZE = 8_192
        private val DEFAULT_SORT: Sort = Sort.by(Sort.Order.desc("createdAt"))
        private val ALLOWED_SORT_FIELDS: Set<String> = setOf("createdAt", "fileName", "fileSizeBytes", "type")
    }
}

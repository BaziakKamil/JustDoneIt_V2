package pl.justdoneit.attachment

import org.slf4j.LoggerFactory
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.multipart.MultipartFile
import pl.justdoneit.project.ProjectAccessGuard
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.ConflictException
import pl.justdoneit.shared.ForbiddenException
import pl.justdoneit.shared.PageRequestFactory
import pl.justdoneit.shared.PageResponse
import pl.justdoneit.shared.ResourceNotFoundException
import pl.justdoneit.shared.UserDisplayLookup
import pl.justdoneit.shared.toPageResponse
import java.time.Clock
import java.util.UUID

@Service
class AttachmentService(
    private val attachmentRepository: AttachmentRepository,
    private val projectAccessGuard: ProjectAccessGuard,
    private val userDisplayLookup: UserDisplayLookup,
    private val attachmentFileValidator: AttachmentFileValidator,
    private val fileStorageService: FileStorageService,
    private val storageProperties: StorageProperties,
    private val transactionTemplate: TransactionTemplate,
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
        file: MultipartFile
    ): AttachmentResponse {
        // Fast read-only authorization & validation before performing up to 15 MB of disk I/O outside any DB transaction
        val preCheckedProject = projectAccessGuard.requireVisibleProject(actor, projectId)
        projectAccessGuard.requireParticipantOrManager(actor, preCheckedProject)
        projectAccessGuard.assertNotClosed(preCheckedProject)
        if (type == AttachmentType.PLAN_PDF && !projectAccessGuard.isManager(actor, preCheckedProject)) {
            throw ForbiddenException("Only ADMIN or project SUPERVISOR can upload PLAN_PDF attachments")
        }
        if (stageId != null) {
            projectAccessGuard.requireStageInProject(preCheckedProject.id, stageId)
        }

        val validated = attachmentFileValidator.validateAndInspect(file, type)
        assertProjectQuotaAvailable(preCheckedProject.id, validated.fileSizeBytes)

        val attachmentId = UUID.randomUUID()
        val storageKey = "${preCheckedProject.companyId}/${preCheckedProject.id}/$attachmentId"

        val storedSize = file.inputStream.use { input ->
            fileStorageService.store(storageKey, input, AttachmentFileValidator.MAX_FILE_SIZE_BYTES)
        }

        return try {
            checkNotNull(
                transactionTemplate.execute {
                    // Re-verify all invariants under FOR UPDATE lock to eliminate TOCTOU races (CLOSED, supervisor change, quota)
                    val lockedProject = projectAccessGuard.requireVisibleProjectForUpdate(actor, projectId)
                    projectAccessGuard.requireParticipantOrManager(actor, lockedProject)
                    projectAccessGuard.assertNotClosed(lockedProject)
                    if (type == AttachmentType.PLAN_PDF && !projectAccessGuard.isManager(actor, lockedProject)) {
                        throw ForbiddenException("Only ADMIN or project SUPERVISOR can upload PLAN_PDF attachments")
                    }
                    if (stageId != null) {
                        projectAccessGuard.requireStageInProject(lockedProject.id, stageId)
                    }
                    assertProjectQuotaAvailable(lockedProject.id, storedSize)

                    val saved = attachmentRepository.saveAndFlush(
                        AttachmentEntity(
                            id = attachmentId,
                            projectId = lockedProject.id,
                            stageId = stageId,
                            type = type,
                            fileName = validated.sanitizedFileName,
                            mimeType = validated.detectedMimeType,
                            fileSizeBytes = storedSize,
                            storageKey = storageKey,
                            uploadedById = actor.userId,
                            createdAt = clock.instant()
                        )
                    )
                    val usersById = userDisplayLookup.findByIds(listOf(saved.uploadedById))
                    saved.toResponse(usersById)
                }
            )
        } catch (ex: Exception) {
            deleteQuietly(storageKey)
            throw ex
        }
    }

    @Transactional(readOnly = true)
    fun getAttachmentContent(
        actor: AuthenticatedUser,
        projectId: UUID,
        attachmentId: UUID
    ): AttachmentContent {
        val project = projectAccessGuard.requireVisibleProject(actor, projectId)
        projectAccessGuard.requireParticipantOrManager(actor, project)

        val attachment = attachmentRepository.findByIdAndProjectId(attachmentId, project.id)
            ?: throw ResourceNotFoundException("Attachment not found", AttachmentErrorCodes.ATTACHMENT_NOT_FOUND)

        val resource = fileStorageService.loadAsResource(attachment.storageKey)
        return AttachmentContent(
            fileName = attachment.fileName,
            mimeType = attachment.mimeType,
            fileSizeBytes = attachment.fileSizeBytes,
            resource = resource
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

        registerAfterCommitDelete(storageKey)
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

    companion object {
        private val DEFAULT_SORT: Sort = Sort.by(Sort.Order.desc("createdAt"))
        private val ALLOWED_SORT_FIELDS: Set<String> = setOf("createdAt", "fileName", "fileSizeBytes", "type")
    }
}

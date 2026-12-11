package pl.justdoneit.attachment

import org.slf4j.LoggerFactory
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import org.springframework.web.multipart.MultipartFile
import pl.justdoneit.project.ProjectAccessGuard
import pl.justdoneit.project.ProjectErrorCodes
import pl.justdoneit.project.stage.StageRepository
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.ForbiddenException
import pl.justdoneit.shared.PageRequestFactory
import pl.justdoneit.shared.PageResponse
import pl.justdoneit.shared.ResourceNotFoundException
import pl.justdoneit.shared.toPageResponse
import java.time.Clock
import java.util.UUID

@Service
class AttachmentService(
    private val attachmentRepository: AttachmentRepository,
    private val stageRepository: StageRepository,
    private val projectAccessGuard: ProjectAccessGuard,
    private val attachmentFileValidator: AttachmentFileValidator,
    private val fileStorageService: FileStorageService,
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
        return resultPage.map { it.toResponse() }.toPageResponse()
    }

    @Transactional
    fun uploadAttachment(
        actor: AuthenticatedUser,
        projectId: UUID,
        type: AttachmentType,
        stageId: UUID?,
        file: MultipartFile
    ): AttachmentResponse {
        // Pre-validate read-only access and perform file I/O before acquiring FOR UPDATE lock
        val visibleProject = projectAccessGuard.requireVisibleProject(actor, projectId)
        projectAccessGuard.requireParticipantOrManager(actor, visibleProject)
        projectAccessGuard.assertNotClosed(visibleProject)

        if (type == AttachmentType.PLAN_PDF && !projectAccessGuard.isManager(actor, visibleProject)) {
            throw ForbiddenException("Only ADMIN or project SUPERVISOR can upload PLAN_PDF attachments")
        }

        if (stageId != null && !stageRepository.existsByIdAndProjectId(stageId, visibleProject.id)) {
            throw ResourceNotFoundException("Stage not found", ProjectErrorCodes.STAGE_NOT_FOUND)
        }

        val validated = attachmentFileValidator.validateAndInspect(file, type)
        val attachmentId = UUID.randomUUID()
        val storageKey = "attachments/${visibleProject.id}/$attachmentId"

        val storedSize = file.inputStream.use { input ->
            fileStorageService.store(storageKey, input, AttachmentFileValidator.MAX_FILE_SIZE_BYTES)
        }
        registerRollbackCleanup(storageKey)

        // Acquire FOR UPDATE lock briefly right before commit to serialize against concurrent CLOSED transitions
        val lockedProject = projectAccessGuard.requireVisibleProjectForUpdate(actor, projectId)
        projectAccessGuard.requireParticipantOrManager(actor, lockedProject)
        projectAccessGuard.assertNotClosed(lockedProject)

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
        return saved.toResponse()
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

    private fun registerRollbackCleanup(storageKey: String) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return
        TransactionSynchronizationManager.registerSynchronization(
            object : TransactionSynchronization {
                override fun afterCompletion(status: Int) {
                    if (status != TransactionSynchronization.STATUS_COMMITTED) {
                        deleteQuietly(storageKey)
                    }
                }
            }
        )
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

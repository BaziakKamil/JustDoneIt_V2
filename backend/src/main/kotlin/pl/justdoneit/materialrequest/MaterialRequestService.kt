package pl.justdoneit.materialrequest

import org.springframework.data.domain.Sort
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import pl.justdoneit.notification.NotificationPublisher
import pl.justdoneit.notification.NotificationType
import pl.justdoneit.project.ProjectAccessGuard
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.ConflictException
import pl.justdoneit.shared.IdempotencyService
import pl.justdoneit.shared.IdempotentExecutionResult
import pl.justdoneit.shared.InputValidation
import pl.justdoneit.shared.PageRequestFactory
import pl.justdoneit.shared.PageResponse
import pl.justdoneit.shared.ResourceNotFoundException
import pl.justdoneit.shared.UserDisplayLookup
import pl.justdoneit.shared.ValidationException
import pl.justdoneit.shared.toPageResponse
import java.time.Clock
import java.util.UUID

@Service
class MaterialRequestService(
    private val materialRequestRepository: MaterialRequestRepository,
    private val projectAccessGuard: ProjectAccessGuard,
    private val userDisplayLookup: UserDisplayLookup,
    private val notificationPublisher: NotificationPublisher,
    private val idempotencyService: IdempotencyService,
    private val clock: Clock
) {
    @Transactional(readOnly = true)
    fun listMaterialRequests(
        actor: AuthenticatedUser,
        projectId: UUID,
        status: MaterialRequestStatus?,
        page: Int?,
        size: Int?,
        sort: String?
    ): PageResponse<MaterialRequestResponse> {
        val project = projectAccessGuard.requireVisibleProject(actor, projectId)
        projectAccessGuard.requireParticipantOrManager(actor, project)

        val pageable = PageRequestFactory.create(
            page = page,
            size = size,
            sort = sort,
            defaultSort = DEFAULT_SORT,
            allowedSortFields = ALLOWED_SORT_FIELDS
        )

        val resultPage = if (status != null) {
            materialRequestRepository.findAllByProjectIdAndStatus(project.id, status, pageable)
        } else {
            materialRequestRepository.findAllByProjectId(project.id, pageable)
        }
        val usersById = userDisplayLookup.findByIds(
            resultPage.content.flatMap { listOfNotNull(it.requestedById, it.targetSupervisorId, it.resolvedById) }
        )
        return resultPage.map { it.toResponse(usersById) }.toPageResponse()
    }

    fun createMaterialRequest(
        actor: AuthenticatedUser,
        projectId: UUID,
        request: CreateMaterialRequestRequest,
        idempotencyKey: String?
    ): IdempotentExecutionResult<MaterialRequestResponse> {
        val validated = validateCreateRequest(request)
        val endpoint = "POST /api/v1/projects/$projectId/material-requests"

        return idempotencyService.execute(
            userId = actor.userId,
            endpoint = endpoint,
            rawKey = idempotencyKey,
            requestPayload = validated,
            responseType = MaterialRequestResponse::class.java,
            successStatus = HttpStatus.CREATED.value(),
            preCheck = {
                val visibleProject = projectAccessGuard.requireVisibleProject(actor, projectId)
                projectAccessGuard.requireParticipantOrManager(actor, visibleProject)
            }
        ) {
            val project = projectAccessGuard.requireVisibleProjectForUpdate(actor, projectId)
            projectAccessGuard.requireParticipantOrManager(actor, project)
            projectAccessGuard.assertNotClosed(project)

            if (validated.stageId != null) {
                projectAccessGuard.requireStageInProject(project.id, validated.stageId)
            }

            val now = clock.instant()
            val saved = materialRequestRepository.save(
                MaterialRequestEntity(
                    projectId = project.id,
                    stageId = validated.stageId,
                    requestedById = actor.userId,
                    targetSupervisorId = project.supervisorId,
                    itemName = validated.itemName,
                    quantityNote = validated.quantityNote,
                    status = MaterialRequestStatus.OPEN,
                    createdAt = now,
                    updatedAt = now
                )
            )
            projectAccessGuard.touchProject(project, now)

            if (project.supervisorId != actor.userId) {
                val noteSuffix = validated.quantityNote?.let { " ($it)" } ?: ""
                notificationPublisher.publish(
                    companyId = project.companyId,
                    recipientUserId = project.supervisorId,
                    type = NotificationType.MATERIAL_REQUEST_CREATED,
                    title = "Material needed: ${validated.itemName}",
                    body = "Material request in project '${project.title}': ${validated.itemName}$noteSuffix",
                    projectId = project.id,
                    createdAt = now
                )
            }

            val usersById = userDisplayLookup.findByIds(
                listOfNotNull(saved.requestedById, saved.targetSupervisorId, saved.resolvedById)
            )
            saved.toResponse(usersById)
        }
    }

    @Transactional
    fun updateStatus(
        actor: AuthenticatedUser,
        projectId: UUID,
        requestId: UUID,
        request: UpdateMaterialRequestStatusRequest
    ): MaterialRequestResponse {
        val project = projectAccessGuard.requireEditableProjectForUpdate(actor, projectId)
        val materialRequest = materialRequestRepository.findByIdAndProjectIdForUpdate(requestId, project.id)
            ?: throw ResourceNotFoundException(
                message = "Material request not found",
                code = MaterialRequestErrorCodes.MATERIAL_REQUEST_NOT_FOUND
            )

        if (!isTransitionAllowed(materialRequest.status, request.status)) {
            throw ConflictException(
                code = MaterialRequestErrorCodes.INVALID_MATERIAL_REQUEST_TRANSITION,
                message = "Cannot transition material request from ${materialRequest.status} to ${request.status}"
            )
        }

        val now = clock.instant()
        materialRequest.status = request.status
        materialRequest.updatedAt = now
        if (request.status == MaterialRequestStatus.RESOLVED) {
            materialRequest.resolvedAt = now
            materialRequest.resolvedById = actor.userId
        }
        materialRequestRepository.save(materialRequest)
        projectAccessGuard.touchProject(project, now)

        if (materialRequest.requestedById != actor.userId) {
            notificationPublisher.publish(
                companyId = project.companyId,
                recipientUserId = materialRequest.requestedById,
                type = NotificationType.MATERIAL_REQUEST_STATUS_CHANGED,
                title = "Material request updated: ${materialRequest.itemName}",
                body = "Status changed to ${request.status.name} in project '${project.title}'",
                projectId = project.id,
                createdAt = now
            )
        }

        val usersById = userDisplayLookup.findByIds(
            listOfNotNull(materialRequest.requestedById, materialRequest.targetSupervisorId, materialRequest.resolvedById)
        )
        return materialRequest.toResponse(usersById)
    }

    private fun validateCreateRequest(request: CreateMaterialRequestRequest): ValidatedCreateRequest {
        val errors = mutableMapOf<String, String>()
        val itemName = InputValidation.validateRequiredText("itemName", request.itemName, "Item name", errors)
        val quantityNote = request.quantityNote?.let {
            InputValidation.validateOptionalText("quantityNote", it, "Quantity note", errors)
        }
        if (errors.isNotEmpty()) {
            throw ValidationException(errors)
        }
        return ValidatedCreateRequest(
            itemName = checkNotNull(itemName),
            quantityNote = quantityNote,
            stageId = request.stageId
        )
    }

    private fun isTransitionAllowed(from: MaterialRequestStatus, to: MaterialRequestStatus): Boolean = when (from) {
        MaterialRequestStatus.OPEN -> to == MaterialRequestStatus.PREPARED || to == MaterialRequestStatus.RESOLVED
        MaterialRequestStatus.PREPARED -> to == MaterialRequestStatus.RESOLVED
        MaterialRequestStatus.RESOLVED -> false
    }

    private data class ValidatedCreateRequest(
        val itemName: String,
        val quantityNote: String?,
        val stageId: UUID?
    )

    companion object {
        private val DEFAULT_SORT: Sort = Sort.by(Sort.Order.desc("createdAt"))
        private val ALLOWED_SORT_FIELDS: Set<String> = setOf("createdAt", "updatedAt", "status", "itemName")
    }
}

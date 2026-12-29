package pl.justdoneit.comment

import org.springframework.data.domain.Sort
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import pl.justdoneit.project.ProjectAccessGuard
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.IdempotencyService
import pl.justdoneit.shared.IdempotentExecutionResult
import pl.justdoneit.shared.InputValidation
import pl.justdoneit.shared.PageRequestFactory
import pl.justdoneit.shared.PageResponse
import pl.justdoneit.shared.UserDisplayLookup
import pl.justdoneit.shared.ValidationException
import pl.justdoneit.shared.toPageResponse
import java.time.Clock
import java.util.UUID

@Service
class ProjectCommentService(
    private val projectCommentRepository: ProjectCommentRepository,
    private val projectAccessGuard: ProjectAccessGuard,
    private val userDisplayLookup: UserDisplayLookup,
    private val idempotencyService: IdempotencyService,
    private val clock: Clock
) {
    @Transactional(readOnly = true)
    fun listComments(
        actor: AuthenticatedUser,
        projectId: UUID,
        page: Int?,
        size: Int?,
        sort: String?
    ): PageResponse<ProjectCommentResponse> {
        val project = projectAccessGuard.requireVisibleProject(actor, projectId)
        projectAccessGuard.requireParticipantOrManager(actor, project)

        val pageable = PageRequestFactory.create(
            page = page,
            size = size,
            sort = sort,
            defaultSort = DEFAULT_SORT,
            allowedSortFields = ALLOWED_SORT_FIELDS
        )
        val commentsPage = projectCommentRepository.findAllByProjectId(project.id, pageable)
        val usersById = userDisplayLookup.findByIds(commentsPage.content.map { it.authorId })
        return commentsPage
            .map { it.toResponse(usersById) }
            .toPageResponse()
    }

    fun createComment(
        actor: AuthenticatedUser,
        projectId: UUID,
        request: CreateProjectCommentRequest,
        idempotencyKey: String?
    ): IdempotentExecutionResult<ProjectCommentResponse> {
        val errors = mutableMapOf<String, String>()
        val cleanContent = InputValidation.validateRequiredText("content", request.content, "Comment content", errors)
        if (errors.isNotEmpty()) {
            throw ValidationException(errors)
        }
        val validatedPayload = ValidatedCommentPayload(checkNotNull(cleanContent))
        val endpoint = "POST /api/v1/projects/$projectId/comments"

        return idempotencyService.execute(
            userId = actor.userId,
            endpoint = endpoint,
            rawKey = idempotencyKey,
            requestPayload = validatedPayload,
            responseType = ProjectCommentResponse::class.java,
            successStatus = HttpStatus.CREATED.value(),
            preCheck = {
                val visibleProject = projectAccessGuard.requireVisibleProject(actor, projectId)
                projectAccessGuard.requireParticipantOrManager(actor, visibleProject)
            }
        ) {
            val project = projectAccessGuard.requireVisibleProjectForUpdate(actor, projectId)
            projectAccessGuard.requireParticipantOrManager(actor, project)
            projectAccessGuard.assertNotClosed(project)

            val now = clock.instant()
            val saved = projectCommentRepository.save(
                ProjectCommentEntity(
                    projectId = project.id,
                    authorId = actor.userId,
                    content = validatedPayload.content,
                    createdAt = now
                )
            )
            projectAccessGuard.touchProject(project, now)
            val usersById = userDisplayLookup.findByIds(listOf(saved.authorId))
            saved.toResponse(usersById)
        }
    }

    private data class ValidatedCommentPayload(
        val content: String
    )

    companion object {
        private val DEFAULT_SORT: Sort = Sort.by(Sort.Order.desc("createdAt"))
        private val ALLOWED_SORT_FIELDS: Set<String> = setOf("createdAt")
    }
}

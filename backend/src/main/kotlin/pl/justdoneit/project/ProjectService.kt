package pl.justdoneit.project

import org.springframework.data.domain.Sort
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import pl.justdoneit.company.CompanyErrorCodes
import pl.justdoneit.company.CompanyRepository
import pl.justdoneit.notification.NotificationPublisher
import pl.justdoneit.notification.NotificationType
import pl.justdoneit.project.stage.StageAssignmentRepository
import pl.justdoneit.project.stage.StageEntity
import pl.justdoneit.project.stage.StageRepository
import pl.justdoneit.project.stage.StageStatus
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.ConflictException
import pl.justdoneit.shared.ForbiddenException
import pl.justdoneit.shared.HttpPreconditions
import pl.justdoneit.shared.InputValidation
import pl.justdoneit.shared.PageRequestFactory
import pl.justdoneit.shared.PageResponse
import pl.justdoneit.shared.ProjectOpenMaterialRequestCounter
import pl.justdoneit.shared.ResourceNotFoundException
import pl.justdoneit.shared.SqlLikeUtils
import pl.justdoneit.shared.UserDisplayLookup
import pl.justdoneit.shared.UserRole
import pl.justdoneit.shared.ValidationException
import pl.justdoneit.shared.toPageResponse
import pl.justdoneit.user.UserRepository
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

@Service
class ProjectService(
    private val companyRepository: CompanyRepository,
    private val projectRepository: ProjectRepository,
    private val projectStatusHistoryRepository: ProjectStatusHistoryRepository,
    private val stageRepository: StageRepository,
    private val stageAssignmentRepository: StageAssignmentRepository,
    private val userRepository: UserRepository,
    private val projectAccessGuard: ProjectAccessGuard,
    private val projectDetailsAssembler: ProjectDetailsAssembler,
    private val userDisplayLookup: UserDisplayLookup,
    private val projectOpenMaterialRequestCounter: ProjectOpenMaterialRequestCounter,
    private val notificationPublisher: NotificationPublisher,
    private val clock: Clock
) {
    @Transactional(readOnly = true)
    fun listProjects(
        actor: AuthenticatedUser,
        view: ProjectView?,
        assignedToMe: Boolean?,
        supervisorId: UUID?,
        search: String?,
        updatedSince: Instant? = null,
        page: Int?,
        size: Int?,
        sort: String?
    ): PageResponse<ProjectSummaryResponse> {
        val pageable = PageRequestFactory.create(
            page = page,
            size = size,
            sort = sort,
            defaultSort = DEFAULT_SORT,
            allowedSortFields = ALLOWED_SORT_FIELDS
        )

        val trimmedSearch = InputValidation.validateSearchQuery(search)
        val validatedUpdatedSince = InputValidation.validateUpdatedSince(updatedSince)
        val resolvedView = view ?: ProjectView.ALL
        val poolOnly = resolvedView == ProjectView.POOL
        val statuses = statusesForView(resolvedView)
        val filterStatuses = statuses.isNotEmpty()
        val hasSearch = trimmedSearch.isNotEmpty()
        val searchPattern = if (hasSearch) SqlLikeUtils.containsPattern(trimmedSearch) else ""

        // Capture sync cursor before querying so concurrent writes are caught on the next delta sync.
        val serverTime = clock.instant()
        val companyId = actor.requireCompanyId()
        val projectsPage = projectRepository.searchVisibleProjects(
            companyId = companyId,
            isAdmin = actor.role == UserRole.ADMIN,
            isSupervisor = actor.role == UserRole.SUPERVISOR,
            actorId = actor.userId,
            poolOnly = poolOnly,
            filterStatuses = filterStatuses,
            statuses = if (filterStatuses) statuses else listOf(ProjectStatus.PLANNED),
            assignedToMe = assignedToMe == true,
            supervisorId = supervisorId,
            hasSearch = hasSearch,
            searchPattern = searchPattern,
            hasUpdatedSince = validatedUpdatedSince != null,
            updatedSince = validatedUpdatedSince ?: Instant.EPOCH,
            pageable = pageable
        )

        val projectIds = projectsPage.content.map { it.id }
        if (projectIds.isEmpty()) {
            return projectsPage.map { it.toSummaryResponse() }.toPageResponse(serverTime = serverTime)
        }

        val supervisorsById = userDisplayLookup.findByIds(projectsPage.content.map { it.supervisorId })
        val mainStageIdByProjectId = mutableMapOf<UUID, UUID>()
        stageRepository.findStageIdsByProjectIdInOrdered(projectIds).forEach { row ->
            val pId = row[0] as UUID
            val sId = row[1] as UUID
            mainStageIdByProjectId.putIfAbsent(pId, sId)
        }
        val activeAssignmentsByProjectId = stageAssignmentRepository
            .countActiveAssignmentsByProjectIds(projectIds)
            .associate { row -> (row[0] as UUID) to (row[1] as Number).toInt() }
        val actorAssignedProjectIds = if (actor.role == UserRole.ADMIN) {
            emptySet()
        } else {
            stageAssignmentRepository.findProjectIdsWithActiveAssignmentForUser(projectIds, actor.userId)
        }
        val eligibleMaterialCountProjectIds = projectsPage.content
            .filter { project ->
                actor.role == UserRole.ADMIN ||
                    (actor.role == UserRole.SUPERVISOR && project.supervisorId == actor.userId) ||
                    project.id in actorAssignedProjectIds
            }
            .map { it.id }
        val openMaterialCountsByProjectId = if (eligibleMaterialCountProjectIds.isEmpty()) {
            emptyMap()
        } else {
            projectOpenMaterialRequestCounter.countOpenByProjectIds(eligibleMaterialCountProjectIds)
        }

        return projectsPage.map { project ->
            val activeCount = activeAssignmentsByProjectId[project.id] ?: 0
            project.toSummaryResponse(
                supervisorFullName = supervisorsById[project.supervisorId]?.fullName,
                mainStageId = mainStageIdByProjectId[project.id],
                activeAssignmentsCount = activeCount,
                openMaterialRequestsCount = openMaterialCountsByProjectId[project.id] ?: 0
            )
        }.toPageResponse(serverTime = serverTime)
    }

    @Transactional(readOnly = true)
    fun getProjectDetails(
        actor: AuthenticatedUser,
        projectId: UUID,
        ifNoneMatch: String? = null
    ): ConditionalProjectDetailsResult {
        val serverTime = clock.instant()
        // Always enforce tenant & visibility checks before evaluating ETag so 304 never leaks existence.
        val project = projectAccessGuard.requireVisibleProject(actor, projectId)
        val etag = HttpPreconditions.projectEtag(project.version)
        if (HttpPreconditions.matchesIfNoneMatch(ifNoneMatch, etag)) {
            return ConditionalProjectDetailsResult(etag = etag, serverTime = serverTime, details = null)
        }
        return ConditionalProjectDetailsResult(
            etag = etag,
            serverTime = serverTime,
            details = projectDetailsAssembler.buildDetailsResponse(project)
        )
    }

    @Transactional
    fun createProject(actor: AuthenticatedUser, request: CreateProjectRequest): ProjectDetailsResponse {
        val companyId = actor.requireCompanyId()
        if (actor.role == UserRole.SUPERVISOR && request.supervisorId != actor.userId) {
            throw ForbiddenException(
                message = "SUPERVISOR can only assign themselves as project supervisor",
                code = ProjectErrorCodes.SUPERVISOR_CHANGE_FORBIDDEN
            )
        }
        val lockedCompany = companyRepository.findByIdForUpdate(companyId)
            ?: throw ResourceNotFoundException("Company not found", CompanyErrorCodes.COMPANY_NOT_FOUND)
        val maxProjects = lockedCompany.maxProjects
        if (maxProjects != null && projectRepository.countByCompanyId(companyId) >= maxProjects) {
            throw ConflictException(
                code = CompanyErrorCodes.COMPANY_PROJECT_LIMIT_EXCEEDED,
                message = "Company project limit ($maxProjects) has been reached"
            )
        }

        val validated = validateCreateRequest(companyId, request)
        val now = clock.instant()

        val project = projectRepository.saveAndFlush(
            ProjectEntity(
                companyId = companyId,
                title = validated.title,
                address = validated.address,
                description = validated.description,
                status = ProjectStatus.PLANNED,
                startDate = request.startDate,
                plannedEndDate = request.plannedEndDate,
                supervisorId = request.supervisorId,
                createdById = actor.userId,
                createdAt = now,
                updatedAt = now
            )
        )

        projectStatusHistoryRepository.save(
            ProjectStatusHistoryEntity(
                projectId = project.id,
                fromStatus = null,
                toStatus = ProjectStatus.PLANNED,
                changedById = actor.userId,
                reason = "Project created",
                createdAt = now
            )
        )

        val mainStage = stageRepository.saveAndFlush(
            StageEntity(
                projectId = project.id,
                title = validated.mainStageTitle,
                description = validated.mainStageDescription,
                toolsToBring = validated.toolsToBring.toMutableList(),
                status = StageStatus.PENDING,
                sortOrder = 1,
                updatedAt = now
            )
        )

        val usersById = userDisplayLookup.findByIds(listOf(project.supervisorId, project.createdById))
        return project.toDetailsResponse(
            stages = listOf(mainStage.toResponse(emptyList())),
            counters = ProjectCountersResponse(totalStages = 1, completedStages = 0, activeAssignmentsCount = 0),
            usersById = usersById
        )
    }

    @Transactional
    fun updateProject(
        actor: AuthenticatedUser,
        projectId: UUID,
        request: UpdateProjectRequest,
        ifMatch: String? = null
    ): ProjectDetailsResponse {
        val project = projectAccessGuard.requireEditableProjectForUpdate(actor, projectId)
        HttpPreconditions.assertIfMatch(ifMatch, HttpPreconditions.projectEtag(project.version))
        val supervisorChanged = request.supervisorId != null && request.supervisorId != project.supervisorId
        if (supervisorChanged && actor.role != UserRole.ADMIN) {
            throw ForbiddenException(
                message = "Only ADMIN can change project supervisor",
                code = ProjectErrorCodes.SUPERVISOR_CHANGE_FORBIDDEN
            )
        }

        val patch = parseAndValidateUpdate(project, request, supervisorChanged)
        val previousSupervisorId = project.supervisorId
        val changed = applyProjectPatch(project, patch, supervisorChanged)

        if (changed) {
            val now = clock.instant()
            project.updatedAt = now
            projectRepository.saveAndFlush(project)

            if (supervisorChanged) {
                projectStatusHistoryRepository.save(
                    ProjectStatusHistoryEntity(
                        projectId = project.id,
                        fromStatus = project.status,
                        toStatus = project.status,
                        changedById = actor.userId,
                        reason = "Supervisor changed from $previousSupervisorId to ${project.supervisorId}",
                        createdAt = now
                    )
                )
                setOf(previousSupervisorId, project.supervisorId)
                    .filter { it != actor.userId }
                    .forEach { recipientId ->
                        notificationPublisher.publish(
                            companyId = project.companyId,
                            recipientUserId = recipientId,
                            type = NotificationType.SUPERVISOR_CHANGED,
                            title = "Supervisor changed: ${project.title}",
                            body = "Project '${project.title}' has a newly assigned supervisor",
                            projectId = project.id,
                            createdAt = now
                        )
                    }
            }
        }

        return projectDetailsAssembler.buildDetailsResponse(project)
    }

    @Transactional
    fun updateStage(
        actor: AuthenticatedUser,
        projectId: UUID,
        stageId: UUID,
        request: UpdateStageRequest,
        ifMatch: String? = null
    ): StageResponse {
        val project = projectAccessGuard.requireEditableProjectForUpdate(actor, projectId)
        val stage = stageRepository.findByIdAndProjectIdForUpdate(stageId, projectId)
            ?: throw ResourceNotFoundException("Stage not found", ProjectErrorCodes.STAGE_NOT_FOUND)
        HttpPreconditions.assertIfMatch(
            ifMatch,
            HttpPreconditions.stageEtag(stage.version),
            HttpPreconditions.projectEtag(project.version)
        )

        val errors = mutableMapOf<String, String>()
        val newTitle = request.title?.let { InputValidation.validateRequiredText("title", it, "Stage title", errors) }
        val newDescription = request.description?.let {
            InputValidation.validateOptionalText("description", it, "Stage description", errors)
        }
        val newTools = request.toolsToBring?.let { validateTools(it, errors) }

        if (errors.isNotEmpty()) {
            throw ValidationException(errors)
        }

        var changed = false
        if (newTitle != null && newTitle != stage.title) {
            stage.title = newTitle
            changed = true
        }
        if (request.description != null && newDescription != stage.description) {
            stage.description = newDescription
            changed = true
        }
        if (newTools != null && newTools != stage.toolsToBring) {
            stage.toolsToBring.clear()
            stage.toolsToBring.addAll(newTools)
            changed = true
        }

        if (changed) {
            // Bump parent project's updatedAt/version so concurrent CLOSED transition fails with 409 Conflict
            val now = clock.instant()
            stage.updatedAt = now
            project.updatedAt = now
            projectRepository.saveAndFlush(project)
            stageRepository.saveAndFlush(stage)
        }

        val activeAssignments = stageAssignmentRepository.findAllByStageIdAndFinishedAtIsNullOrderByIdAsc(stage.id)
        val usersById = userDisplayLookup.findByIds(
            activeAssignments.flatMap { listOfNotNull(it.userId, it.assignedById) }
        )
        return stage.toResponse(activeAssignments, usersById)
    }

    private fun validateCreateRequest(companyId: UUID, request: CreateProjectRequest): ValidatedCreate {
        val errors = mutableMapOf<String, String>()
        val title = InputValidation.validateRequiredText("title", request.title, "Title", errors)
        val address = InputValidation.validateRequiredText("address", request.address, "Address", errors)
        val description = InputValidation.validateRequiredText("description", request.description, "Description", errors)
        validateDateRange(request.startDate, request.plannedEndDate, errors)
        validateSupervisor(companyId, request.supervisorId, errors)
        val sanitizedTools = validateTools(request.toolsToBring, errors)

        val mainStageTitle = request.mainStageTitle?.let {
            InputValidation.validateRequiredText("mainStageTitle", it, "Main stage title", errors)
        } ?: DEFAULT_MAIN_STAGE_TITLE
        val mainStageDescription = request.mainStageDescription?.let {
            InputValidation.validateOptionalText("mainStageDescription", it, "Main stage description", errors)
        }

        if (errors.isNotEmpty()) {
            throw ValidationException(errors)
        }

        return ValidatedCreate(
            title = checkNotNull(title),
            address = checkNotNull(address),
            description = checkNotNull(description),
            mainStageTitle = mainStageTitle,
            mainStageDescription = mainStageDescription,
            toolsToBring = sanitizedTools
        )
    }

    private fun parseAndValidateUpdate(
        project: ProjectEntity,
        request: UpdateProjectRequest,
        supervisorChanged: Boolean
    ): ValidatedUpdate {
        val errors = mutableMapOf<String, String>()
        val title = request.title?.let { InputValidation.validateRequiredText("title", it, "Title", errors) }
        val address = request.address?.let { InputValidation.validateRequiredText("address", it, "Address", errors) }
        val description = request.description?.let { InputValidation.validateRequiredText("description", it, "Description", errors) }

        if (request.startDate != null && request.clearStartDate) {
            errors["startDate"] = "Cannot set and clear startDate in the same request"
        }
        if (request.plannedEndDate != null && request.clearPlannedEndDate) {
            errors["plannedEndDate"] = "Cannot set and clear plannedEndDate in the same request"
        }

        val effectiveStartDate = when {
            request.clearStartDate -> null
            request.startDate != null -> request.startDate
            else -> project.startDate
        }
        val effectivePlannedEndDate = when {
            request.clearPlannedEndDate -> null
            request.plannedEndDate != null -> request.plannedEndDate
            else -> project.plannedEndDate
        }
        validateDateRange(effectiveStartDate, effectivePlannedEndDate, errors)

        if (supervisorChanged) {
            validateSupervisor(project.companyId, checkNotNull(request.supervisorId), errors)
        }

        if (errors.isNotEmpty()) {
            throw ValidationException(errors)
        }

        return ValidatedUpdate(
            title = title,
            address = address,
            description = description,
            effectiveStartDate = effectiveStartDate,
            effectivePlannedEndDate = effectivePlannedEndDate,
            supervisorId = request.supervisorId
        )
    }

    private fun applyProjectPatch(
        project: ProjectEntity,
        patch: ValidatedUpdate,
        supervisorChanged: Boolean
    ): Boolean {
        var changed = false
        if (patch.title != null && patch.title != project.title) {
            project.title = patch.title
            changed = true
        }
        if (patch.address != null && patch.address != project.address) {
            project.address = patch.address
            changed = true
        }
        if (patch.description != null && patch.description != project.description) {
            project.description = patch.description
            changed = true
        }
        if (patch.effectiveStartDate != project.startDate) {
            project.startDate = patch.effectiveStartDate
            changed = true
        }
        if (patch.effectivePlannedEndDate != project.plannedEndDate) {
            project.plannedEndDate = patch.effectivePlannedEndDate
            changed = true
        }
        if (supervisorChanged) {
            project.supervisorId = checkNotNull(patch.supervisorId)
            changed = true
        }
        return changed
    }

    private fun statusesForView(view: ProjectView): List<ProjectStatus> = when (view) {
        ProjectView.ALL, ProjectView.POOL -> emptyList()
        ProjectView.ACTIVE -> listOf(ProjectStatus.PLANNED, ProjectStatus.IN_PROGRESS, ProjectStatus.DELAYED)
        ProjectView.COMPLETED -> listOf(ProjectStatus.COMPLETED)
        ProjectView.CLOSED -> listOf(ProjectStatus.CLOSED)
    }

    private fun validateSupervisor(companyId: UUID, supervisorId: UUID, errors: MutableMap<String, String>) {
        val supervisor = userRepository.findByIdAndCompanyId(supervisorId, companyId)
        val valid = supervisor != null &&
            supervisor.isActive &&
            supervisor.role in ALLOWED_SUPERVISOR_ROLES
        if (!valid) {
            errors["supervisorId"] = "Supervisor must be an active user with SUPERVISOR or ADMIN role"
        }
    }

    private fun validateDateRange(startDate: LocalDate?, plannedEndDate: LocalDate?, errors: MutableMap<String, String>) {
        if (startDate != null && plannedEndDate != null && plannedEndDate.isBefore(startDate)) {
            errors["plannedEndDate"] = "Planned end date must not be before start date"
        }
    }

    private fun validateTools(tools: List<String>, errors: MutableMap<String, String>): List<String> {
        val sanitized = mutableListOf<String>()
        tools.forEachIndexed { index, raw ->
            val clean = InputValidation.validateRequiredText("toolsToBring[$index]", raw, "Tool name", errors)
                ?: return@forEachIndexed
            if (clean.length > MAX_TOOL_NAME_LENGTH) {
                errors["toolsToBring[$index]"] = "Tool name must not exceed $MAX_TOOL_NAME_LENGTH characters"
                return@forEachIndexed
            }
            sanitized.add(clean)
        }
        return sanitized
    }

    private data class ValidatedCreate(
        val title: String,
        val address: String,
        val description: String,
        val mainStageTitle: String,
        val mainStageDescription: String?,
        val toolsToBring: List<String>
    )

    private data class ValidatedUpdate(
        val title: String?,
        val address: String?,
        val description: String?,
        val effectiveStartDate: LocalDate?,
        val effectivePlannedEndDate: LocalDate?,
        val supervisorId: UUID?
    )

    companion object {
        private const val DEFAULT_MAIN_STAGE_TITLE = "Main stage"
        private const val MAX_TOOL_NAME_LENGTH = 200
        private val ALLOWED_SUPERVISOR_ROLES = setOf(UserRole.ADMIN, UserRole.SUPERVISOR)
        private val DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "createdAt")
        private val ALLOWED_SORT_FIELDS = setOf("createdAt", "updatedAt", "title", "plannedEndDate", "startDate", "status")
    }
}

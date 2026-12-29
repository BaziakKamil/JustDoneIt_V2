/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.viewmodel

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone
import pl.kamilbaziak.justdoneit.data.NotificationsRepository
import pl.kamilbaziak.justdoneit.data.ProjectsRepository
import pl.kamilbaziak.justdoneit.data.UsersRepository
import pl.kamilbaziak.justdoneit.domain.NotificationsStateHolder
import pl.kamilbaziak.justdoneit.domain.ProjectsListStateHolder
import pl.kamilbaziak.justdoneit.domain.TeamStateHolder
import pl.kamilbaziak.justdoneit.model.AssignmentSource
import pl.kamilbaziak.justdoneit.model.ChangeProjectStatusRequest
import pl.kamilbaziak.justdoneit.model.CreateProjectRequest
import pl.kamilbaziak.justdoneit.model.CreateUserRequest
import pl.kamilbaziak.justdoneit.model.CreateUserResponse
import pl.kamilbaziak.justdoneit.model.NotificationItem
import pl.kamilbaziak.justdoneit.model.NotificationListResponse
import pl.kamilbaziak.justdoneit.model.NotificationType
import pl.kamilbaziak.justdoneit.model.PageResponse
import pl.kamilbaziak.justdoneit.model.ProjectCounters
import pl.kamilbaziak.justdoneit.model.ProjectDetails
import pl.kamilbaziak.justdoneit.model.ProjectStatus
import pl.kamilbaziak.justdoneit.model.ProjectSummary
import pl.kamilbaziak.justdoneit.model.ProjectView
import pl.kamilbaziak.justdoneit.model.ResetPasswordResponse
import pl.kamilbaziak.justdoneit.model.StageAssignment
import pl.kamilbaziak.justdoneit.model.StageDetails
import pl.kamilbaziak.justdoneit.model.StageStatus
import pl.kamilbaziak.justdoneit.model.UpdateProjectRequest
import pl.kamilbaziak.justdoneit.model.UpdateStageRequest
import pl.kamilbaziak.justdoneit.model.UpdateUserRequest
import pl.kamilbaziak.justdoneit.model.UserProfile
import pl.kamilbaziak.justdoneit.model.UserRole
import pl.kamilbaziak.justdoneit.network.ApiError
import pl.kamilbaziak.justdoneit.network.ApiErrorCodes
import pl.kamilbaziak.justdoneit.network.ApiResult
import justdoneit.shared.generated.resources.Res
import justdoneit.shared.generated.resources.error_stage_already_claimed
import justdoneit.shared.generated.resources.error_username_already_exists
import kotlin.test.assertIs
import pl.kamilbaziak.justdoneit.ui.common.UiText
import pl.kamilbaziak.justdoneit.ui.common.compareIsoDates
import pl.kamilbaziak.justdoneit.ui.common.formatIsoDateToPolish
import pl.kamilbaziak.justdoneit.ui.common.formatIsoTimestampToPolish
import pl.kamilbaziak.justdoneit.ui.common.isValidIsoDate
import pl.kamilbaziak.justdoneit.ui.common.toUiText
import pl.kamilbaziak.justdoneit.ui.platform.SnackbarTone

private class StubProjectsRepo : ProjectsRepository {
    var listResult: ApiResult<PageResponse<ProjectSummary>> = ApiResult.Success(
        PageResponse(emptyList(), 0, 20, 0, 0)
    )
    var lastView: ProjectView? = null
    var lastSearch: String? = null
    var claimResult: ApiResult<StageAssignment>? = null
    var createResult: ApiResult<ProjectDetails>? = null
    var lastCreatedRequest: CreateProjectRequest? = null

    override suspend fun listProjects(
        view: ProjectView,
        assignedToMe: Boolean?,
        supervisorId: String?,
        search: String?,
        page: Int,
        size: Int,
        sort: String?
    ): ApiResult<PageResponse<ProjectSummary>> {
        lastView = view
        lastSearch = search
        return listResult
    }

    override suspend fun createProject(request: CreateProjectRequest): ApiResult<ProjectDetails> {
        lastCreatedRequest = request
        return createResult ?: error("createResult not configured")
    }

    override suspend fun getProjectDetails(projectId: String): ApiResult<ProjectDetails> = error("unused")
    override suspend fun updateProject(projectId: String, request: UpdateProjectRequest): ApiResult<ProjectDetails> = error("unused")
    override suspend fun changeProjectStatus(projectId: String, request: ChangeProjectStatusRequest): ApiResult<ProjectDetails> = error("unused")
    override suspend fun closeProject(projectId: String, closureReason: String): ApiResult<ProjectDetails> = error("unused")
    override suspend fun updateStage(projectId: String, stageId: String, request: UpdateStageRequest): ApiResult<StageDetails> = error("unused")
    override suspend fun claimStage(projectId: String, stageId: String): ApiResult<StageAssignment> =
        claimResult ?: error("claimResult not configured")
    override suspend fun assignUsers(projectId: String, stageId: String, userIds: List<String>): ApiResult<List<StageAssignment>> = error("unused")
    override suspend fun unassignUser(projectId: String, stageId: String, userId: String): ApiResult<Unit> = error("unused")
    override suspend fun startStage(projectId: String, stageId: String): ApiResult<StageDetails> = error("unused")
    override suspend fun completeStage(projectId: String, stageId: String, completionSummary: String?): ApiResult<StageDetails> = error("unused")
}

private class StubNotificationsRepo : NotificationsRepository {
    var listResult: ApiResult<NotificationListResponse> = ApiResult.Success(
        NotificationListResponse(emptyList(), 0L, 0, 20, 0L, 0)
    )
    var markReadResult: ApiResult<NotificationItem>? = null
    var markAllResult: ApiResult<Unit> = ApiResult.Success(Unit)

    override suspend fun listNotifications(
        unreadOnly: Boolean?,
        page: Int,
        size: Int,
        sort: String?
    ): ApiResult<NotificationListResponse> = listResult

    override suspend fun markAsRead(notificationId: String): ApiResult<NotificationItem> =
        markReadResult ?: error("markReadResult not configured")

    override suspend fun markAllAsRead(): ApiResult<Unit> = markAllResult
}

private class StubUsersRepo : UsersRepository {
    var listResult: ApiResult<PageResponse<UserProfile>> = ApiResult.Success(
        PageResponse(emptyList(), 0, 20, 0, 0)
    )
    var createResult: ApiResult<CreateUserResponse>? = null
    var updateResult: ApiResult<UserProfile>? = null
    var lastUpdateRequest: UpdateUserRequest? = null
    var resetResult: ApiResult<ResetPasswordResponse>? = null

    override suspend fun listUsers(
        isActive: Boolean?,
        role: UserRole?,
        search: String?,
        page: Int,
        size: Int,
        sort: String?
    ): ApiResult<PageResponse<UserProfile>> = listResult

    override suspend fun getUserById(userId: String): ApiResult<UserProfile> = error("unused")
    override suspend fun createUser(request: CreateUserRequest): ApiResult<CreateUserResponse> =
        createResult ?: error("createResult not configured")
    override suspend fun updateUser(userId: String, request: UpdateUserRequest): ApiResult<UserProfile> {
        lastUpdateRequest = request
        return updateResult ?: error("updateResult not configured")
    }
    override suspend fun resetPassword(userId: String): ApiResult<ResetPasswordResponse> =
        resetResult ?: error("resetResult not configured")
}

@OptIn(ExperimentalCoroutinesApi::class)
class And02ViewModelsTest {

    private val testDispatcher = StandardTestDispatcher()

    private val admin = UserProfile(
        id = "u-admin",
        username = "k.baziak",
        fullName = "Kamil Baziak",
        email = "kamil@justdoneit.pl",
        specialization = "Właściciel",
        role = UserRole.ADMIN,
        mustChangePassword = false,
        isActive = true
    )

    private val supervisor = UserProfile(
        id = "u-sup",
        username = "m.kowalski",
        fullName = "Marek Kowalski",
        specialization = "Brygadzista",
        role = UserRole.SUPERVISOR,
        mustChangePassword = false,
        isActive = true
    )

    private val worker = UserProfile(
        id = "u-worker",
        username = "t.nowak",
        fullName = "Tomasz Nowak",
        email = "t.nowak@justdoneit.pl",
        phone = "+48600111222",
        specialization = "Glazurnik",
        role = UserRole.WORKER,
        mustChangePassword = false,
        isActive = true
    )

    private val poolProject = ProjectSummary(
        id = "p-pool",
        title = "Remont łazienki",
        address = "ul. Mokotowska 12",
        status = ProjectStatus.PLANNED,
        startDate = "2026-12-28",
        plannedEndDate = "2027-01-15",
        supervisorId = supervisor.id,
        supervisorFullName = supervisor.fullName,
        mainStageId = "s-pool",
        activeAssignmentsCount = 0,
        openMaterialRequestsCount = 0,
        createdAt = "2026-12-20T10:00:00Z",
        updatedAt = "2026-12-20T10:00:00Z"
    )

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun projectsListAndPoolViewModelsHandleClaim409AndCreateProjectValidation() = runTest(testDispatcher) {
        val projectsRepo = StubProjectsRepo().apply {
            listResult = ApiResult.Success(PageResponse(listOf(poolProject), 0, 20, 1, 1))
        }
        val usersRepo = StubUsersRepo().apply {
            listResult = ApiResult.Success(PageResponse(listOf(admin, supervisor), 0, 100, 2, 1))
        }
        val teamHolder = TeamStateHolder(usersRepo, currentUserProvider = { admin })
        val listHolder = ProjectsListStateHolder(projectsRepo, currentUserProvider = { supervisor })
        val projectsVm = ProjectsListViewModel(listHolder, teamHolder, currentUserProvider = { supervisor })
        advanceUntilIdle()

        assertEquals(ProjectView.ACTIVE, projectsRepo.lastView)

        // Supervisor create sheet locks supervisorId to self
        projectsVm.openCreateSheet()
        assertTrue(projectsVm.createFormState.value.isSupervisorLocked)
        assertEquals(supervisor.id, projectsVm.createFormState.value.selectedSupervisorId)

        // Invalid date range shows validation error without network call
        projectsVm.onCreateTitleChanged("Łazienka")
        projectsVm.onCreateAddressChanged("ul. Polna 1")
        projectsVm.onCreateDescriptionChanged("Płytki")
        projectsVm.onCreateStartDateChanged("2027-02-10")
        projectsVm.onCreatePlannedEndDateChanged("2027-02-01")
        projectsVm.submitCreateProject()
        assertNotNull(projectsVm.createFormState.value.validationError)

        // Valid submit succeeds and closes sheet
        projectsVm.onCreatePlannedEndDateChanged("2027-02-20")
        projectsVm.onCreateToolsInputChanged("poziomica, mieszadło")
        projectsRepo.createResult = ApiResult.Success(
            ProjectDetails(
                id = "p-new",
                title = "Łazienka",
                address = "ul. Polna 1",
                description = "Płytki",
                status = ProjectStatus.PLANNED,
                supervisorId = supervisor.id,
                createdById = supervisor.id,
                createdAt = "2026-12-28T10:00:00Z",
                updatedAt = "2026-12-28T10:00:00Z",
                stages = listOf(StageDetails("s-new", "p-new", "Etap główny", status = StageStatus.PENDING, sortOrder = 1)),
                counters = ProjectCounters(1, 0, 0)
            )
        )
        projectsVm.submitCreateProject()
        advanceUntilIdle()
        assertFalse(projectsVm.createFormState.value.isVisible)
        assertEquals(listOf("poziomica", "mieszadło"), projectsRepo.lastCreatedRequest?.toolsToBring)

        // PoolViewModel handles 409 STAGE_ALREADY_CLAIMED with Polish error snackbar
        val poolHolder = ProjectsListStateHolder(projectsRepo, currentUserProvider = { worker })
        val poolVm = PoolViewModel(poolHolder)
        advanceUntilIdle()
        assertEquals(ProjectView.POOL, projectsRepo.lastView)

        val snackbars = mutableListOf<UiSnackbarEvent>()
        var poolRefreshSignals = 0
        val collectJob = launch { poolVm.snackbarEvents.collect { snackbars.add(it) } }
        val refreshJob = launch { poolVm.projectClaimedEvents.collect { poolRefreshSignals += 1 } }
        projectsRepo.claimResult = ApiResult.Failure(
            ApiError.Http(409, ApiErrorCodes.STAGE_ALREADY_CLAIMED, "Conflict", "Already claimed")
        )
        poolVm.claimProject(poolProject)
        advanceUntilIdle()
        assertEquals(SnackbarTone.ERROR, snackbars.single().tone)
        assertEquals(
            Res.string.error_stage_already_claimed,
            assertIs<UiText.StringResourceText>(snackbars.single().message).resource
        )
        assertEquals(1, poolRefreshSignals)

        // Successful claim emits SUCCESS snackbar and sibling refresh event
        projectsRepo.claimResult = ApiResult.Success(
            StageAssignment("a-1", "s-pool", worker.id, assignmentSource = AssignmentSource.SELF_CLAIMED)
        )
        poolVm.claimProject(poolProject)
        advanceUntilIdle()
        assertEquals(SnackbarTone.SUCCESS, snackbars.last().tone)
        assertEquals(2, poolRefreshSignals)
        collectJob.cancel()
        refreshJob.cancel()
    }

    @Test
    fun notificationsViewModelLoadsUnreadAndMarksRead() = runTest(testDispatcher) {
        val item = NotificationItem(
            id = "n-1",
            type = NotificationType.MATERIAL_REQUEST_CREATED,
            title = "Brak kleju",
            body = "2 worki",
            projectId = "p-1",
            isRead = false,
            createdAt = "2026-12-28T09:15:00Z"
        )
        val repo = StubNotificationsRepo().apply {
            listResult = ApiResult.Success(
                NotificationListResponse(listOf(item), unreadCount = 1L, page = 0, size = 20, totalElements = 1L, totalPages = 1)
            )
            markReadResult = ApiResult.Success(item.copy(isRead = true, readAt = "2026-12-28T09:20:00Z"))
        }
        val vm = NotificationsViewModel(NotificationsStateHolder(repo))
        advanceUntilIdle()
        assertEquals(1L, vm.uiState.value.unreadCount)

        vm.markAsRead("n-1")
        advanceUntilIdle()
        assertEquals(0L, vm.uiState.value.unreadCount)
        assertTrue(vm.uiState.value.items.single().isRead)
    }

    @Test
    fun teamViewModelRedactsSecretsEnforcesSelfGuardsAndShowsTempPasswordDialog() = runTest(testDispatcher) {
        val usersRepo = StubUsersRepo().apply {
            listResult = ApiResult.Success(PageResponse(listOf(admin, worker), 0, 20, 2, 1))
        }
        val holder = TeamStateHolder(usersRepo, currentUserProvider = { admin })
        val vm = TeamViewModel(holder)
        advanceUntilIdle()

        // Create user validation + temp password dialog redaction
        vm.openCreateUserSheet()
        vm.onCreateUsernameChanged("Bad Login!")
        vm.onCreateFullNameChanged("Jan Test")
        vm.onCreateSpecializationChanged("Hydraulik")
        vm.submitCreateUser()
        assertNotNull(vm.createFormState.value.validationError)
        assertFalse(vm.createFormState.value.toString().contains("Jan Test"))

        vm.onCreateUsernameChanged("j.test")
        vm.onCreateEmailChanged("jan@test.pl")
        usersRepo.createResult = ApiResult.Success(
            CreateUserResponse(worker.copy(id = "u-new", username = "j.test"), temporaryPassword = "SecretTempPassword99!")
        )
        vm.submitCreateUser()
        advanceUntilIdle()

        val dialog = vm.tempPasswordDialog.value
        assertNotNull(dialog)
        assertFalse(dialog.toString().contains("SecretTempPassword99!"))
        assertFalse(dialog.toString().contains("j.test"))
        vm.dismissTempPasswordDialog()
        assertNull(vm.tempPasswordDialog.value)

        // Edit self blocks role/isActive change in request
        vm.openEditUserSheet(admin)
        assertTrue(vm.editFormState.value.isSelf)
        vm.onEditRoleSelected(UserRole.WORKER)
        vm.onEditActiveChanged(false)
        assertEquals(UserRole.ADMIN, vm.editFormState.value.role)
        assertTrue(vm.editFormState.value.isActive)

        // Edit other user clearing email sets clearEmail = true
        vm.openEditUserSheet(worker)
        vm.onEditEmailChanged("")
        usersRepo.updateResult = ApiResult.Success(worker.copy(email = null))
        vm.submitEditUser()
        advanceUntilIdle()
        assertTrue(usersRepo.lastUpdateRequest?.clearEmail == true)
        assertNull(usersRepo.lastUpdateRequest?.email)

        // Reset password flow
        vm.requestPasswordReset(worker)
        assertEquals(worker.id, vm.pendingResetUser.value?.id)
        usersRepo.resetResult = ApiResult.Success(ResetPasswordResponse(worker.id, "ResetTempPass42!"))
        vm.confirmPasswordReset()
        advanceUntilIdle()
        assertEquals("ResetTempPass42!", vm.tempPasswordDialog.value?.temporaryPassword)

        // Toggle own account is rejected with ERROR snackbar (non-null asserted)
        val receivedEvents = mutableListOf<UiSnackbarEvent>()
        val eventJob = launch { vm.snackbarEvents.collect { receivedEvents.add(it) } }
        runCurrent()
        vm.toggleUserActive(admin)
        advanceUntilIdle()
        assertEquals(1, receivedEvents.size)
        assertEquals(SnackbarTone.ERROR, receivedEvents.single().tone)

        // Reset password on inactive account is rejected with ERROR snackbar
        vm.requestPasswordReset(worker.copy(isActive = false))
        advanceUntilIdle()
        assertNull(vm.pendingResetUser.value)
        assertEquals(2, receivedEvents.size)
        assertEquals(SnackbarTone.ERROR, receivedEvents.last().tone)
        eventJob.cancel()
    }

    @Test
    fun adminCreateProjectSheetGuardsDoubleTapAndHiddenFailureAndBlocksWorkers() = runTest(testDispatcher) {
        val projectsRepo = StubProjectsRepo().apply {
            listResult = ApiResult.Success(PageResponse(listOf(poolProject), 0, 20, 1, 1))
        }
        val usersRepo = StubUsersRepo().apply {
            listResult = ApiResult.Failure(ApiError.Network("offline"))
        }
        val adminTeamHolder = TeamStateHolder(usersRepo, currentUserProvider = { admin })
        val adminProjectsHolder = ProjectsListStateHolder(projectsRepo, currentUserProvider = { admin })
        val adminVm = ProjectsListViewModel(adminProjectsHolder, adminTeamHolder, currentUserProvider = { admin })
        advanceUntilIdle()

        // Dismissing before supervisor fetch fails must not leak submitError into hidden form state
        adminVm.openCreateSheet()
        adminVm.onCreateTitleChanged("Draft")
        adminVm.openCreateSheet() // Double-tap must not wipe draft
        assertEquals("Draft", adminVm.createFormState.value.title)
        adminVm.dismissCreateSheet()
        advanceUntilIdle()
        assertFalse(adminVm.createFormState.value.isVisible)
        assertNull(adminVm.createFormState.value.submitError)

        // Worker cannot open create project sheet
        val workerHolder = ProjectsListStateHolder(projectsRepo, currentUserProvider = { worker })
        val workerVm = ProjectsListViewModel(workerHolder, adminTeamHolder, currentUserProvider = { worker })
        advanceUntilIdle()
        workerVm.openCreateSheet()
        assertFalse(workerVm.createFormState.value.isVisible)
    }

    @Test
    fun teamViewModelEnforcesSupervisorGuardsClearPhoneNullTempPasswordAndDoubleTap() = runTest(testDispatcher) {
        val usersRepo = StubUsersRepo().apply {
            listResult = ApiResult.Success(PageResponse(listOf(admin, supervisor, worker), 0, 20, 3, 1))
        }
        val supHolder = TeamStateHolder(usersRepo, currentUserProvider = { supervisor })
        val supVm = TeamViewModel(supHolder)
        advanceUntilIdle()
        supVm.openCreateUserSheet()
        assertFalse(supVm.createFormState.value.isVisible)
        supVm.openEditUserSheet(worker)
        assertFalse(supVm.editFormState.value.isVisible)
        supVm.requestPasswordReset(worker)
        assertNull(supVm.pendingResetUser.value)

        val adminHolder = TeamStateHolder(usersRepo, currentUserProvider = { admin })
        val adminVm = TeamViewModel(adminHolder)
        advanceUntilIdle()
        val snackbars = mutableListOf<UiSnackbarEvent>()
        val collectJob = launch { adminVm.snackbarEvents.collect { snackbars += it } }
        runCurrent()

        adminVm.openCreateUserSheet()
        adminVm.onCreateUsernameChanged("p.nowy")
        adminVm.onCreateFullNameChanged("Piotr Nowy")
        adminVm.onCreateSpecializationChanged("Malarz")
        adminVm.openCreateUserSheet() // Double-tap must keep existing form state
        assertEquals("p.nowy", adminVm.createFormState.value.username)

        // Null temporaryPassword falls back to success snackbar instead of temp password dialog
        usersRepo.createResult = ApiResult.Success(
            CreateUserResponse(worker.copy(id = "u-new2", username = "p.nowy"), temporaryPassword = null)
        )
        adminVm.submitCreateUser()
        advanceUntilIdle()
        assertNull(adminVm.tempPasswordDialog.value)
        assertEquals(SnackbarTone.SUCCESS, snackbars.last().tone)

        // Clearing phone sets clearPhone = true
        adminVm.openEditUserSheet(worker)
        adminVm.onEditPhoneChanged("")
        usersRepo.updateResult = ApiResult.Success(worker.copy(phone = null))
        adminVm.submitEditUser()
        advanceUntilIdle()
        assertTrue(usersRepo.lastUpdateRequest?.clearPhone == true)
        assertNull(usersRepo.lastUpdateRequest?.phone)

        // Toggle active success emits SUCCESS snackbar
        usersRepo.updateResult = ApiResult.Success(worker.copy(isActive = false))
        adminVm.toggleUserActive(worker)
        advanceUntilIdle()
        assertEquals(SnackbarTone.SUCCESS, snackbars.last().tone)
        collectJob.cancel()
    }

    @Test
    fun notificationsViewModelHandlesUnreadFilterMarkAllSuccessAndFailure() = runTest(testDispatcher) {
        val repo = StubNotificationsRepo()
        val vm = NotificationsViewModel(NotificationsStateHolder(repo))
        advanceUntilIdle()
        val snackbars = mutableListOf<UiSnackbarEvent>()
        val collectJob = launch { vm.snackbarEvents.collect { snackbars += it } }
        runCurrent()

        vm.setUnreadOnly(true)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.unreadOnly)

        repo.markAllResult = ApiResult.Success(Unit)
        vm.markAllAsRead()
        advanceUntilIdle()
        assertEquals(SnackbarTone.SUCCESS, snackbars.last().tone)

        repo.markAllResult = ApiResult.Failure(ApiError.Network("offline"))
        vm.markAllAsRead()
        advanceUntilIdle()
        assertEquals(SnackbarTone.ERROR, snackbars.last().tone)
        collectJob.cancel()
    }

    @Test
    fun formattersAndErrorMapperCoverAnd02Cases() {
        assertEquals("28.12.2026", formatIsoDateToPolish("2026-12-28"))
        assertEquals("28.12.2026, 09:15", formatIsoTimestampToPolish("2026-12-28T09:15:00Z", TimeZone.UTC))
        assertTrue(isValidIsoDate("2026-12-28"))
        assertFalse(isValidIsoDate("28-12-2026"))
        assertEquals(-1, compareIsoDates("2026-12-01", "2026-12-28")?.compareTo(0))

        val claimedError = ApiError.Http(409, ApiErrorCodes.STAGE_ALREADY_CLAIMED, "Conflict", null)
        assertEquals(
            Res.string.error_stage_already_claimed,
            assertIs<UiText.StringResourceText>(claimedError.toUiText()).resource
        )
        val dupUsername = ApiError.Http(409, ApiErrorCodes.USERNAME_ALREADY_EXISTS, "Conflict", null)
        assertEquals(
            Res.string.error_username_already_exists,
            assertIs<UiText.StringResourceText>(dupUsername.toUiText()).resource
        )
    }
}

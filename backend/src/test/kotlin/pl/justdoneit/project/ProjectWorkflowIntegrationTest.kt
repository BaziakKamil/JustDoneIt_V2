package pl.justdoneit.project

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import pl.justdoneit.IntegrationTestBase
import pl.justdoneit.company.CompanyEntity
import pl.justdoneit.auth.AuthTokenResponse
import pl.justdoneit.auth.LoginRateLimiter
import pl.justdoneit.auth.LoginRequest
import pl.justdoneit.auth.UserAuthStateCache
import pl.justdoneit.project.stage.AssignmentSource
import pl.justdoneit.project.stage.StageAssignmentEntity
import pl.justdoneit.project.stage.StageAssignmentRepository
import pl.justdoneit.project.stage.StageEntity
import pl.justdoneit.project.stage.StageRepository
import pl.justdoneit.project.stage.StageStatus
import pl.justdoneit.shared.UserRole
import pl.justdoneit.user.UpdateUserRequest
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserRepository
import tools.jackson.databind.ObjectMapper
import java.time.Clock
import java.util.UUID

class ProjectWorkflowIntegrationTest : IntegrationTestBase() {

    companion object {
        private const val PASSWORD = "StrongPassword123!"
    }

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var userRepository: UserRepository

    @Autowired
    private lateinit var projectRepository: ProjectRepository

    @Autowired
    private lateinit var projectStatusHistoryRepository: ProjectStatusHistoryRepository

    @Autowired
    private lateinit var stageRepository: StageRepository

    @Autowired
    private lateinit var stageAssignmentRepository: StageAssignmentRepository

    @Autowired
    private lateinit var passwordEncoder: PasswordEncoder

    @Autowired
    private lateinit var loginRateLimiter: LoginRateLimiter

    @Autowired
    private lateinit var userAuthStateCache: UserAuthStateCache

    @Autowired
    private lateinit var clock: Clock

    private lateinit var admin: UserEntity
    private lateinit var supervisorA: UserEntity
    private lateinit var supervisorB: UserEntity
    private lateinit var workerA: UserEntity
    private lateinit var workerB: UserEntity

    private lateinit var testCompany: CompanyEntity

    @BeforeEach
    fun setUp() {
        loginRateLimiter.clear()
        userAuthStateCache.evictAll()
        resetDatabase()
        testCompany = ensureTestCompany()

        val encoded = checkNotNull(passwordEncoder.encode(PASSWORD))
        val now = clock.instant()

        admin = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "admin_pw", fullName = "Szef", phone = "+48500300001", specialization = "admin", role = UserRole.ADMIN, passwordHash = encoded, createdAt = now)
        )
        supervisorA = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "sup_a_pw", fullName = "Brygadzista A", phone = "+48500300002", specialization = "brygadzista", role = UserRole.SUPERVISOR, passwordHash = encoded, createdAt = now)
        )
        supervisorB = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "sup_b_pw", fullName = "Brygadzista B", phone = "+48500300003", specialization = "brygadzista", role = UserRole.SUPERVISOR, passwordHash = encoded, createdAt = now)
        )
        workerA = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "worker_a_pw", fullName = "Pracownik A", phone = "+48500300004", specialization = "glazurnik", role = UserRole.WORKER, passwordHash = encoded, createdAt = now)
        )
        workerB = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "worker_b_pw", fullName = "Pracownik B", phone = "+48500300005", specialization = "hydraulik", role = UserRole.WORKER, passwordHash = encoded, createdAt = now)
        )
    }

    @Test
    fun `startStage moves PLANNED project and PENDING stage to IN_PROGRESS, sets timestamps, and is idempotent`() {
        val (project, stage) = saveProjectWithMainStage("Bathroom Remodel", supervisorA.id, ProjectStatus.PLANNED)
        assignWorker(stage.id, workerA.id)

        val workerAToken = login(workerA.username)
        val workerBToken = login(workerB.username)

        // Unassigned worker on private project -> 404 (BOLA)
        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/start") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerBToken")
        }.andExpect { status { isNotFound() } }

        // Assigned worker starts stage -> stage IN_PROGRESS, project IN_PROGRESS, history recorded
        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/start") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.status") { value(StageStatus.IN_PROGRESS.name) }
            jsonPath("$.startedAt") { isNotEmpty() }
            jsonPath("$.assignments[0].startedAt") { isNotEmpty() }
        }

        val updatedProject = projectRepository.findById(project.id).orElseThrow()
        assertEquals(ProjectStatus.IN_PROGRESS, updatedProject.status)
        val history = projectStatusHistoryRepository.findAllByProjectIdOrderByCreatedAtDesc(project.id)
        assertEquals(1, history.size)
        assertEquals(ProjectStatus.PLANNED, history[0].fromStatus)
        assertEquals(ProjectStatus.IN_PROGRESS, history[0].toStatus)
        assertEquals(workerA.id, history[0].changedById)

        // Idempotent retry by assigned worker -> 200 OK, no duplicate status history
        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/start") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.status") { value(StageStatus.IN_PROGRESS.name) }
        }
        assertEquals(1, projectStatusHistoryRepository.findAllByProjectIdOrderByCreatedAtDesc(project.id).size)
    }

    @Test
    fun `startStage enforces RBAC on POOL, preserves DELAYED project status, and blocks COMPLETED and IDOR`() {
        val (poolProject, poolStage) = saveProjectWithMainStage("Pool Job", supervisorA.id, ProjectStatus.PLANNED)
        val (delayedProject, delayedStage) = saveProjectWithMainStage("Delayed Job", supervisorA.id, ProjectStatus.DELAYED)
        val (completedProject, completedStage) = saveProjectWithMainStage("Done Job", supervisorA.id, ProjectStatus.COMPLETED)

        val workerAToken = login(workerA.username)
        val supervisorAToken = login(supervisorA.username)
        val adminToken = login(admin.username)

        // Unassigned worker on POOL project -> 403
        mockMvc.post("/api/v1/projects/${poolProject.id}/stages/${poolStage.id}/start") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect { status { isForbidden() } }

        // Project supervisor can start stage on DELAYED project; project stays DELAYED
        mockMvc.post("/api/v1/projects/${delayedProject.id}/stages/${delayedStage.id}/start") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.status") { value(StageStatus.IN_PROGRESS.name) }
        }
        assertEquals(ProjectStatus.DELAYED, projectRepository.findById(delayedProject.id).orElseThrow().status)

        // Completed stage -> 409 STAGE_ALREADY_COMPLETED
        mockMvc.post("/api/v1/projects/${completedProject.id}/stages/${completedStage.id}/start") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.STAGE_ALREADY_COMPLETED) }
        }

        // Cross-project stage IDOR -> 404 STAGE_NOT_FOUND
        mockMvc.post("/api/v1/projects/${poolProject.id}/stages/${delayedStage.id}/start") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value(ProjectErrorCodes.STAGE_NOT_FOUND) }
        }
    }

    @Test
    fun `completeStage requires IN_PROGRESS and transitions project to COMPLETED only when all stages complete`() {
        val (project, stage1) = saveProjectWithMainStage("Two-Stage Kitchen", supervisorA.id, ProjectStatus.PLANNED)
        val stage2 = stageRepository.save(
            StageEntity(projectId = project.id, title = "Painting", status = StageStatus.PENDING, sortOrder = 2)
        )
        assignWorker(stage1.id, workerA.id)
        assignWorker(stage2.id, workerA.id)

        val workerAToken = login(workerA.username)

        // Completing PENDING stage -> 409 INVALID_STAGE_TRANSITION
        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage1.id}/complete") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(CompleteStageRequest("Too early"))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.INVALID_STAGE_TRANSITION) }
        }

        // Start & complete stage1 -> project moves to IN_PROGRESS, NOT yet COMPLETED
        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage1.id}/start") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect { status { isOk() } }

        // Null byte in completionSummary -> 400 VALIDATION_ERROR
        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage1.id}/complete") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(CompleteStageRequest("Bad\u0000summary"))
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.fieldErrors.completionSummary") { isNotEmpty() }
        }

        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage1.id}/complete") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(CompleteStageRequest("  Tiles laid  "))
        }.andExpect {
            status { isOk() }
            jsonPath("$.status") { value(StageStatus.COMPLETED.name) }
            jsonPath("$.completedAt") { isNotEmpty() }
            jsonPath("$.completionSummary") { value("Tiles laid") }
        }
        assertEquals(ProjectStatus.IN_PROGRESS, projectRepository.findById(project.id).orElseThrow().status)

        // Repeating complete on COMPLETED stage -> 409 STAGE_ALREADY_COMPLETED
        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage1.id}/complete") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.STAGE_ALREADY_COMPLETED) }
        }

        // Unassigned worker cannot complete stage: 403 on POOL, 404 on private; cross-project stage IDOR -> 404
        val (poolProject, poolStage) = saveProjectWithMainStage("Pool Complete", supervisorA.id, ProjectStatus.IN_PROGRESS)
        mockMvc.post("/api/v1/projects/${poolProject.id}/stages/${poolStage.id}/complete") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect { status { isForbidden() } }

        val workerBToken = login(workerB.username)
        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage1.id}/complete") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerBToken")
        }.andExpect { status { isNotFound() } }

        mockMvc.post("/api/v1/projects/${project.id}/stages/${poolStage.id}/complete") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value(ProjectErrorCodes.STAGE_NOT_FOUND) }
        }

        // Start & complete stage2 (with empty body) -> all stages completed -> project COMPLETED
        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage2.id}/start") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect { status { isOk() } }

        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage2.id}/complete") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.status") { value(StageStatus.COMPLETED.name) }
        }

        assertEquals(ProjectStatus.COMPLETED, projectRepository.findById(project.id).orElseThrow().status)
        val history = projectStatusHistoryRepository.findAllByProjectIdOrderByCreatedAtDesc(project.id)
        assertEquals(2, history.size)
        assertEquals(ProjectStatus.IN_PROGRESS, history[0].fromStatus)
        assertEquals(ProjectStatus.COMPLETED, history[0].toStatus)
    }

    @Test
    fun `changeProjectStatus handles DELAYED, COMPLETED reopen (single & multi-stage), invalid transitions, and RBAC`() {
        val (singleProject, singleStage) = saveProjectWithMainStage("Single Stage", supervisorA.id, ProjectStatus.IN_PROGRESS)
        val (multiProject, multiStage1) = saveProjectWithMainStage("Multi Stage", supervisorA.id, ProjectStatus.COMPLETED)
        val multiStage2 = stageRepository.save(
            StageEntity(
                projectId = multiProject.id,
                title = "Stage 2",
                status = StageStatus.COMPLETED,
                completedAt = clock.instant(),
                sortOrder = 2
            )
        )
        assignWorker(singleStage.id, workerA.id)

        val supervisorAToken = login(supervisorA.username)
        val supervisorBToken = login(supervisorB.username)
        val workerAToken = login(workerA.username)

        // WORKER cannot change project status -> 403; unassigned SUPERVISOR B gets 404 on private project
        mockMvc.patch("/api/v1/projects/${singleProject.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(ChangeProjectStatusRequest(status = ProjectStatus.DELAYED))
        }.andExpect { status { isForbidden() } }

        mockMvc.patch("/api/v1/projects/${singleProject.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorBToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(ChangeProjectStatusRequest(status = ProjectStatus.DELAYED))
        }.andExpect { status { isNotFound() } }

        // Start single stage first so singleProject is genuinely IN_PROGRESS with a started stage
        mockMvc.post("/api/v1/projects/${singleProject.id}/stages/${singleStage.id}/start") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
        }.andExpect { status { isOk() } }

        // IN_PROGRESS -> DELAYED -> IN_PROGRESS
        mockMvc.patch("/api/v1/projects/${singleProject.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangeProjectStatusRequest(status = ProjectStatus.DELAYED, reason = "Waiting for tiles")
            )
        }.andExpect {
            status { isOk() }
            jsonPath("$.status") { value(ProjectStatus.DELAYED.name) }
        }

        // Invalid transitions: DELAYED -> DELAYED, DELAYED -> PLANNED (stage already started), DELAYED -> COMPLETED
        for (forbiddenTarget in listOf(ProjectStatus.DELAYED, ProjectStatus.PLANNED, ProjectStatus.COMPLETED)) {
            mockMvc.patch("/api/v1/projects/${singleProject.id}/status") {
                header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
                contentType = MediaType.APPLICATION_JSON
                content = objectMapper.writeValueAsString(ChangeProjectStatusRequest(status = forbiddenTarget))
            }.andExpect {
                status { isConflict() }
                jsonPath("$.code") { value(ProjectErrorCodes.INVALID_STATUS_TRANSITION) }
            }
        }

        mockMvc.patch("/api/v1/projects/${singleProject.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangeProjectStatusRequest(status = ProjectStatus.IN_PROGRESS, reason = "Tiles delivered")
            )
        }.andExpect {
            status { isOk() }
            jsonPath("$.status") { value(ProjectStatus.IN_PROGRESS.name) }
        }

        // Complete single stage so singleProject becomes COMPLETED, then reopen without stageId
        mockMvc.post("/api/v1/projects/${singleProject.id}/stages/${singleStage.id}/complete") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
        }.andExpect { status { isOk() } }

        mockMvc.patch("/api/v1/projects/${singleProject.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangeProjectStatusRequest(status = ProjectStatus.IN_PROGRESS, reason = "Client requested touch-up")
            )
        }.andExpect {
            status { isOk() }
            jsonPath("$.status") { value(ProjectStatus.IN_PROGRESS.name) }
            jsonPath("$.stages[0].status") { value(StageStatus.IN_PROGRESS.name) }
            jsonPath("$.stages[0].completedAt") { value(null) }
        }

        val reopenedSingleStage = stageRepository.findById(singleStage.id).orElseThrow()
        assertEquals(StageStatus.IN_PROGRESS, reopenedSingleStage.status)
        assertNull(reopenedSingleStage.completedAt)

        // Multi-stage COMPLETED project reopen: cross-project stageId -> 404 STAGE_NOT_FOUND
        mockMvc.patch("/api/v1/projects/${multiProject.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangeProjectStatusRequest(status = ProjectStatus.IN_PROGRESS, stageId = singleStage.id)
            )
        }.andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value(ProjectErrorCodes.STAGE_NOT_FOUND) }
        }

        // COMPLETED -> DELAYED and PLANNED -> IN_PROGRESS manual transitions -> 409 INVALID_STATUS_TRANSITION
        mockMvc.patch("/api/v1/projects/${multiProject.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(ChangeProjectStatusRequest(status = ProjectStatus.DELAYED))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.INVALID_STATUS_TRANSITION) }
        }

        val (plannedProject, _) = saveProjectWithMainStage("Planned Only", supervisorA.id, ProjectStatus.PLANNED)
        mockMvc.patch("/api/v1/projects/${plannedProject.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(ChangeProjectStatusRequest(status = ProjectStatus.IN_PROGRESS))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.INVALID_STATUS_TRANSITION) }
        }

        // Multi-stage COMPLETED project reopen: missing stageId -> 400; valid stageId -> reopens only that stage
        mockMvc.patch("/api/v1/projects/${multiProject.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(ChangeProjectStatusRequest(status = ProjectStatus.IN_PROGRESS))
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.fieldErrors.stageId") { isNotEmpty() }
        }

        mockMvc.patch("/api/v1/projects/${multiProject.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangeProjectStatusRequest(status = ProjectStatus.IN_PROGRESS, stageId = multiStage2.id)
            )
        }.andExpect {
            status { isOk() }
            jsonPath("$.status") { value(ProjectStatus.IN_PROGRESS.name) }
            jsonPath("$.counters.completedStages") { value(1) }
        }
        assertEquals(StageStatus.COMPLETED, stageRepository.findById(multiStage1.id).orElseThrow().status)
        assertEquals(StageStatus.IN_PROGRESS, stageRepository.findById(multiStage2.id).orElseThrow().status)
    }

    @Test
    fun `CLOSED requires closureReason, records audit metadata, and permanently blocks all mutations`() {
        val (project, stage) = saveProjectWithMainStage("Closing Job", supervisorA.id, ProjectStatus.IN_PROGRESS)
        assignWorker(stage.id, workerA.id)

        val adminToken = login(admin.username)
        val supervisorAToken = login(supervisorA.username)
        val workerAToken = login(workerA.username)

        // Missing or blank closureReason -> 400 CLOSURE_REASON_REQUIRED
        mockMvc.patch("/api/v1/projects/${project.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(ChangeProjectStatusRequest(status = ProjectStatus.CLOSED, closureReason = "   "))
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value(ProjectErrorCodes.CLOSURE_REASON_REQUIRED) }
            jsonPath("$.fieldErrors.closureReason") { isNotEmpty() }
        }

        // Close project with valid closureReason
        mockMvc.patch("/api/v1/projects/${project.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangeProjectStatusRequest(status = ProjectStatus.CLOSED, closureReason = "  Client accepted handover  ")
            )
        }.andExpect {
            status { isOk() }
            jsonPath("$.status") { value(ProjectStatus.CLOSED.name) }
            jsonPath("$.closureReason") { value("Client accepted handover") }
            jsonPath("$.closedAt") { isNotEmpty() }
            jsonPath("$.closedById") { value(supervisorA.id.toString()) }
        }

        val closedProject = projectRepository.findById(project.id).orElseThrow()
        assertNotNull(closedProject.closedAt)
        assertEquals(supervisorA.id, closedProject.closedById)
        val history = projectStatusHistoryRepository.findAllByProjectIdOrderByCreatedAtDesc(project.id)
        assertEquals(1, history.size)
        assertEquals(ProjectStatus.CLOSED, history[0].toStatus)
        assertEquals("Client accepted handover", history[0].reason)

        // Irreversibility: EVERY mutating operation on a CLOSED project returns 409 PROJECT_CLOSED
        mockMvc.patch("/api/v1/projects/${project.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateProjectRequest(title = "Edited"))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.PROJECT_CLOSED) }
        }

        mockMvc.patch("/api/v1/projects/${project.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(ChangeProjectStatusRequest(status = ProjectStatus.IN_PROGRESS))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.PROJECT_CLOSED) }
        }

        mockMvc.patch("/api/v1/projects/${project.id}/stages/${stage.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateStageRequest(title = "Edited Stage"))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.PROJECT_CLOSED) }
        }

        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/claim") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.PROJECT_CLOSED) }
        }

        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/assignments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(AssignUsersRequest(listOf(workerB.id)))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.PROJECT_CLOSED) }
        }

        mockMvc.delete("/api/v1/projects/${project.id}/stages/${stage.id}/assignments/${workerA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.PROJECT_CLOSED) }
        }

        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/start") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.PROJECT_CLOSED) }
        }

        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/complete") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.PROJECT_CLOSED) }
        }
    }

    @Test
    fun `demoted supervisor immediately loses read visibility to private and non-POOL projects`() {
        val (privateProject, privateStage) = saveProjectWithMainStage("Private Supervised", supervisorA.id, ProjectStatus.IN_PROGRESS)
        assignWorker(privateStage.id, workerB.id)
        val (closedProject, _) = saveProjectWithMainStage("Closed Supervised", supervisorA.id, ProjectStatus.CLOSED)

        val adminToken = login(admin.username)
        val supervisorAToken = login(supervisorA.username)

        // Before demotion, supervisorA sees both projects
        mockMvc.get("/api/v1/projects/${privateProject.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
        }.andExpect { status { isOk() } }

        // Demote supervisorA -> WORKER
        mockMvc.patch("/api/v1/users/${supervisorA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateUserRequest(role = UserRole.WORKER))
        }.andExpect { status { isOk() } }

        // After demotion, old JWT is immediately invalidated (401); after re-login as WORKER, private/CLOSED are hidden (404)
        mockMvc.get("/api/v1/projects/${privateProject.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
        }.andExpect { status { isUnauthorized() } }

        val demotedWorkerToken = login(supervisorA.username)
        mockMvc.get("/api/v1/projects/${privateProject.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $demotedWorkerToken")
        }.andExpect { status { isNotFound() } }

        mockMvc.get("/api/v1/projects/${closedProject.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $demotedWorkerToken")
        }.andExpect { status { isNotFound() } }

        mockMvc.get("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $demotedWorkerToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(0) }
        }
    }

    private fun assignWorker(stageId: UUID, userId: UUID) {
        stageAssignmentRepository.save(
            StageAssignmentEntity(
                stageId = stageId,
                userId = userId,
                assignedById = supervisorA.id,
                assignmentSource = AssignmentSource.ASSIGNED
            )
        )
    }

    private fun saveProjectWithMainStage(
        title: String,
        supervisorId: UUID,
        status: ProjectStatus
    ): Pair<ProjectEntity, StageEntity> {
        val now = clock.instant()
        val project = projectRepository.save(
            ProjectEntity(companyId = testCompany.id, title = title,
                address = "ul. Workflow 12",
                description = "Opis $title",
                status = status,
                closureReason = if (status == ProjectStatus.CLOSED) "Closed" else null,
                supervisorId = supervisorId,
                createdById = admin.id,
                closedAt = if (status == ProjectStatus.CLOSED) now else null,
                closedById = if (status == ProjectStatus.CLOSED) admin.id else null,
                createdAt = now,
                updatedAt = now
            )
        )
        val stage = stageRepository.save(
            StageEntity(
                projectId = project.id,
                title = "Main stage",
                status = if (status == ProjectStatus.COMPLETED || status == ProjectStatus.CLOSED) {
                    StageStatus.COMPLETED
                } else {
                    StageStatus.PENDING
                },
                completedAt = if (status == ProjectStatus.COMPLETED || status == ProjectStatus.CLOSED) now else null,
                sortOrder = 1
            )
        )
        return project to stage
    }

    private fun login(username: String): String {
        val result = mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = username, password = PASSWORD))
        }.andExpect {
            status { isOk() }
        }.andReturn()

        return objectMapper.readValue(result.response.contentAsString, AuthTokenResponse::class.java).accessToken
    }
}

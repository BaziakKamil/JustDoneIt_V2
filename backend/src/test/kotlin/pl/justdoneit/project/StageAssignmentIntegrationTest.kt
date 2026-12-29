package pl.justdoneit.project

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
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
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class StageAssignmentIntegrationTest : IntegrationTestBase() {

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
    private lateinit var inactiveWorker: UserEntity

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
            UserEntity(companyId = testCompany.id, username = "admin_sa", fullName = "Szef", phone = "+48500200001", specialization = "admin", role = UserRole.ADMIN, passwordHash = encoded, createdAt = now)
        )
        supervisorA = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "sup_a_sa", fullName = "Brygadzista A", phone = "+48500200002", specialization = "brygadzista", role = UserRole.SUPERVISOR, passwordHash = encoded, createdAt = now)
        )
        supervisorB = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "sup_b_sa", fullName = "Brygadzista B", phone = "+48500200003", specialization = "brygadzista", role = UserRole.SUPERVISOR, passwordHash = encoded, createdAt = now)
        )
        workerA = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "worker_a_sa", fullName = "Pracownik A", phone = "+48500200004", specialization = "glazurnik", role = UserRole.WORKER, passwordHash = encoded, createdAt = now)
        )
        workerB = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "worker_b_sa", fullName = "Pracownik B", phone = "+48500200005", specialization = "hydraulik", role = UserRole.WORKER, passwordHash = encoded, createdAt = now)
        )
        inactiveWorker = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "inactive_sa", fullName = "Nieaktywny", phone = "+48500200006", specialization = "malarz", role = UserRole.WORKER, passwordHash = encoded, isActive = false, createdAt = now)
        )
    }

    @Test
    fun `claim is idempotent for same worker and removes project from POOL`() {
        val (project, stage) = saveProjectWithMainStage("Pool Job", supervisorA.id, ProjectStatus.PLANNED)
        val workerAToken = login(workerA.username)

        val firstBody = mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/claim") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.stageId") { value(stage.id.toString()) }
            jsonPath("$.userId") { value(workerA.id.toString()) }
            jsonPath("$.assignmentSource") { value(AssignmentSource.SELF_CLAIMED.name) }
        }.andReturn().response.contentAsString

        val first = objectMapper.readValue(firstBody, StageAssignmentResponse::class.java)
        assertNull(first.assignedById)

        // Retry by same worker -> 200 OK with exact same assignment ID
        val retryBody = mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/claim") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.id") { value(first.id.toString()) }
        }.andReturn().response.contentAsString

        val retry = objectMapper.readValue(retryBody, StageAssignmentResponse::class.java)
        assertEquals(first.id, retry.id)

        // Project is no longer in POOL
        mockMvc.get("/api/v1/projects?view=POOL") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(0) }
        }
    }

    @Test
    fun `concurrent claim race between two WORKERs lets exactly one win`() {
        val (project, stage) = saveProjectWithMainStage("Worker Race Job", supervisorA.id, ProjectStatus.PLANNED)
        val workerAToken = login(workerA.username)
        val workerBToken = login(workerB.username)

        val statuses = runConcurrentClaims(project.id, stage.id, workerAToken, workerBToken)
        assertEquals(200, statuses[0])
        assertTrue(statuses[1] in setOf(404, 409), "Expected loser to get 404 or 409, got ${statuses[1]}")

        val active = stageAssignmentRepository.findAllByStageIdAndFinishedAtIsNullOrderByIdAsc(stage.id)
        assertEquals(1, active.size)
        assertTrue(active[0].userId in setOf(workerA.id, workerB.id))
    }

    @Test
    fun `concurrent claim race between two always-visible callers deterministically returns 200 and 409`() {
        val (project, stage) = saveProjectWithMainStage("Deterministic Race Job", supervisorA.id, ProjectStatus.PLANNED)
        val adminToken = login(admin.username)
        val supervisorAToken = login(supervisorA.username)

        val statuses = runConcurrentClaims(project.id, stage.id, adminToken, supervisorAToken)
        assertEquals(listOf(200, 409), statuses)

        val active = stageAssignmentRepository.findAllByStageIdAndFinishedAtIsNullOrderByIdAsc(stage.id)
        assertEquals(1, active.size)
    }

    @Test
    fun `claim is rejected for DELAYED, COMPLETED, CLOSED, COMPLETED stage, multi-stage non-POOL, and multi-assigned stage`() {
        val (delayedProject, delayedStage) = saveProjectWithMainStage("Delayed", supervisorA.id, ProjectStatus.DELAYED)
        val (completedProject, completedStage) = saveProjectWithMainStage("Completed", supervisorA.id, ProjectStatus.COMPLETED)
        val (closedProject, closedStage) = saveProjectWithMainStage("Closed", supervisorA.id, ProjectStatus.CLOSED)
        val (activeProject, stage1) = saveProjectWithMainStage("Multi Stage", supervisorA.id, ProjectStatus.IN_PROGRESS)
        val stage2 = stageRepository.save(
            StageEntity(projectId = activeProject.id, title = "Stage 2", status = StageStatus.PENDING, sortOrder = 2)
        )
        val completedStageOnActiveProject = stageRepository.save(
            StageEntity(projectId = activeProject.id, title = "Stage 3", status = StageStatus.COMPLETED, sortOrder = 3)
        )

        val adminToken = login(admin.username)
        val workerAToken = login(workerA.username)

        mockMvc.post("/api/v1/projects/${delayedProject.id}/stages/${delayedStage.id}/claim") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("PROJECT_NOT_IN_POOL") }
        }

        mockMvc.post("/api/v1/projects/${completedProject.id}/stages/${completedStage.id}/claim") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("STAGE_ALREADY_COMPLETED") }
        }

        mockMvc.post("/api/v1/projects/${closedProject.id}/stages/${closedStage.id}/claim") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("PROJECT_CLOSED") }
        }

        // Completed stage on an active project blocks claim, assign, and unassign
        mockMvc.post("/api/v1/projects/${activeProject.id}/stages/${completedStageOnActiveProject.id}/claim") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("STAGE_ALREADY_COMPLETED") }
        }

        mockMvc.post("/api/v1/projects/${activeProject.id}/stages/${completedStageOnActiveProject.id}/assignments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(AssignUsersRequest(listOf(workerA.id)))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("STAGE_ALREADY_COMPLETED") }
        }

        mockMvc.delete("/api/v1/projects/${activeProject.id}/stages/${completedStageOnActiveProject.id}/assignments/${workerA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("STAGE_ALREADY_COMPLETED") }
        }

        // Assign two workers to stage1 -> stage2 cannot be claimed (project not in POOL) & workerA claiming stage1 gets 409
        mockMvc.post("/api/v1/projects/${activeProject.id}/stages/${stage1.id}/assignments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(AssignUsersRequest(listOf(workerA.id, workerB.id)))
        }.andExpect { status { isOk() } }

        mockMvc.post("/api/v1/projects/${activeProject.id}/stages/${stage2.id}/claim") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("PROJECT_NOT_IN_POOL") }
        }

        mockMvc.post("/api/v1/projects/${activeProject.id}/stages/${stage1.id}/claim") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("STAGE_ALREADY_CLAIMED") }
        }

        // Cross-project stage IDOR -> 404 STAGE_NOT_FOUND
        mockMvc.post("/api/v1/projects/${activeProject.id}/stages/${delayedStage.id}/claim") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("STAGE_NOT_FOUND") }
        }
    }

    @Test
    fun `assign and unassign manage multi-user assignments, reactivate historical rows, and enforce RBAC and CLOSED`() {
        val (project, stage) = saveProjectWithMainStage("Multi Crew Job", supervisorA.id, ProjectStatus.IN_PROGRESS)
        val (closedProject, closedStage) = saveProjectWithMainStage("Closed Crew Job", supervisorA.id, ProjectStatus.CLOSED)

        val adminToken = login(admin.username)
        val supervisorAToken = login(supervisorA.username)
        val supervisorBToken = login(supervisorB.username)
        val workerAToken = login(workerA.username)

        // Empty userIds & non-existent / inactive userId -> 400 VALIDATION_ERROR
        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/assignments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(AssignUsersRequest(emptyList()))
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.fieldErrors.userIds") { isNotEmpty() }
        }

        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/assignments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(AssignUsersRequest(listOf(UUID.randomUUID(), inactiveWorker.id)))
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.fieldErrors.userIds") { isNotEmpty() }
        }

        // WORKER and unassigned SUPERVISOR B cannot assign on POOL project -> 403
        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/assignments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(AssignUsersRequest(listOf(workerA.id)))
        }.andExpect { status { isForbidden() } }

        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/assignments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorBToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(AssignUsersRequest(listOf(workerA.id)))
        }.andExpect { status { isForbidden() } }

        // Assigned SUPERVISOR A assigns both workers (deduplicated) and repeating is idempotent
        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/assignments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(AssignUsersRequest(listOf(workerA.id, workerB.id, workerA.id)))
        }.andExpect {
            status { isOk() }
            jsonPath("$.length()") { value(2) }
        }

        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/assignments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(AssignUsersRequest(listOf(workerA.id)))
        }.andExpect {
            status { isOk() }
            jsonPath("$.length()") { value(2) }
        }

        // Now project is private (non-POOL): unassigned SUPERVISOR B gets 404 (no leak), WORKER A gets 403 on unassign
        mockMvc.delete("/api/v1/projects/${project.id}/stages/${stage.id}/assignments/${workerA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorBToken")
        }.andExpect { status { isNotFound() } }

        mockMvc.delete("/api/v1/projects/${project.id}/stages/${stage.id}/assignments/${workerA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect { status { isForbidden() } }

        // Unassign workerA -> 204; repeating unassign -> 404 ASSIGNMENT_NOT_FOUND
        mockMvc.delete("/api/v1/projects/${project.id}/stages/${stage.id}/assignments/${workerA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
        }.andExpect { status { isNoContent() } }

        mockMvc.delete("/api/v1/projects/${project.id}/stages/${stage.id}/assignments/${workerA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
        }.andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("ASSIGNMENT_NOT_FOUND") }
        }

        // Reactivate workerA via assignUsers (historical row reactivated without unique constraint error!)
        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/assignments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(AssignUsersRequest(listOf(workerA.id)))
        }.andExpect {
            status { isOk() }
            jsonPath("$.length()") { value(2) }
        }

        // Unassign both -> project returns to POOL, and workerA can re-claim
        mockMvc.delete("/api/v1/projects/${project.id}/stages/${stage.id}/assignments/${workerA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect { status { isNoContent() } }
        mockMvc.delete("/api/v1/projects/${project.id}/stages/${stage.id}/assignments/${workerB.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect { status { isNoContent() } }

        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/claim") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.userId") { value(workerA.id.toString()) }
            jsonPath("$.assignmentSource") { value(AssignmentSource.SELF_CLAIMED.name) }
        }

        // CLOSED project blocks assign and unassign -> 409 PROJECT_CLOSED
        mockMvc.post("/api/v1/projects/${closedProject.id}/stages/${closedStage.id}/assignments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(AssignUsersRequest(listOf(workerA.id)))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("PROJECT_CLOSED") }
        }

        mockMvc.delete("/api/v1/projects/${closedProject.id}/stages/${closedStage.id}/assignments/${workerA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("PROJECT_CLOSED") }
        }
    }

    @Test
    fun `blocks null-element and oversized userIds, cross-project stage IDOR, BOLA hiding, and demoted supervisor`() {
        val (projectA, stageA) = saveProjectWithMainStage("Project A", supervisorA.id, ProjectStatus.IN_PROGRESS)
        val (projectB, stageB) = saveProjectWithMainStage("Project B", supervisorB.id, ProjectStatus.IN_PROGRESS)
        val (delayedB, delayedStageB) = saveProjectWithMainStage("Delayed B", supervisorB.id, ProjectStatus.DELAYED)

        val adminToken = login(admin.username)
        val supervisorAToken = login(supervisorA.username)
        val supervisorBToken = login(supervisorB.username)
        val workerAToken = login(workerA.username)

        // Make projectA private (assigned to workerB)
        mockMvc.post("/api/v1/projects/${projectA.id}/stages/${stageA.id}/assignments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(AssignUsersRequest(listOf(workerB.id)))
        }.andExpect { status { isOk() } }

        // 1. Null element and >50 userIds -> 400 (never 500)
        mockMvc.post("/api/v1/projects/${projectA.id}/stages/${stageA.id}/assignments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = """{"userIds":[null]}"""
        }.andExpect { status { isBadRequest() } }

        mockMvc.post("/api/v1/projects/${projectA.id}/stages/${stageA.id}/assignments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(AssignUsersRequest((1..51).map { UUID.randomUUID() }))
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.fieldErrors.userIds") { isNotEmpty() }
        }

        // 2. Cross-project stage IDOR on assign and unassign -> 404 STAGE_NOT_FOUND
        mockMvc.post("/api/v1/projects/${projectA.id}/stages/${stageB.id}/assignments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(AssignUsersRequest(listOf(workerA.id)))
        }.andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("STAGE_NOT_FOUND") }
        }

        mockMvc.delete("/api/v1/projects/${projectA.id}/stages/${stageB.id}/assignments/${workerB.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("STAGE_NOT_FOUND") }
        }

        // 3. Invisible private & DELAYED projects return 404 (not 409/403) on claim & assign
        mockMvc.post("/api/v1/projects/${projectA.id}/stages/${stageA.id}/claim") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect { status { isNotFound() } }

        mockMvc.post("/api/v1/projects/${delayedB.id}/stages/${delayedStageB.id}/claim") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect { status { isNotFound() } }

        mockMvc.post("/api/v1/projects/${projectA.id}/stages/${stageA.id}/assignments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorBToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(AssignUsersRequest(listOf(workerA.id)))
        }.andExpect { status { isNotFound() } }

        // 4. Role demotion (SUPERVISOR -> WORKER) immediately invalidates old JWT (401) and blocks management after re-login (403)
        mockMvc.patch("/api/v1/users/${supervisorA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateUserRequest(role = UserRole.WORKER))
        }.andExpect { status { isOk() } }

        mockMvc.patch("/api/v1/projects/${projectA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateProjectRequest(title = "Demoted"))
        }.andExpect { status { isUnauthorized() } }

        val demotedToken = login(supervisorA.username)
        mockMvc.patch("/api/v1/projects/${projectA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $demotedToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateProjectRequest(title = "Demoted"))
        }.andExpect { status { isForbidden() } }

        mockMvc.post("/api/v1/projects/${projectA.id}/stages/${stageA.id}/assignments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $demotedToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(AssignUsersRequest(listOf(workerA.id)))
        }.andExpect { status { isForbidden() } }
    }

    private fun runConcurrentClaims(projectId: UUID, stageId: UUID, tokenA: String, tokenB: String): List<Int> {
        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)

        return try {
            val taskA = executor.submit(Callable {
                ready.countDown()
                assertTrue(start.await(5, TimeUnit.SECONDS))
                mockMvc.post("/api/v1/projects/$projectId/stages/$stageId/claim") {
                    header(HttpHeaders.AUTHORIZATION, "Bearer $tokenA")
                }.andReturn().response.status
            })
            val taskB = executor.submit(Callable {
                ready.countDown()
                assertTrue(start.await(5, TimeUnit.SECONDS))
                mockMvc.post("/api/v1/projects/$projectId/stages/$stageId/claim") {
                    header(HttpHeaders.AUTHORIZATION, "Bearer $tokenB")
                }.andReturn().response.status
            })

            assertTrue(ready.await(5, TimeUnit.SECONDS))
            start.countDown()

            listOf(taskA.get(10, TimeUnit.SECONDS), taskB.get(10, TimeUnit.SECONDS)).sorted()
        } finally {
            executor.shutdownNow()
        }
    }

    private fun saveProjectWithMainStage(
        title: String,
        supervisorId: UUID,
        status: ProjectStatus
    ): Pair<ProjectEntity, StageEntity> {
        val now = clock.instant()
        val project = projectRepository.save(
            ProjectEntity(companyId = testCompany.id, title = title,
                address = "ul. Budowlana 7",
                description = "Opis $title",
                status = status,
                closureReason = if (status == ProjectStatus.CLOSED) "Zakonczono" else null,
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

package pl.justdoneit.project

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.web.servlet.MockMvc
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
import java.time.LocalDate
import java.util.UUID

class ProjectCrudAndVisibilityIntegrationTest : IntegrationTestBase() {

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
    private lateinit var inactiveSupervisor: UserEntity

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
            UserEntity(companyId = testCompany.id, username = "admin_pc", fullName = "Szef", phone = "+48500100001", specialization = "admin", role = UserRole.ADMIN, passwordHash = encoded, createdAt = now)
        )
        supervisorA = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "sup_a_pc", fullName = "Brygadzista A", phone = "+48500100002", specialization = "brygadzista", role = UserRole.SUPERVISOR, passwordHash = encoded, createdAt = now)
        )
        supervisorB = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "sup_b_pc", fullName = "Brygadzista B", phone = "+48500100003", specialization = "brygadzista", role = UserRole.SUPERVISOR, passwordHash = encoded, createdAt = now)
        )
        workerA = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "worker_a_pc", fullName = "Pracownik A", phone = "+48500100004", specialization = "glazurnik", role = UserRole.WORKER, passwordHash = encoded, createdAt = now)
        )
        workerB = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "worker_b_pc", fullName = "Pracownik B", phone = "+48500100005", specialization = "hydraulik", role = UserRole.WORKER, passwordHash = encoded, createdAt = now)
        )
        inactiveSupervisor = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "inactive_pc", fullName = "Nieaktywny", phone = "+48500100006", specialization = "brygadzista", role = UserRole.SUPERVISOR, passwordHash = encoded, isActive = false, createdAt = now)
        )
    }

    @Test
    fun `POST projects creates project, initial history, and main stage while validating supervisor and denying WORKER`() {
        val adminToken = login(admin.username)
        val supervisorToken = login(supervisorA.username)
        val workerToken = login(workerA.username)

        // WORKER -> 403
        mockMvc.post("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateProjectRequest(
                    title = "Lazienka",
                    address = "ul. Kwiatowa 5",
                    description = "Plytki + bialy montaz",
                    supervisorId = supervisorA.id
                )
            )
        }.andExpect { status { isForbidden() } }

        // Invalid supervisor (WORKER role / inactive) & invalid dates -> 400
        mockMvc.post("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateProjectRequest(
                    title = "Lazienka",
                    address = "ul. Kwiatowa 5",
                    description = "Opis",
                    supervisorId = workerA.id,
                    startDate = LocalDate.of(2026, 12, 20),
                    plannedEndDate = LocalDate.of(2026, 12, 10)
                )
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
            jsonPath("$.fieldErrors.supervisorId") { isNotEmpty() }
            jsonPath("$.fieldErrors.plannedEndDate") { isNotEmpty() }
        }

        mockMvc.post("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateProjectRequest(
                    title = "Lazienka",
                    address = "ul. Kwiatowa 5",
                    description = "Opis",
                    supervisorId = inactiveSupervisor.id
                )
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.fieldErrors.supervisorId") { isNotEmpty() }
        }

        // SUPERVISOR creates valid project
        val createdBody = mockMvc.post("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateProjectRequest(
                    title = "Remont kuchni",
                    address = "ul. Polna 12",
                    description = "Hydraulika i kafle",
                    supervisorId = supervisorA.id,
                    startDate = LocalDate.of(2026, 12, 12),
                    plannedEndDate = LocalDate.of(2026, 12, 22),
                    toolsToBring = listOf("Mlot udarowy", "Poziomica")
                )
            )
        }.andExpect {
            status { isCreated() }
            jsonPath("$.status") { value("PLANNED") }
            jsonPath("$.supervisorId") { value(supervisorA.id.toString()) }
            jsonPath("$.stages.length()") { value(1) }
            jsonPath("$.stages[0].status") { value("PENDING") }
            jsonPath("$.stages[0].sortOrder") { value(1) }
            jsonPath("$.stages[0].toolsToBring[0]") { value("Mlot udarowy") }
            jsonPath("$.counters.totalStages") { value(1) }
            jsonPath("$.counters.activeAssignmentsCount") { value(0) }
        }.andReturn().response.contentAsString

        val created = objectMapper.readValue(createdBody, ProjectDetailsResponse::class.java)
        val history = projectStatusHistoryRepository.findAllByProjectIdOrderByCreatedAtDesc(created.id)
        assertEquals(1, history.size)
        assertEquals(ProjectStatus.PLANNED, history[0].toStatus)
        assertEquals(null, history[0].fromStatus)
    }

    @Test
    fun `enforces WORKER and SUPERVISOR visibility isolation and view filters (ACTIVE, POOL, COMPLETED, CLOSED)`() {
        val poolPlanned = saveProject("Pool Planned", supervisorA.id, ProjectStatus.PLANNED)
        val assignedToWorkerA = saveProject("WorkerA Job", supervisorA.id, ProjectStatus.IN_PROGRESS, assignedUser = workerA.id)
        val assignedToWorkerB = saveProject("WorkerB Private", supervisorB.id, ProjectStatus.IN_PROGRESS, assignedUser = workerB.id)
        val delayedUnassigned = saveProject("Delayed No Assign", supervisorB.id, ProjectStatus.DELAYED)
        val completedAssignedToA = saveProject("Completed A", supervisorA.id, ProjectStatus.COMPLETED, assignedUser = workerA.id)
        val closedProject = saveProject("Closed Job", supervisorA.id, ProjectStatus.CLOSED, assignedUser = workerA.id)

        val adminToken = login(admin.username)
        val supervisorAToken = login(supervisorA.username)
        val workerAToken = login(workerA.username)

        // ADMIN sees all 6 projects
        mockMvc.get("/api/v1/projects?view=ALL") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(6) }
        }

        // ACTIVE view for ADMIN = PLANNED + IN_PROGRESS + DELAYED (4 projects)
        mockMvc.get("/api/v1/projects?view=ACTIVE") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(4) }
        }

        // POOL view = ONLY PLANNED/IN_PROGRESS with 0 active assignments -> ONLY poolPlanned (DELAYED is NOT in POOL!)
        mockMvc.get("/api/v1/projects?view=POOL") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(1) }
            jsonPath("$.content[0].id") { value(poolPlanned.id.toString()) }
        }

        // WORKER A sees poolPlanned + assignedToWorkerA + completedAssignedToA + closedProject (4), NOT workerB's or delayedUnassigned
        mockMvc.get("/api/v1/projects?view=ALL") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(4) }
        }

        // WORKER A gets 404 (not 403!) for private project assigned to WORKER B and for unassigned DELAYED project
        mockMvc.get("/api/v1/projects/${assignedToWorkerB.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("NOT_FOUND") }
        }

        mockMvc.get("/api/v1/projects/${delayedUnassigned.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isNotFound() }
        }

        // WORKER A can read their own assigned project and POOL project
        mockMvc.get("/api/v1/projects/${assignedToWorkerA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.counters.activeAssignmentsCount") { value(1) }
        }

        // SUPERVISOR A gets 404 for supervisorB's assigned project
        mockMvc.get("/api/v1/projects/${assignedToWorkerB.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
        }.andExpect { status { isNotFound() } }

        // COMPLETED and CLOSED views + escaped LIKE search
        mockMvc.get("/api/v1/projects?view=COMPLETED") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(1) }
            jsonPath("$.content[0].id") { value(completedAssignedToA.id.toString()) }
        }

        mockMvc.get("/api/v1/projects?view=CLOSED") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(1) }
            jsonPath("$.content[0].id") { value(closedProject.id.toString()) }
        }

        mockMvc.get("/api/v1/projects?search=%25") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(0) }
        }

        // Positive search, assignedToMe, supervisorId, and invalid search (NUL byte / >100 chars)
        mockMvc.get("/api/v1/projects?search=workera") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(1) }
            jsonPath("$.content[0].id") { value(assignedToWorkerA.id.toString()) }
        }

        mockMvc.get("/api/v1/projects?assignedToMe=true") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(3) }
        }

        mockMvc.get("/api/v1/projects?supervisorId=${supervisorB.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(2) }
        }

        mockMvc.get("/api/v1/projects") {
            param("search", "abc\u0000def")
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
            jsonPath("$.fieldErrors.search") { isNotEmpty() }
        }

        mockMvc.get("/api/v1/projects?search=${"a".repeat(101)}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.fieldErrors.search") { isNotEmpty() }
        }
    }

    @Test
    fun `handles finished assignments, IN_PROGRESS POOL eligibility, cross-project stage IDOR, and date clearing`() {
        // IN_PROGRESS project with ONLY finished assignment -> belongs to POOL and has 0 active assignments
        val inProgressPool = saveProject("InProgress Pool", supervisorA.id, ProjectStatus.IN_PROGRESS)
        val inProgressStage = stageRepository.findAllByProjectIdOrderBySortOrderAsc(inProgressPool.id).first()
        stageAssignmentRepository.save(
            StageAssignmentEntity(
                stageId = inProgressStage.id,
                userId = workerA.id,
                assignedById = supervisorA.id,
                assignmentSource = AssignmentSource.ASSIGNED,
                finishedAt = clock.instant().minusSeconds(60)
            )
        )

        // Private project owned by supervisorB and assigned to workerB (plus finished assignment for workerA)
        val privateProject = saveProject("Private B", supervisorB.id, ProjectStatus.IN_PROGRESS, assignedUser = workerB.id)
        val privateStage = stageRepository.findAllByProjectIdOrderBySortOrderAsc(privateProject.id).first()
        stageAssignmentRepository.save(
            StageAssignmentEntity(
                stageId = privateStage.id,
                userId = workerA.id,
                assignedById = supervisorB.id,
                assignmentSource = AssignmentSource.ASSIGNED,
                finishedAt = clock.instant().minusSeconds(60)
            )
        )

        val adminToken = login(admin.username)
        val supervisorAToken = login(supervisorA.username)
        val workerAToken = login(workerA.username)

        // IN_PROGRESS with only finished assignment IS in POOL, and finished assignment is excluded from response
        mockMvc.get("/api/v1/projects?view=POOL") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(1) }
            jsonPath("$.content[0].id") { value(inProgressPool.id.toString()) }
        }

        mockMvc.get("/api/v1/projects/${inProgressPool.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.counters.activeAssignmentsCount") { value(0) }
            jsonPath("$.stages[0].assignments.length()") { value(0) }
        }

        // Previously assigned worker (finishedAt != null) cannot see non-POOL private project -> 404
        mockMvc.get("/api/v1/projects/${privateProject.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect { status { isNotFound() } }

        // Unassigned SUPERVISOR A patching invisible private project gets 404 (no existence leak!)
        mockMvc.patch("/api/v1/projects/${privateProject.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateProjectRequest(title = "Leak Check"))
        }.andExpect { status { isNotFound() } }

        // Cross-project stage IDOR -> 404 STAGE_NOT_FOUND
        mockMvc.patch("/api/v1/projects/${inProgressPool.id}/stages/${privateStage.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateStageRequest(title = "IDOR"))
        }.andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("STAGE_NOT_FOUND") }
        }

        // Set dates, test partial date violation, then clear dates explicitly
        mockMvc.patch("/api/v1/projects/${inProgressPool.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                UpdateProjectRequest(
                    startDate = LocalDate.of(2026, 12, 10),
                    plannedEndDate = LocalDate.of(2026, 12, 20)
                )
            )
        }.andExpect { status { isOk() } }

        mockMvc.patch("/api/v1/projects/${inProgressPool.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                UpdateProjectRequest(plannedEndDate = LocalDate.of(2026, 12, 5))
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.fieldErrors.plannedEndDate") { isNotEmpty() }
        }

        mockMvc.patch("/api/v1/projects/${inProgressPool.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                UpdateProjectRequest(clearStartDate = true, clearPlannedEndDate = true)
            )
        }.andExpect {
            status { isOk() }
            jsonPath("$.startDate") { doesNotExist() }
            jsonPath("$.plannedEndDate") { doesNotExist() }
        }
    }

    @Test
    fun `PATCH project and stage enforce supervisorId ADMIN-only rule and CLOSED immutability`() {
        val openProject = saveProject("Otwarty Projekt", supervisorA.id, ProjectStatus.PLANNED)
        val openStage = stageRepository.findAllByProjectIdOrderBySortOrderAsc(openProject.id).first()
        val closedProject = saveProject("Zamkniety Projekt", supervisorA.id, ProjectStatus.CLOSED)
        val closedStage = stageRepository.findAllByProjectIdOrderBySortOrderAsc(closedProject.id).first()

        val adminToken = login(admin.username)
        val supervisorAToken = login(supervisorA.username)
        val supervisorBToken = login(supervisorB.username)
        val workerAToken = login(workerA.username)

        // Assigned SUPERVISOR can edit metadata and stage toolsToBring
        mockMvc.patch("/api/v1/projects/${openProject.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateProjectRequest(title = "Otwarty Projekt v2"))
        }.andExpect {
            status { isOk() }
            jsonPath("$.title") { value("Otwarty Projekt v2") }
        }

        mockMvc.patch("/api/v1/projects/${openProject.id}/stages/${openStage.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                UpdateStageRequest(
                    title = "Etap glowny - plytki",
                    toolsToBring = listOf("Przecinarka", "Kielnia")
                )
            )
        }.andExpect {
            status { isOk() }
            jsonPath("$.title") { value("Etap glowny - plytki") }
            jsonPath("$.toolsToBring[0]") { value("Przecinarka") }
            jsonPath("$.toolsToBring[1]") { value("Kielnia") }
        }

        // SUPERVISOR cannot change supervisorId -> 403 SUPERVISOR_CHANGE_FORBIDDEN
        mockMvc.patch("/api/v1/projects/${openProject.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateProjectRequest(supervisorId = supervisorB.id))
        }.andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("SUPERVISOR_CHANGE_FORBIDDEN") }
        }

        // Unassigned SUPERVISOR B sees POOL project but cannot edit it -> 403
        mockMvc.patch("/api/v1/projects/${openProject.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorBToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateProjectRequest(title = "Hack"))
        }.andExpect { status { isForbidden() } }

        // WORKER cannot edit project or stage -> 403
        mockMvc.patch("/api/v1/projects/${openProject.id}/stages/${openStage.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateStageRequest(toolsToBring = listOf("Nope")))
        }.andExpect { status { isForbidden() } }

        // ADMIN can change supervisorId and records audit history
        mockMvc.patch("/api/v1/projects/${openProject.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateProjectRequest(supervisorId = supervisorB.id))
        }.andExpect {
            status { isOk() }
            jsonPath("$.supervisorId") { value(supervisorB.id.toString()) }
        }
        val history = projectStatusHistoryRepository.findAllByProjectIdOrderByCreatedAtDesc(openProject.id)
        assertTrue(history.any { it.reason?.contains("Supervisor changed") == true })

        // CLOSED project and its stage reject ALL modifications with 409 PROJECT_CLOSED even for ADMIN
        mockMvc.patch("/api/v1/projects/${closedProject.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateProjectRequest(title = "Attempt Edit"))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("PROJECT_CLOSED") }
        }

        mockMvc.patch("/api/v1/projects/${closedProject.id}/stages/${closedStage.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateStageRequest(toolsToBring = listOf("Blocked")))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("PROJECT_CLOSED") }
        }
    }

    @Test
    fun `enforces BOLA, BFLA, mustChangePassword, deactivation, null-element arrays, and sort injection defenses`() {
        val privateB = saveProject("Private B", supervisorB.id, ProjectStatus.IN_PROGRESS, assignedUser = workerB.id)
        val privateBStage = stageRepository.findAllByProjectIdOrderBySortOrderAsc(privateB.id).first()
        val delayedB = saveProject("Delayed B", supervisorB.id, ProjectStatus.DELAYED)
        val supervisorBAssignedToA = saveProject("Assigned SupB", supervisorA.id, ProjectStatus.IN_PROGRESS, assignedUser = supervisorB.id)
        val supervisorBAssignedStage = stageRepository.findAllByProjectIdOrderBySortOrderAsc(supervisorBAssignedToA.id).first()

        val adminToken = login(admin.username)
        val supervisorAToken = login(supervisorA.username)
        val supervisorBToken = login(supervisorB.username)
        val workerAToken = login(workerA.username)

        // 1. supervisorId filter must NOT leak invisible private/DELAYED projects (BOLA)
        mockMvc.get("/api/v1/projects?supervisorId=${supervisorB.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(0) }
        }
        mockMvc.get("/api/v1/projects?supervisorId=${supervisorB.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(0) }
        }

        // 2. Unauthenticated request -> 401
        mockMvc.get("/api/v1/projects").andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("UNAUTHORIZED") }
        }

        // 3. SUPERVISOR B assigned as worker on supervisorA's project can GET (200) but cannot PATCH project or stage (403)
        mockMvc.get("/api/v1/projects/${supervisorBAssignedToA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorBToken")
        }.andExpect { status { isOk() } }

        mockMvc.patch("/api/v1/projects/${supervisorBAssignedToA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorBToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateProjectRequest(title = "BFLA"))
        }.andExpect { status { isForbidden() } }

        mockMvc.patch("/api/v1/projects/${supervisorBAssignedToA.id}/stages/${supervisorBAssignedStage.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorBToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateStageRequest(title = "BFLA"))
        }.andExpect { status { isForbidden() } }

        // 4. Invisible project hides existence on PATCH stage -> 404 (not 403)
        mockMvc.patch("/api/v1/projects/${privateB.id}/stages/${privateBStage.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateStageRequest(title = "IDOR"))
        }.andExpect { status { isNotFound() } }

        // 5. Null elements, oversized lists, >200 char tool, and NUL bytes in toolsToBring -> 400 (never 500)
        mockMvc.post("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = """{"title":"NullTool","address":"ul. A 1","description":"Desc","supervisorId":"${supervisorA.id}","toolsToBring":[null]}"""
        }.andExpect { status { isBadRequest() } }

        mockMvc.patch("/api/v1/projects/${supervisorBAssignedToA.id}/stages/${supervisorBAssignedStage.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = """{"toolsToBring":[null]}"""
        }.andExpect { status { isBadRequest() } }

        mockMvc.patch("/api/v1/projects/${supervisorBAssignedToA.id}/stages/${supervisorBAssignedStage.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateStageRequest(toolsToBring = (1..101).map { "Tool $it" }))
        }.andExpect { status { isBadRequest() } }

        mockMvc.patch("/api/v1/projects/${supervisorBAssignedToA.id}/stages/${supervisorBAssignedStage.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateStageRequest(toolsToBring = listOf("a".repeat(201), "bad\u0000tool")))
        }.andExpect { status { isBadRequest() } }

        // 6. Sort injection, pagination bounds, and conflicting date flags -> 400
        listOf(
            "/api/v1/projects?sort=passwordHash,asc",
            "/api/v1/projects?sort=createdAt,desc,extra",
            "/api/v1/projects?size=101",
            "/api/v1/projects?page=-1"
        ).forEach { url ->
            mockMvc.get(url) {
                header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            }.andExpect {
                status { isBadRequest() }
                jsonPath("$.code") { value("VALIDATION_ERROR") }
            }
        }

        mockMvc.patch("/api/v1/projects/${delayedB.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                UpdateProjectRequest(startDate = LocalDate.of(2026, 12, 12), clearStartDate = true)
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.fieldErrors.startDate") { isNotEmpty() }
        }

        // 7. mustChangePassword=true blocked on /api/v1/projects/** -> 403 PASSWORD_CHANGE_REQUIRED
        workerA.mustChangePassword = true
        userRepository.save(workerA)
        userAuthStateCache.evict(workerA.id)

        mockMvc.get("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("PASSWORD_CHANGE_REQUIRED") }
        }

        // 8. Deactivated user immediately rejected on /api/v1/projects -> 401 UNAUTHORIZED
        mockMvc.patch("/api/v1/users/${workerA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateUserRequest(isActive = false))
        }.andExpect { status { isOk() } }

        mockMvc.get("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("UNAUTHORIZED") }
        }
    }

    private fun saveProject(
        title: String,
        supervisorId: UUID,
        status: ProjectStatus,
        assignedUser: UUID? = null
    ): ProjectEntity {
        val now = clock.instant()
        val project = projectRepository.save(
            ProjectEntity(companyId = testCompany.id, title = title,
                address = "ul. Testowa 1",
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
        if (assignedUser != null) {
            stageAssignmentRepository.save(
                StageAssignmentEntity(
                    stageId = stage.id,
                    userId = assignedUser,
                    assignedById = supervisorId,
                    assignmentSource = AssignmentSource.ASSIGNED
                )
            )
        }
        return project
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

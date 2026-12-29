package pl.justdoneit.materialrequest

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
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
import pl.justdoneit.notification.NotificationRepository
import pl.justdoneit.notification.NotificationType
import pl.justdoneit.project.ProjectEntity
import pl.justdoneit.project.ProjectErrorCodes
import pl.justdoneit.project.ProjectRepository
import pl.justdoneit.project.ProjectStatus
import pl.justdoneit.project.stage.AssignmentSource
import pl.justdoneit.project.stage.StageAssignmentEntity
import pl.justdoneit.project.stage.StageAssignmentRepository
import pl.justdoneit.project.stage.StageEntity
import pl.justdoneit.project.stage.StageRepository
import pl.justdoneit.project.stage.StageStatus
import pl.justdoneit.shared.ErrorCodes
import pl.justdoneit.shared.IdempotencyRecordEntity
import pl.justdoneit.shared.IdempotencyRecordRepository
import pl.justdoneit.shared.UserRole
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserRepository
import tools.jackson.databind.ObjectMapper
import java.time.Clock
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class MaterialRequestIntegrationTest : IntegrationTestBase() {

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
    private lateinit var materialRequestRepository: MaterialRequestRepository

    @Autowired
    private lateinit var notificationRepository: NotificationRepository

    @Autowired
    private lateinit var idempotencyRecordRepository: IdempotencyRecordRepository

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
            UserEntity(companyId = testCompany.id, username = "admin_mr", fullName = "Szef", phone = "+48500400001", specialization = "admin", role = UserRole.ADMIN, passwordHash = encoded, createdAt = now)
        )
        supervisorA = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "sup_a_mr", fullName = "Brygadzista A", phone = "+48500400002", specialization = "brygadzista", role = UserRole.SUPERVISOR, passwordHash = encoded, createdAt = now)
        )
        supervisorB = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "sup_b_mr", fullName = "Brygadzista B", phone = "+48500400003", specialization = "brygadzista", role = UserRole.SUPERVISOR, passwordHash = encoded, createdAt = now)
        )
        workerA = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "worker_a_mr", fullName = "Pracownik A", phone = "+48500400004", specialization = "glazurnik", role = UserRole.WORKER, passwordHash = encoded, createdAt = now)
        )
        workerB = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "worker_b_mr", fullName = "Pracownik B", phone = "+48500400005", specialization = "hydraulik", role = UserRole.WORKER, passwordHash = encoded, createdAt = now)
        )
    }

    @Test
    fun `createMaterialRequest notifies supervisor, replays idempotently, rejects mismatched payload, and scopes key per user`() {
        val (project, stage) = saveProjectWithMainStage("Kitchen Renovation", supervisorA.id, ProjectStatus.IN_PROGRESS)
        assignWorker(stage.id, workerA.id)

        val workerAToken = login(workerA.username)
        val adminToken = login(admin.username)
        val key = "mr-create-001"
        val payload = CreateMaterialRequestRequest(
            itemName = "  Worki na gruz  ",
            quantityNote = "  10 szt.  ",
            stageId = stage.id
        )

        val firstBody = mockMvc.post("/api/v1/projects/${project.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            header("Idempotency-Key", key)
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(payload)
        }.andExpect {
            status { isCreated() }
            jsonPath("$.projectId") { value(project.id.toString()) }
            jsonPath("$.stageId") { value(stage.id.toString()) }
            jsonPath("$.requestedById") { value(workerA.id.toString()) }
            jsonPath("$.targetSupervisorId") { value(supervisorA.id.toString()) }
            jsonPath("$.itemName") { value("Worki na gruz") }
            jsonPath("$.quantityNote") { value("10 szt.") }
            jsonPath("$.status") { value(MaterialRequestStatus.OPEN.name) }
        }.andReturn().response.contentAsString

        val first = objectMapper.readValue(firstBody, MaterialRequestResponse::class.java)
        assertNull(first.resolvedAt)
        assertNull(first.resolvedById)

        // Notification created for targetSupervisorId
        val supervisorNotifications = notificationRepository.findAllByCompanyIdAndRecipientUserIdOrderByCreatedAtDesc(testCompany.id, supervisorA.id)
        assertEquals(1, supervisorNotifications.size)
        assertEquals(NotificationType.MATERIAL_REQUEST_CREATED, supervisorNotifications[0].type)
        assertEquals(project.id, supervisorNotifications[0].projectId)

        // Exact retry with same Idempotency-Key -> same response, no duplicate DB row or notification
        val replayBody = mockMvc.post("/api/v1/projects/${project.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            header("Idempotency-Key", key)
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(payload)
        }.andExpect {
            status { isCreated() }
        }.andReturn().response.contentAsString

        val replay = objectMapper.readValue(replayBody, MaterialRequestResponse::class.java)
        assertEquals(first.id, replay.id)
        assertEquals(1, materialRequestRepository.count())
        assertEquals(1, notificationRepository.findAllByCompanyIdAndRecipientUserIdOrderByCreatedAtDesc(testCompany.id, supervisorA.id).size)

        // Same Idempotency-Key with different payload -> 409 IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_PAYLOAD
        mockMvc.post("/api/v1/projects/${project.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            header("Idempotency-Key", key)
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(payload.copy(quantityNote = "20 szt."))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ErrorCodes.IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_PAYLOAD) }
        }

        // Different user with same Idempotency-Key -> creates independent record
        mockMvc.post("/api/v1/projects/${project.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            header("Idempotency-Key", key)
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(CreateMaterialRequestRequest(itemName = "Folia malarska"))
        }.andExpect {
            status { isCreated() }
            jsonPath("$.requestedById") { value(admin.id.toString()) }
        }
        assertEquals(2, materialRequestRepository.count())

        // Blank, oversized (>255), or control-char Idempotency-Key -> 400 VALIDATION_ERROR
        for (badKey in listOf("   ", "k".repeat(256), "bad\tkey")) {
            mockMvc.post("/api/v1/projects/${project.id}/material-requests") {
                header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
                header("Idempotency-Key", badKey)
                contentType = MediaType.APPLICATION_JSON
                content = objectMapper.writeValueAsString(payload)
            }.andExpect {
                status { isBadRequest() }
                jsonPath("$.fieldErrors['Idempotency-Key']") { isNotEmpty() }
            }
        }

        // Firewall-rejected header values (\u0000, \n) -> 400 MALFORMED_REQUEST (never 500)
        for (firewallBadKey in listOf("bad\u0000key", "bad\nkey")) {
            mockMvc.post("/api/v1/projects/${project.id}/material-requests") {
                header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
                header("Idempotency-Key", firewallBadKey)
                contentType = MediaType.APPLICATION_JSON
                content = objectMapper.writeValueAsString(payload)
            }.andExpect {
                status { isBadRequest() }
                jsonPath("$.code") { value(ErrorCodes.MALFORMED_REQUEST) }
            }
        }

        // Null-byte in itemName / quantityNote -> 400 VALIDATION_ERROR
        mockMvc.post("/api/v1/projects/${project.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(CreateMaterialRequestRequest(itemName = "Bad\u0000item", quantityNote = "Bad\u0000note"))
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.fieldErrors.itemName") { isNotEmpty() }
            jsonPath("$.fieldErrors.quantityNote") { isNotEmpty() }
        }
    }

    @Test
    fun `blocks idempotency replay after worker unassignment and allows replacing expired idempotency key`() {
        val (project, stage) = saveProjectWithMainStage("Revocation & Expiry", supervisorA.id, ProjectStatus.IN_PROGRESS)
        assignWorker(stage.id, workerA.id)

        val workerAToken = login(workerA.username)
        val key = "mr-revoke-001"
        val payload = CreateMaterialRequestRequest(itemName = "Gips szpachlowy")

        mockMvc.post("/api/v1/projects/${project.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            header("Idempotency-Key", key)
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(payload)
        }.andExpect { status { isCreated() } }

        // Unassign workerA (project returns to POOL): replay must return 403, NOT cached 201
        val assignment = checkNotNull(
            stageAssignmentRepository.findByStageIdAndUserIdAndFinishedAtIsNull(stage.id, workerA.id)
        )
        assignment.finishedAt = clock.instant()
        stageAssignmentRepository.save(assignment)

        mockMvc.post("/api/v1/projects/${project.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            header("Idempotency-Key", key)
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(payload)
        }.andExpect { status { isForbidden() } }

        // Assign workerB (project becomes private): replay by unassigned workerA must return 404
        assignWorker(stage.id, workerB.id)
        mockMvc.post("/api/v1/projects/${project.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            header("Idempotency-Key", key)
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(payload)
        }.andExpect { status { isNotFound() } }

        // Expired Idempotency-Key can be reused with a new payload
        val expiredKey = "mr-expired-001"
        val now = clock.instant()
        idempotencyRecordRepository.save(
            IdempotencyRecordEntity(
                userId = supervisorA.id,
                idempotencyKey = expiredKey,
                endpoint = "POST /api/v1/projects/${project.id}/material-requests",
                requestHash = "old-hash-from-yesterday",
                responseStatus = 201,
                responseBody = "{}",
                expiresAt = now.minusSeconds(5),
                createdAt = now.minusSeconds(90_000)
            )
        )

        val supervisorAToken = login(supervisorA.username)
        val notificationsBefore = notificationRepository.count()
        mockMvc.post("/api/v1/projects/${project.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            header("Idempotency-Key", expiredKey)
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(CreateMaterialRequestRequest(itemName = "Tasma malarska"))
        }.andExpect {
            status { isCreated() }
            jsonPath("$.itemName") { value("Tasma malarska") }
        }
        // Self-notification suppressed when supervisor creates request on own project
        assertEquals(notificationsBefore, notificationRepository.count())
    }

    @Test
    fun `concurrent identical POST with same Idempotency-Key creates exactly one material request`() {
        val (project, stage) = saveProjectWithMainStage("Concurrent Materials", supervisorA.id, ProjectStatus.IN_PROGRESS)
        assignWorker(stage.id, workerA.id)

        val workerAToken = login(workerA.username)
        val key = "concurrent-mr-key"
        val bodyJson = objectMapper.writeValueAsString(CreateMaterialRequestRequest(itemName = "Klej C2TE", quantityNote = "5 workow"))

        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)

        val responses = try {
            val tasks = (1..2).map {
                executor.submit(Callable {
                    ready.countDown()
                    assertTrue(start.await(5, TimeUnit.SECONDS))
                    mockMvc.post("/api/v1/projects/${project.id}/material-requests") {
                        header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
                        header("Idempotency-Key", key)
                        contentType = MediaType.APPLICATION_JSON
                        content = bodyJson
                    }.andReturn().response
                })
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS))
            start.countDown()
            tasks.map { it.get(10, TimeUnit.SECONDS) }
        } finally {
            executor.shutdownNow()
        }

        assertEquals(listOf(201, 201), responses.map { it.status })
        val ids = responses.map { objectMapper.readValue(it.contentAsString, MaterialRequestResponse::class.java).id }.toSet()
        assertEquals(1, ids.size)
        assertEquals(1, materialRequestRepository.count())
        assertEquals(1, notificationRepository.count())
    }

    @Test
    fun `updateStatus transitions OPEN to PREPARED and RESOLVED, notifies requester, and rejects invalid transitions`() {
        val (project, stage) = saveProjectWithMainStage("Tile Work", supervisorA.id, ProjectStatus.IN_PROGRESS)
        assignWorker(stage.id, workerA.id)

        val workerAToken = login(workerA.username)
        val supervisorAToken = login(supervisorA.username)

        val createdBody = mockMvc.post("/api/v1/projects/${project.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(CreateMaterialRequestRequest(itemName = "Fuga szara"))
        }.andExpect { status { isCreated() } }.andReturn().response.contentAsString
        val created = objectMapper.readValue(createdBody, MaterialRequestResponse::class.java)

        // WORKER cannot update status -> 403
        mockMvc.patch("/api/v1/projects/${project.id}/material-requests/${created.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateMaterialRequestStatusRequest(MaterialRequestStatus.PREPARED))
        }.andExpect { status { isForbidden() } }

        // OPEN -> PREPARED by supervisorA
        mockMvc.patch("/api/v1/projects/${project.id}/material-requests/${created.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateMaterialRequestStatusRequest(MaterialRequestStatus.PREPARED))
        }.andExpect {
            status { isOk() }
            jsonPath("$.status") { value(MaterialRequestStatus.PREPARED.name) }
            jsonPath("$.resolvedAt") { value(null) }
            jsonPath("$.resolvedById") { value(null) }
        }

        // PREPARED -> OPEN is forbidden -> 409
        mockMvc.patch("/api/v1/projects/${project.id}/material-requests/${created.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateMaterialRequestStatusRequest(MaterialRequestStatus.OPEN))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(MaterialRequestErrorCodes.INVALID_MATERIAL_REQUEST_TRANSITION) }
        }

        // PREPARED -> RESOLVED sets resolvedAt & resolvedById and notifies workerA
        val resolvedBody = mockMvc.patch("/api/v1/projects/${project.id}/material-requests/${created.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateMaterialRequestStatusRequest(MaterialRequestStatus.RESOLVED))
        }.andExpect {
            status { isOk() }
            jsonPath("$.status") { value(MaterialRequestStatus.RESOLVED.name) }
            jsonPath("$.resolvedById") { value(supervisorA.id.toString()) }
        }.andReturn().response.contentAsString

        val resolved = objectMapper.readValue(resolvedBody, MaterialRequestResponse::class.java)
        assertNotNull(resolved.resolvedAt)

        // RESOLVED is terminal -> 409
        mockMvc.patch("/api/v1/projects/${project.id}/material-requests/${created.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateMaterialRequestStatusRequest(MaterialRequestStatus.PREPARED))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(MaterialRequestErrorCodes.INVALID_MATERIAL_REQUEST_TRANSITION) }
        }

        // Worker received 2 MATERIAL_REQUEST_STATUS_CHANGED notifications (PREPARED + RESOLVED)
        val workerNotifications = notificationRepository.findAllByCompanyIdAndRecipientUserIdOrderByCreatedAtDesc(testCompany.id, workerA.id)
        assertEquals(2, workerNotifications.size)
        assertTrue(workerNotifications.all { it.type == NotificationType.MATERIAL_REQUEST_STATUS_CHANGED })
    }

    @Test
    fun `enforces list filtering, RBAC, BOLA, cross-project IDOR, and CLOSED immutability`() {
        val (privateProject, privateStage) = saveProjectWithMainStage("Private Job", supervisorA.id, ProjectStatus.IN_PROGRESS)
        val (poolProject, poolStage) = saveProjectWithMainStage("Pool Job", supervisorA.id, ProjectStatus.PLANNED)
        val (closedProject, _) = saveProjectWithMainStage("Closed Job", supervisorA.id, ProjectStatus.CLOSED)
        assignWorker(privateStage.id, workerA.id)

        val adminToken = login(admin.username)
        val supervisorAToken = login(supervisorA.username)
        val supervisorBToken = login(supervisorB.username)
        val workerAToken = login(workerA.username)
        val workerBToken = login(workerB.username)

        // Create two requests on privateProject (one OPEN, one RESOLVED)
        val req1Body = mockMvc.post("/api/v1/projects/${privateProject.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(CreateMaterialRequestRequest(itemName = "Silikon"))
        }.andExpect { status { isCreated() } }.andReturn().response.contentAsString
        val req1 = objectMapper.readValue(req1Body, MaterialRequestResponse::class.java)

        mockMvc.post("/api/v1/projects/${privateProject.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(CreateMaterialRequestRequest(itemName = "Grunt"))
        }.andExpect { status { isCreated() } }

        mockMvc.patch("/api/v1/projects/${privateProject.id}/material-requests/${req1.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateMaterialRequestStatusRequest(MaterialRequestStatus.RESOLVED))
        }.andExpect { status { isOk() } }

        // List all vs filter by status=OPEN
        mockMvc.get("/api/v1/projects/${privateProject.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(2) }
        }

        mockMvc.get("/api/v1/projects/${privateProject.id}/material-requests?status=OPEN") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(1) }
            jsonPath("$.content[0].itemName") { value("Grunt") }
        }

        // BOLA: workerB & supervisorB cannot see privateProject -> 404
        mockMvc.get("/api/v1/projects/${privateProject.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerBToken")
        }.andExpect { status { isNotFound() } }

        mockMvc.post("/api/v1/projects/${privateProject.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerBToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(CreateMaterialRequestRequest(itemName = "Leak"))
        }.andExpect { status { isNotFound() } }

        mockMvc.patch("/api/v1/projects/${privateProject.id}/material-requests/${req1.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorBToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateMaterialRequestStatusRequest(MaterialRequestStatus.RESOLVED))
        }.andExpect { status { isNotFound() } }

        // POOL project: unassigned workerA & unassigned supervisorB get 403 on GET, POST, PATCH
        mockMvc.get("/api/v1/projects/${poolProject.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect { status { isForbidden() } }

        mockMvc.post("/api/v1/projects/${poolProject.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(CreateMaterialRequestRequest(itemName = "Unauthorized"))
        }.andExpect { status { isForbidden() } }

        mockMvc.get("/api/v1/projects/${poolProject.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorBToken")
        }.andExpect { status { isForbidden() } }

        mockMvc.post("/api/v1/projects/${poolProject.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorBToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(CreateMaterialRequestRequest(itemName = "Unauthorized sup"))
        }.andExpect { status { isForbidden() } }

        mockMvc.patch("/api/v1/projects/${poolProject.id}/material-requests/${req1.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorBToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateMaterialRequestStatusRequest(MaterialRequestStatus.RESOLVED))
        }.andExpect { status { isForbidden() } }

        // Cross-project stageId IDOR on POST -> 404 STAGE_NOT_FOUND
        mockMvc.post("/api/v1/projects/${privateProject.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(CreateMaterialRequestRequest(itemName = "Bad stage", stageId = poolStage.id))
        }.andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value(ProjectErrorCodes.STAGE_NOT_FOUND) }
        }

        // Cross-project requestId IDOR on PATCH -> 404 MATERIAL_REQUEST_NOT_FOUND
        mockMvc.patch("/api/v1/projects/${poolProject.id}/material-requests/${req1.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateMaterialRequestStatusRequest(MaterialRequestStatus.RESOLVED))
        }.andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value(MaterialRequestErrorCodes.MATERIAL_REQUEST_NOT_FOUND) }
        }

        // CLOSED project blocks POST & PATCH (409 PROJECT_CLOSED) while GET returns 200 for ADMIN
        mockMvc.get("/api/v1/projects/${closedProject.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect { status { isOk() } }

        mockMvc.post("/api/v1/projects/${closedProject.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(CreateMaterialRequestRequest(itemName = "After close"))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.PROJECT_CLOSED) }
        }

        mockMvc.patch("/api/v1/projects/${closedProject.id}/material-requests/${req1.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateMaterialRequestStatusRequest(MaterialRequestStatus.RESOLVED))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.PROJECT_CLOSED) }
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
                address = "ul. Materialowa 5",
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

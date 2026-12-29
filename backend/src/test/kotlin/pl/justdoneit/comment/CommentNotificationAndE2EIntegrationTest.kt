package pl.justdoneit.comment

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.mock.web.MockMultipartFile
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.multipart
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import pl.justdoneit.IntegrationTestBase
import pl.justdoneit.company.CompanyEntity
import pl.justdoneit.attachment.AttachmentResponse
import pl.justdoneit.attachment.AttachmentType
import pl.justdoneit.attachment.StorageProperties
import pl.justdoneit.auth.AuthTokenResponse
import pl.justdoneit.auth.LoginRateLimiter
import pl.justdoneit.auth.LoginRequest
import pl.justdoneit.auth.UserAuthStateCache
import pl.justdoneit.materialrequest.CreateMaterialRequestRequest
import pl.justdoneit.materialrequest.MaterialRequestResponse
import pl.justdoneit.materialrequest.MaterialRequestStatus
import pl.justdoneit.materialrequest.UpdateMaterialRequestStatusRequest
import pl.justdoneit.notification.NotificationErrorCodes
import pl.justdoneit.notification.NotificationListResponse
import pl.justdoneit.notification.NotificationPublisher
import pl.justdoneit.notification.NotificationRepository
import pl.justdoneit.notification.NotificationType
import pl.justdoneit.project.AssignUsersRequest
import pl.justdoneit.project.ChangeProjectStatusRequest
import pl.justdoneit.project.CompleteStageRequest
import pl.justdoneit.project.CreateProjectRequest
import pl.justdoneit.project.ProjectDetailsResponse
import pl.justdoneit.project.ProjectErrorCodes
import pl.justdoneit.project.ProjectRepository
import pl.justdoneit.project.ProjectStatus
import pl.justdoneit.project.UpdateProjectRequest
import pl.justdoneit.project.stage.StageStatus
import pl.justdoneit.shared.ErrorCodes
import pl.justdoneit.shared.IdempotencyRecordCleanupJob
import pl.justdoneit.shared.IdempotencyRecordEntity
import pl.justdoneit.shared.IdempotencyRecordRepository
import pl.justdoneit.shared.UserRole
import pl.justdoneit.user.UpdateUserRequest
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserRepository
import tools.jackson.databind.ObjectMapper
import java.nio.file.Path
import java.time.Clock
import java.time.temporal.ChronoUnit

class CommentNotificationAndE2EIntegrationTest : IntegrationTestBase() {

    companion object {
        private const val PASSWORD = "StrongPassword123!"
        private val VALID_PNG = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        )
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
    private lateinit var projectCommentRepository: ProjectCommentRepository

    @Autowired
    private lateinit var notificationRepository: NotificationRepository

    @Autowired
    private lateinit var notificationPublisher: NotificationPublisher

    @Autowired
    private lateinit var idempotencyRecordRepository: IdempotencyRecordRepository

    @Autowired
    private lateinit var idempotencyRecordCleanupJob: IdempotencyRecordCleanupJob

    @Autowired
    private lateinit var storageProperties: StorageProperties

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
    private lateinit var workerA: UserEntity
    private lateinit var workerB: UserEntity

    private lateinit var testCompany: CompanyEntity

    @BeforeEach
    fun setUp() {
        loginRateLimiter.clear()
        userAuthStateCache.evictAll()
        resetDatabase()
        testCompany = ensureTestCompany()
        Path.of(storageProperties.rootPath).toFile().listFiles()?.forEach { it.deleteRecursively() }

        val encoded = checkNotNull(passwordEncoder.encode(PASSWORD))
        val now = clock.instant()

        admin = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "admin_cm", fullName = "Szef", phone = "+48500600001", specialization = "admin", role = UserRole.ADMIN, passwordHash = encoded, createdAt = now)
        )
        supervisorA = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "sup_a_cm", fullName = "Brygadzista A", phone = "+48500600002", specialization = "brygadzista", role = UserRole.SUPERVISOR, passwordHash = encoded, createdAt = now)
        )
        workerA = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "worker_a_cm", fullName = "Pracownik A", phone = "+48500600003", specialization = "glazurnik", role = UserRole.WORKER, passwordHash = encoded, createdAt = now)
        )
        workerB = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "worker_b_cm", fullName = "Pracownik B", phone = "+48500600004", specialization = "hydraulik", role = UserRole.WORKER, passwordHash = encoded, createdAt = now)
        )
    }

    @Test
    fun `full construction site end-to-end flow from project creation to closure and immutability`() {
        val adminToken = login(admin.username)
        val supervisorToken = login(supervisorA.username)
        val workerAToken = login(workerA.username)
        val workerBToken = login(workerB.username)

        // 1. ADMIN creates project -> PLANNED, appears in POOL
        val createdProjectJson = mockMvc.post("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateProjectRequest(
                    title = "Remont lazienki ul. Lipowa 4",
                    address = "ul. Lipowa 4, Krakow",
                    description = "Skucie plytek i nowa glazura",
                    supervisorId = supervisorA.id,
                    toolsToBring = listOf("mlotowiertarka", "poziomica")
                )
            )
        }.andExpect {
            status { isCreated() }
            jsonPath("$.status") { value(ProjectStatus.PLANNED.name) }
            jsonPath("$.supervisorFullName") { value("Brygadzista A") }
            jsonPath("$.createdByFullName") { value("Szef") }
        }.andReturn().response.contentAsString

        val project = objectMapper.readValue(createdProjectJson, ProjectDetailsResponse::class.java)
        val mainStage = project.stages.single()

        // WORKER A viewing POOL card gets supervisorFullName, mainStageId, and counters without /users access
        mockMvc.get("/api/v1/projects?view=POOL") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.content[0].supervisorFullName") { value("Brygadzista A") }
            jsonPath("$.content[0].mainStageId") { value(mainStage.id.toString()) }
            jsonPath("$.content[0].activeAssignmentsCount") { value(0) }
            jsonPath("$.content[0].openMaterialRequestsCount") { value(0) }
        }

        // Unassigned worker on POOL cannot read/post comments -> 403
        mockMvc.get("/api/v1/projects/${project.id}/comments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect { status { isForbidden() } }

        // 2. WORKER A claims main stage from POOL & starts work -> project moves PLANNED -> IN_PROGRESS
        mockMvc.post("/api/v1/projects/${project.id}/stages/${mainStage.id}/claim") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.userFullName") { value("Pracownik A") }
            jsonPath("$.userSpecialization") { value("glazurnik") }
        }

        mockMvc.post("/api/v1/projects/${project.id}/stages/${mainStage.id}/start") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.status") { value(StageStatus.IN_PROGRESS.name) }
        }
        assertEquals(ProjectStatus.IN_PROGRESS, projectRepository.findById(project.id).orElseThrow().status)

        // 3. WORKER A reports material shortage with Idempotency-Key
        val mrBody = mockMvc.post("/api/v1/projects/${project.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            header("Idempotency-Key", "e2e-mr-1")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateMaterialRequestRequest(itemName = "Worki na gruz", quantityNote = "15 szt.", stageId = mainStage.id)
            )
        }.andExpect {
            status { isCreated() }
            jsonPath("$.requestedByFullName") { value("Pracownik A") }
            jsonPath("$.targetSupervisorFullName") { value("Brygadzista A") }
        }.andReturn().response.contentAsString
        val materialRequest = objectMapper.readValue(mrBody, MaterialRequestResponse::class.java)

        // ACTIVE card now reflects activeAssignmentsCount = 1 and openMaterialRequestsCount = 1
        mockMvc.get("/api/v1/projects?view=ACTIVE") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.content[0].activeAssignmentsCount") { value(1) }
            jsonPath("$.content[0].openMaterialRequestsCount") { value(1) }
        }

        // 4. SUPERVISOR A checks notifications (unreadCount=1), marks it read, updates material request, and posts comment
        val supNotifBody = mockMvc.get("/api/v1/notifications") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.unreadCount") { value(1) }
            jsonPath("$.items[0].type") { value(NotificationType.MATERIAL_REQUEST_CREATED.name) }
        }.andReturn().response.contentAsString
        val supNotif = objectMapper.readValue(supNotifBody, NotificationListResponse::class.java).items.single()

        mockMvc.post("/api/v1/notifications/${supNotif.id}/read") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.isRead") { value(true) }
            jsonPath("$.readAt") { isNotEmpty() }
        }

        mockMvc.patch("/api/v1/projects/${project.id}/material-requests/${materialRequest.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateMaterialRequestStatusRequest(MaterialRequestStatus.PREPARED))
        }.andExpect { status { isOk() } }

        mockMvc.patch("/api/v1/projects/${project.id}/material-requests/${materialRequest.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateMaterialRequestStatusRequest(MaterialRequestStatus.RESOLVED))
        }.andExpect {
            status { isOk() }
            jsonPath("$.resolvedByFullName") { value("Brygadzista A") }
        }

        // After resolving, openMaterialRequestsCount drops back to 0
        mockMvc.get("/api/v1/projects?view=ACTIVE") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.content[0].openMaterialRequestsCount") { value(0) }
        }

        val commentBody = mockMvc.post("/api/v1/projects/${project.id}/comments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
            header("Idempotency-Key", "e2e-comment-1")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(CreateProjectCommentRequest("Worki dowiezione na klatke"))
        }.andExpect {
            status { isCreated() }
            jsonPath("$.content") { value("Worki dowiezione na klatke") }
            jsonPath("$.authorFullName") { value("Brygadzista A") }
        }.andReturn().response.contentAsString
        val comment = objectMapper.readValue(commentBody, ProjectCommentResponse::class.java)

        // Idempotent comment replay returns exact same ID, mismatched payload -> 409
        val replayBody = mockMvc.post("/api/v1/projects/${project.id}/comments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
            header("Idempotency-Key", "e2e-comment-1")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(CreateProjectCommentRequest("Worki dowiezione na klatke"))
        }.andExpect { status { isCreated() } }.andReturn().response.contentAsString
        assertEquals(comment.id, objectMapper.readValue(replayBody, ProjectCommentResponse::class.java).id)
        assertEquals(1, projectCommentRepository.count())

        mockMvc.post("/api/v1/projects/${project.id}/comments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
            header("Idempotency-Key", "e2e-comment-1")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(CreateProjectCommentRequest("Inna tresc"))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ErrorCodes.IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_PAYLOAD) }
        }

        // BOLA: unassigned workerB gets 404 on private project comments
        mockMvc.get("/api/v1/projects/${project.id}/comments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerBToken")
        }.andExpect { status { isNotFound() } }

        // 5. WORKER A sees 2 unread notifications, marks all read, uploads stage photo, completes stage -> COMPLETED
        mockMvc.get("/api/v1/notifications?unreadOnly=true") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.unreadCount") { value(2) }
            jsonPath("$.items.length()") { value(2) }
        }

        mockMvc.post("/api/v1/notifications/read-all") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect { status { isNoContent() } }

        mockMvc.get("/api/v1/notifications?unreadOnly=true") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.unreadCount") { value(0) }
            jsonPath("$.items.length()") { value(0) }
        }

        val photoBody = mockMvc.multipart("/api/v1/projects/${project.id}/attachments") {
            file(MockMultipartFile("file", "efekt_koncowy.png", "image/png", VALID_PNG))
            param("type", AttachmentType.STAGE_PHOTO.name)
            param("stageId", mainStage.id.toString())
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isCreated() }
            jsonPath("$.uploadedByFullName") { value("Pracownik A") }
        }.andReturn().response.contentAsString
        val photo = objectMapper.readValue(photoBody, AttachmentResponse::class.java)

        mockMvc.post("/api/v1/projects/${project.id}/stages/${mainStage.id}/complete") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(CompleteStageRequest("Lazienka gotowa do odbioru"))
        }.andExpect { status { isOk() } }
        assertEquals(ProjectStatus.COMPLETED, projectRepository.findById(project.id).orElseThrow().status)

        // 6. SUPERVISOR A closes project -> CLOSED blocks all mutations (including comments & attachments), GET still works
        mockMvc.patch("/api/v1/projects/${project.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangeProjectStatusRequest(status = ProjectStatus.CLOSED, closureReason = "Odbior bez uwag")
            )
        }.andExpect {
            status { isOk() }
            jsonPath("$.status") { value(ProjectStatus.CLOSED.name) }
            jsonPath("$.closedByFullName") { value("Brygadzista A") }
        }

        mockMvc.post("/api/v1/projects/${project.id}/comments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(CreateProjectCommentRequest("Po zamknieciu"))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.PROJECT_CLOSED) }
        }

        mockMvc.delete("/api/v1/projects/${project.id}/attachments/${photo.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.PROJECT_CLOSED) }
        }

        mockMvc.get("/api/v1/projects/${project.id}/comments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(1) }
        }
    }

    @Test
    fun `notifications enforce strict per-user BOLA isolation and idempotent read`() {
        val notifA = notificationPublisher.publish(
            companyId = testCompany.id,
            recipientUserId = workerA.id,
            type = NotificationType.STAGE_ASSIGNED,
            title = "Assigned",
            body = "You were assigned to stage 1"
        )
        val notifB = notificationPublisher.publish(
            companyId = testCompany.id,
            recipientUserId = workerB.id,
            type = NotificationType.PROJECT_CLOSED,
            title = "Closed",
            body = "Project closed"
        )

        val workerAToken = login(workerA.username)
        val workerBToken = login(workerB.username)

        // workerA cannot mark workerB's notification as read -> 404 NOTIFICATION_NOT_FOUND
        mockMvc.post("/api/v1/notifications/${notifB.id}/read") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value(NotificationErrorCodes.NOTIFICATION_NOT_FOUND) }
        }

        // Idempotent read for own notification preserves original readAt
        mockMvc.post("/api/v1/notifications/${notifA.id}/read") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect { status { isOk() } }
        val firstReadAt = notificationRepository.findById(notifA.id).orElseThrow().readAt
        assertNotNull(firstReadAt)

        mockMvc.post("/api/v1/notifications/${notifA.id}/read") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect { status { isOk() } }
        assertEquals(firstReadAt, notificationRepository.findById(notifA.id).orElseThrow().readAt)

        // workerA's read-all does not affect workerB's unread notification
        mockMvc.post("/api/v1/notifications/read-all") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect { status { isNoContent() } }

        mockMvc.get("/api/v1/notifications") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerBToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.unreadCount") { value(1) }
            jsonPath("$.items[0].id") { value(notifB.id.toString()) }
        }
    }

    @Test
    fun `purges only expired idempotency records`() {
        val now = clock.instant()
        val expired = idempotencyRecordRepository.save(
            IdempotencyRecordEntity(
                userId = workerA.id,
                idempotencyKey = "expired-key",
                endpoint = "POST /api/v1/projects/test/comments",
                requestHash = "hash-1",
                responseStatus = 201,
                responseBody = "{}",
                expiresAt = now.minus(1, ChronoUnit.HOURS),
                createdAt = now.minus(25, ChronoUnit.HOURS)
            )
        )
        val active = idempotencyRecordRepository.save(
            IdempotencyRecordEntity(
                userId = workerA.id,
                idempotencyKey = "active-key",
                endpoint = "POST /api/v1/projects/test/comments",
                requestHash = "hash-2",
                responseStatus = 201,
                responseBody = "{}",
                expiresAt = now.plus(12, ChronoUnit.HOURS),
                createdAt = now.minus(12, ChronoUnit.HOURS)
            )
        )

        idempotencyRecordCleanupJob.purgeExpiredRecords()

        assertNull(idempotencyRecordRepository.findById(expired.id).orElse(null))
        assertNotNull(idempotencyRecordRepository.findById(active.id).orElse(null))
    }

    @Test
    fun `emits STAGE_ASSIGNED, SUPERVISOR_CHANGED, and PROJECT_CLOSED notifications and prevents pre-deactivation JWT resurrection`() {
        val supervisorB = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "sup_b_cm",
                fullName = "Brygadzista B",
                phone = "+48500600009",
                specialization = "brygadzista",
                role = UserRole.SUPERVISOR,
                passwordHash = checkNotNull(passwordEncoder.encode(PASSWORD)),
                createdAt = clock.instant()
            )
        )
        val adminToken = login(admin.username)
        val workerAToken = login(workerA.username)

        // 1. Create project & assign workerA -> emits STAGE_ASSIGNED to workerA
        val projectJson = mockMvc.post("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateProjectRequest(
                    title = "Biuro Centrum",
                    address = "ul. Rynkowa 1",
                    description = "Malowanie",
                    supervisorId = supervisorA.id
                )
            )
        }.andExpect { status { isCreated() } }.andReturn().response.contentAsString
        val project = objectMapper.readValue(projectJson, ProjectDetailsResponse::class.java)
        val stageId = project.stages.single().id

        mockMvc.post("/api/v1/projects/${project.id}/stages/$stageId/assignments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(AssignUsersRequest(listOf(workerA.id)))
        }.andExpect { status { isOk() } }

        val workerStageNotifs = notificationRepository.findAllByCompanyIdAndRecipientUserIdOrderByCreatedAtDesc(testCompany.id, workerA.id)
        assertEquals(1, workerStageNotifs.size)
        assertEquals(NotificationType.STAGE_ASSIGNED, workerStageNotifs[0].type)

        // 2. Change supervisor -> emits SUPERVISOR_CHANGED to both supervisorA and supervisorB
        mockMvc.patch("/api/v1/projects/${project.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateProjectRequest(supervisorId = supervisorB.id))
        }.andExpect { status { isOk() } }

        assertEquals(
            NotificationType.SUPERVISOR_CHANGED,
            notificationRepository.findAllByCompanyIdAndRecipientUserIdOrderByCreatedAtDesc(testCompany.id, supervisorA.id).single().type
        )
        assertEquals(
            NotificationType.SUPERVISOR_CHANGED,
            notificationRepository.findAllByCompanyIdAndRecipientUserIdOrderByCreatedAtDesc(testCompany.id, supervisorB.id).single().type
        )

        // 3. Close project -> emits PROJECT_CLOSED to workerA and current supervisorB
        mockMvc.patch("/api/v1/projects/${project.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangeProjectStatusRequest(status = ProjectStatus.CLOSED, closureReason = "Finished")
            )
        }.andExpect { status { isOk() } }

        assertEquals(
            NotificationType.PROJECT_CLOSED,
            notificationRepository.findAllByCompanyIdAndRecipientUserIdOrderByCreatedAtDesc(testCompany.id, workerA.id).first().type
        )
        assertEquals(
            NotificationType.PROJECT_CLOSED,
            notificationRepository.findAllByCompanyIdAndRecipientUserIdOrderByCreatedAtDesc(testCompany.id, supervisorB.id).first().type
        )

        // 4. Deactivate then reactivate workerA -> pre-deactivation JWT remains permanently invalid (401)
        mockMvc.patch("/api/v1/users/${workerA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateUserRequest(isActive = false))
        }.andExpect { status { isOk() } }

        mockMvc.patch("/api/v1/users/${workerA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateUserRequest(isActive = true))
        }.andExpect { status { isOk() } }

        mockMvc.get("/api/v1/me") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `listProjects masks openMaterialRequestsCount on POOL for unassigned worker but exposes it to supervisor and admin`() {
        val adminToken = login(admin.username)
        val supervisorToken = login(supervisorA.username)
        val workerAToken = login(workerA.username)

        val createdJson = mockMvc.post("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateProjectRequest(
                    title = "Pool project with supervisor material request",
                    address = "ul. Klonowa 1",
                    description = "Waiting for crew",
                    supervisorId = supervisorA.id
                )
            )
        }.andExpect { status { isCreated() } }.andReturn().response.contentAsString
        val project = objectMapper.readValue(createdJson, ProjectDetailsResponse::class.java)

        // Supervisor creates an OPEN material request while project is still in POOL (0 active assignments)
        mockMvc.post("/api/v1/projects/${project.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateMaterialRequestRequest(itemName = "Grunt", quantityNote = "2 wiadra")
            )
        }.andExpect { status { isCreated() } }

        // Unassigned worker viewing POOL sees openMaterialRequestsCount = 0
        mockMvc.get("/api/v1/projects?view=POOL") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.content[0].id") { value(project.id.toString()) }
            jsonPath("$.content[0].openMaterialRequestsCount") { value(0) }
        }

        // Assigned supervisor and ADMIN see openMaterialRequestsCount = 1
        mockMvc.get("/api/v1/projects?view=POOL") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.content[0].openMaterialRequestsCount") { value(1) }
        }
        mockMvc.get("/api/v1/projects?view=POOL") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.content[0].openMaterialRequestsCount") { value(1) }
        }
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

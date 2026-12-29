package pl.justdoneit.shared

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.mock.web.MockMultipartFile
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.multipart
import org.springframework.test.web.servlet.options
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import pl.justdoneit.IntegrationTestBase
import pl.justdoneit.attachment.AttachmentEntity
import pl.justdoneit.attachment.AttachmentRepository
import pl.justdoneit.attachment.AttachmentType
import pl.justdoneit.attachment.StorageProperties
import pl.justdoneit.auth.AuthTokenResponse
import pl.justdoneit.auth.LoginRateLimiter
import pl.justdoneit.auth.LoginRequest
import pl.justdoneit.auth.UserAuthStateCache
import pl.justdoneit.company.CompanyEntity
import pl.justdoneit.notification.NotificationEntity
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
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserRepository
import tools.jackson.databind.ObjectMapper
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID

@TestPropertySource(
    properties = [
        "app.cors.allowed-origins=http://localhost:5173"
    ]
)
class OfflineSyncReadinessIntegrationTest : IntegrationTestBase() {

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
    private lateinit var attachmentRepository: AttachmentRepository

    @Autowired
    private lateinit var notificationRepository: NotificationRepository

    @Autowired
    private lateinit var idempotencyRecordRepository: IdempotencyRecordRepository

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

    private lateinit var companyA: CompanyEntity
    private lateinit var companyB: CompanyEntity
    private lateinit var adminA: UserEntity
    private lateinit var supervisorA: UserEntity
    private lateinit var workerA: UserEntity
    private lateinit var adminB: UserEntity

    @BeforeEach
    fun setUp() {
        resetDatabase()
        loginRateLimiter.clear()
        userAuthStateCache.evictAll()
        val storageRoot = Path.of(storageProperties.rootPath)
        if (Files.exists(storageRoot)) {
            storageRoot.toFile().deleteRecursively()
        }
        Files.createDirectories(storageRoot)

        companyA = ensureTestCompany("justdoneit", "JustDoneIt")
        companyB = ensureTestCompany("budmax", "BudMax")

        val hash = checkNotNull(passwordEncoder.encode(PASSWORD))
        adminA = saveUser(companyA, "admin.a", UserRole.ADMIN, hash)
        supervisorA = saveUser(companyA, "super.a", UserRole.SUPERVISOR, hash)
        workerA = saveUser(companyA, "worker.a", UserRole.WORKER, hash)
        adminB = saveUser(companyB, "admin.b", UserRole.ADMIN, hash)
    }

    @Test
    fun `delta sync updatedSince and serverTime track project and child entity mutations with tenant isolation`() {
        val t0 = clock.instant().minus(Duration.ofHours(2))
        val oldProject = saveProject(companyA, supervisorA, "Old Project", updatedAt = t0)
        val oldProjectB = saveProject(companyB, adminB, "Other Tenant Project", updatedAt = clock.instant())
        val (freshProject, freshStage) = saveProjectWithStage(companyA, supervisorA, workerA, "Fresh Project", t0)

        val adminAToken = login(companyA.slug, adminA.username)

        // First sync captures serverTime cursor
        val initialResult = mockMvc.get("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
        }.andExpect {
            status { isOk() }
            header { exists(HttpPreconditions.SERVER_TIME_HEADER) }
        }.andReturn()
        val cursor1 = Instant.parse(initialResult.response.getHeader(HttpPreconditions.SERVER_TIME_HEADER))
        val initialJson = objectMapper.readTree(initialResult.response.contentAsString)
        assertEquals(2, initialJson.get("totalElements").asInt())
        assertEquals(cursor1, Instant.parse(initialJson.get("serverTime").asString()))

        // Nothing updated since cursor1
        val emptyDelta = mockMvc.get("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            param("updatedSince", cursor1.toString())
        }.andExpect {
            status { isOk() }
        }.andReturn()
        assertEquals(0, objectMapper.readTree(emptyDelta.response.contentAsString).get("totalElements").asInt())

        // Mutating comment bumps parent project's updatedAt so delta sync returns freshProject only
        mockMvc.post("/api/v1/projects/${freshProject.id}/comments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            contentType = MediaType.APPLICATION_JSON
            content = """{"content":"Check concrete moisture"}"""
        }.andExpect {
            status { isCreated() }
            jsonPath("$.updatedAt") { exists() }
        }

        val afterComment = mockMvc.get("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            param("updatedSince", cursor1.toString())
        }.andExpect {
            status { isOk() }
        }.andReturn()
        val afterCommentJson = objectMapper.readTree(afterComment.response.contentAsString)
        assertEquals(1, afterCommentJson.get("totalElements").asInt())
        assertEquals(freshProject.id.toString(), afterCommentJson.get("content").get(0).get("id").asString())
        assertNotEquals(oldProject.id.toString(), afterCommentJson.get("content").get(0).get("id").asString())
        assertNotEquals(oldProjectB.id.toString(), afterCommentJson.get("content").get(0).get("id").asString())

        // Invalid updatedSince format returns 400
        mockMvc.get("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            param("updatedSince", "not-an-instant")
        }.andExpect {
            status { isBadRequest() }
        }

        // Out-of-range updatedSince instant returns 400 VALIDATION_ERROR (never 500 TIMESTAMPTZ overflow)
        mockMvc.get("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            param("updatedSince", "+999999999-12-31T23:59:59Z")
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value(ErrorCodes.VALIDATION_ERROR) }
        }

        // Exact inclusive boundary (updatedAt == updatedSince) includes the row
        val exactUpdatedAt = projectRepository.findById(freshProject.id).orElseThrow().updatedAt
        mockMvc.get("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            param("updatedSince", exactUpdatedAt.toString())
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(1) }
            jsonPath("$.content[0].id") { value(freshProject.id.toString()) }
        }

        // Material request creation bumps parent project's updatedAt and returns updatedAt
        val cursor2 = Instant.parse(afterComment.response.getHeader(HttpPreconditions.SERVER_TIME_HEADER))
        mockMvc.post("/api/v1/projects/${freshProject.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            contentType = MediaType.APPLICATION_JSON
            content = """{"itemName":"Tile adhesive","quantityNote":"5 bags","stageId":"${freshStage.id}"}"""
        }.andExpect {
            status { isCreated() }
            jsonPath("$.updatedAt") { exists() }
        }

        val afterMaterial = mockMvc.get("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            param("updatedSince", cursor2.toString())
        }.andExpect {
            status { isOk() }
        }.andReturn()
        assertEquals(1, objectMapper.readTree(afterMaterial.response.contentAsString).get("totalElements").asInt())
    }

    @Test
    fun `notifications delta sync returns serverTime, tracks markAsRead and read-all, and keeps total unreadCount`() {
        val t0 = clock.instant().minus(Duration.ofHours(2))
        val oldRead = notificationRepository.save(
            NotificationEntity(
                companyId = companyA.id,
                recipientUserId = workerA.id,
                type = NotificationType.STAGE_ASSIGNED,
                title = "Old read",
                body = "Already read",
                isRead = true,
                readAt = t0.plusSeconds(60),
                createdAt = t0,
                updatedAt = t0.plusSeconds(60)
            )
        )
        val oldUnread = notificationRepository.save(
            NotificationEntity(
                companyId = companyA.id,
                recipientUserId = workerA.id,
                type = NotificationType.STAGE_ASSIGNED,
                title = "Old unread",
                body = "Still unread",
                createdAt = t0,
                updatedAt = t0
            )
        )

        val workerToken = login(companyA.slug, workerA.username)
        val cursor1 = Instant.parse(
            mockMvc.get("/api/v1/notifications") {
                header(HttpHeaders.AUTHORIZATION, "Bearer $workerToken")
            }.andExpect {
                status { isOk() }
                header { exists(HttpPreconditions.SERVER_TIME_HEADER) }
                jsonPath("$.unreadCount") { value(1) }
                jsonPath("$.serverTime") { exists() }
            }.andReturn().response.getHeader(HttpPreconditions.SERVER_TIME_HEADER)
        )

        // Marking oldUnread as read updates its updatedAt -> appears in delta sync, unreadCount is 0
        mockMvc.post("/api/v1/notifications/${oldUnread.id}/read") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.updatedAt") { exists() }
        }

        val deltaAfterRead = mockMvc.get("/api/v1/notifications") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerToken")
            param("updatedSince", cursor1.toString())
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(1) }
            jsonPath("$.unreadCount") { value(0) }
            jsonPath("$.items[0].id") { value(oldUnread.id.toString()) }
        }.andReturn()

        // Create two fresh unread notifications, mark one unreadOnly+updatedSince checks total unreadCount stays accurate
        val cursor2 = Instant.parse(deltaAfterRead.response.getHeader(HttpPreconditions.SERVER_TIME_HEADER))
        notificationRepository.save(
            NotificationEntity(
                companyId = companyA.id,
                recipientUserId = workerA.id,
                type = NotificationType.MATERIAL_REQUEST_STATUS_CHANGED,
                title = "New unread",
                body = "Status updated",
                createdAt = clock.instant(),
                updatedAt = clock.instant()
            )
        )
        notificationRepository.save(
            NotificationEntity(
                companyId = companyA.id,
                recipientUserId = workerA.id,
                type = NotificationType.MATERIAL_REQUEST_STATUS_CHANGED,
                title = "Older unread",
                body = "Before cursor2",
                createdAt = t0.plusSeconds(10),
                updatedAt = t0.plusSeconds(10)
            )
        )

        mockMvc.get("/api/v1/notifications") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerToken")
            param("unreadOnly", "true")
            param("updatedSince", cursor2.toString())
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(1) }
            // Total unread across whole inbox is 2, not just the 1 in the delta window
            jsonPath("$.unreadCount") { value(2) }
        }

        // Out-of-range updatedSince on notifications returns 400 (never 500)
        mockMvc.get("/api/v1/notifications") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerToken")
            param("updatedSince", "+999999999-12-31T23:59:59Z")
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value(ErrorCodes.VALIDATION_ERROR) }
        }

        // read-all updates updatedAt on all previously unread rows
        val cursor3 = clock.instant()
        mockMvc.post("/api/v1/notifications/read-all") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerToken")
        }.andExpect {
            status { isNoContent() }
        }

        val afterReadAll = mockMvc.get("/api/v1/notifications") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerToken")
            param("updatedSince", cursor3.toString())
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(2) }
            jsonPath("$.unreadCount") { value(0) }
        }.andReturn()
        val returnedIds = objectMapper.readTree(afterReadAll.response.contentAsString)
            .get("items").values().map { it.get("id").asString() }.toSet()
        assertFalse(oldRead.id.toString() in returnedIds)
    }

    @Test
    fun `project details and attachment content support ETag 304 without leaking existence cross-tenant`() {
        val (project, stage) = saveProjectWithStage(companyA, supervisorA, workerA, "Tile Bathroom")
        val adminAToken = login(companyA.slug, adminA.username)
        val adminBToken = login(companyB.slug, adminB.username)

        val detailsRes = mockMvc.get("/api/v1/projects/${project.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
        }.andExpect {
            status { isOk() }
            header { string(HttpHeaders.CACHE_CONTROL, HttpPreconditions.PRIVATE_NO_CACHE) }
            header { exists(HttpHeaders.ETAG) }
            header { exists(HttpPreconditions.SERVER_TIME_HEADER) }
            jsonPath("$.version") { value(0) }
            jsonPath("$.stages[0].updatedAt") { exists() }
        }.andReturn()
        val initialEtag = checkNotNull(detailsRes.response.getHeader(HttpHeaders.ETAG))

        // Matching If-None-Match returns 304 Not Modified
        mockMvc.get("/api/v1/projects/${project.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            header(HttpHeaders.IF_NONE_MATCH, initialEtag)
        }.andExpect {
            status { isNotModified() }
            header { string(HttpHeaders.ETAG, initialEtag) }
            header { string(HttpHeaders.CACHE_CONTROL, HttpPreconditions.PRIVATE_NO_CACHE) }
            header { exists(HttpPreconditions.SERVER_TIME_HEADER) }
        }

        // Cross-tenant caller MUST receive 404 even with valid ETag or wildcard *
        mockMvc.get("/api/v1/projects/${project.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
            header(HttpHeaders.IF_NONE_MATCH, "*")
        }.andExpect {
            status { isNotFound() }
        }

        // Editing project bumps ETag so old ETag returns 200 with updated payload
        val patchRes = mockMvc.patch("/api/v1/projects/${project.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            header(HttpHeaders.IF_MATCH, initialEtag)
            contentType = MediaType.APPLICATION_JSON
            content = """{"title":"Tile Bathroom v2"}"""
        }.andExpect {
            status { isOk() }
            jsonPath("$.version") { value(1) }
        }.andReturn()
        val updatedEtag = checkNotNull(patchRes.response.getHeader(HttpHeaders.ETAG))
        assertNotEquals(initialEtag, updatedEtag)

        mockMvc.get("/api/v1/projects/${project.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            header(HttpHeaders.IF_NONE_MATCH, initialEtag)
        }.andExpect {
            status { isOk() }
            header { string(HttpHeaders.ETAG, updatedEtag) }
        }

        // Upload attachment, verify SHA-256 ETag and 304 response
        val uploadRes = mockMvc.multipart("/api/v1/projects/${project.id}/attachments") {
            file(MockMultipartFile("file", "plan.pdf", MediaType.APPLICATION_PDF_VALUE, VALID_PDF))
            param("type", AttachmentType.PLAN_PDF.name)
            param("stageId", stage.id.toString())
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
        }.andExpect {
            status { isCreated() }
            header { exists(HttpHeaders.ETAG) }
            jsonPath("$.contentSha256") { exists() }
            jsonPath("$.updatedAt") { exists() }
        }.andReturn()

        val uploadJson = objectMapper.readTree(uploadRes.response.contentAsString)
        val attachmentId = uploadJson.get("id").asString()
        val contentSha256 = uploadJson.get("contentSha256").asString()
        val attachmentEtag = checkNotNull(uploadRes.response.getHeader(HttpHeaders.ETAG))
        assertEquals("\"sha256-$contentSha256\"", attachmentEtag)

        val downloaded = mockMvc.get("/api/v1/projects/${project.id}/attachments/$attachmentId/content") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
        }.andExpect {
            status { isOk() }
            header { string(HttpHeaders.ETAG, attachmentEtag) }
            header { string(HttpHeaders.CACHE_CONTROL, HttpPreconditions.PRIVATE_NO_CACHE) }
        }.andReturn().response.contentAsByteArray
        assertArrayEquals(VALID_PDF, downloaded)

        mockMvc.get("/api/v1/projects/${project.id}/attachments/$attachmentId/content") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            header(HttpHeaders.IF_NONE_MATCH, attachmentEtag)
        }.andExpect {
            status { isNotModified() }
            header { string(HttpHeaders.ETAG, attachmentEtag) }
            header { string(HttpHeaders.CACHE_CONTROL, HttpPreconditions.PRIVATE_NO_CACHE) }
        }

        // Cross-tenant download with matching ETag MUST return 404, never 304
        mockMvc.get("/api/v1/projects/${project.id}/attachments/$attachmentId/content") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
            header(HttpHeaders.IF_NONE_MATCH, attachmentEtag)
        }.andExpect {
            status { isNotFound() }
        }

        // Legacy attachment with content_sha256 = NULL falls back to "att-<id>" ETag and supports 304
        val legacyAttachment = attachmentRepository.save(
            AttachmentEntity(
                projectId = project.id,
                stageId = stage.id,
                type = AttachmentType.OTHER,
                fileName = "legacy.png",
                mimeType = MediaType.IMAGE_PNG_VALUE,
                fileSizeBytes = VALID_PNG.size.toLong(),
                storageKey = "${companyA.id}/${project.id}/legacy-${UUID.randomUUID()}",
                contentSha256 = null,
                uploadedById = adminA.id,
                createdAt = clock.instant()
            )
        )
        val expectedLegacyEtag = HttpPreconditions.attachmentEtag(legacyAttachment.id, null)
        assertEquals("\"att-${legacyAttachment.id}\"", expectedLegacyEtag)
        mockMvc.get("/api/v1/projects/${project.id}/attachments/${legacyAttachment.id}/content") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            header(HttpHeaders.IF_NONE_MATCH, expectedLegacyEtag)
        }.andExpect {
            status { isNotModified() }
            header { string(HttpHeaders.ETAG, expectedLegacyEtag) }
        }

        // Unassigned worker on a POOL project gets 403 (never 304) even with matching ETag
        val (poolProject, _) = saveProjectWithPoolStage(companyA, supervisorA, "Open Pool Project")
        val poolUploadRes = mockMvc.multipart("/api/v1/projects/${poolProject.id}/attachments") {
            file(MockMultipartFile("file", "pool.pdf", MediaType.APPLICATION_PDF_VALUE, VALID_PDF))
            param("type", AttachmentType.PLAN_PDF.name)
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
        }.andExpect {
            status { isCreated() }
        }.andReturn()
        val poolAttId = objectMapper.readTree(poolUploadRes.response.contentAsString).get("id").asString()
        val poolAttEtag = checkNotNull(poolUploadRes.response.getHeader(HttpHeaders.ETAG))
        val workerAToken = login(companyA.slug, workerA.username)
        mockMvc.get("/api/v1/projects/${poolProject.id}/attachments/$poolAttId/content") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            header(HttpHeaders.IF_NONE_MATCH, poolAttEtag)
        }.andExpect {
            status { isForbidden() }
        }
    }

    @Test
    fun `If-Match enforces optimistic concurrency with 412 and extended Idempotency-Key works on stage actions and uploads`() {
        val (project, stage) = saveProjectWithStage(companyA, supervisorA, workerA, "Electrical Rough-In")
        val adminAToken = login(companyA.slug, adminA.username)

        val projectEtag0 = HttpPreconditions.projectEtag(0L)
        val stageEtag0 = HttpPreconditions.stageEtag(0L)

        // Weak If-Match is rejected with 412
        mockMvc.patch("/api/v1/projects/${project.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            header(HttpHeaders.IF_MATCH, "W/$projectEtag0")
            contentType = MediaType.APPLICATION_JSON
            content = """{"title":"Should Fail"}"""
        }.andExpect {
            status { isPreconditionFailed() }
            jsonPath("$.code") { value(ErrorCodes.PRECONDITION_FAILED) }
        }

        // Stale If-Match on stage PATCH is rejected with 412
        mockMvc.patch("/api/v1/projects/${project.id}/stages/${stage.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            header(HttpHeaders.IF_MATCH, "\"s-99\"")
            contentType = MediaType.APPLICATION_JSON
            content = """{"title":"Wrong version"}"""
        }.andExpect {
            status { isPreconditionFailed() }
            jsonPath("$.code") { value(ErrorCodes.PRECONDITION_FAILED) }
        }

        // start stage with Idempotency-Key and matching If-Match
        val startKey = "start-key-${UUID.randomUUID()}"
        val startRes = mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/start") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            header("Idempotency-Key", startKey)
            header(HttpHeaders.IF_MATCH, stageEtag0)
        }.andExpect {
            status { isOk() }
            jsonPath("$.status") { value(StageStatus.IN_PROGRESS.name) }
            jsonPath("$.version") { value(1) }
            jsonPath("$.updatedAt") { exists() }
        }.andReturn()
        val stageEtag1 = checkNotNull(startRes.response.getHeader(HttpHeaders.ETAG))

        // Replaying start with same Idempotency-Key returns 200 even though stageEtag0 is now stale
        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/start") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            header("Idempotency-Key", startKey)
            header(HttpHeaders.IF_MATCH, stageEtag0)
        }.andExpect {
            status { isOk() }
            header { string(HttpHeaders.ETAG, stageEtag1) }
        }

        // complete stage with Idempotency-Key and stale If-Match fails with 412
        val completeKey = "complete-key-${UUID.randomUUID()}"
        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/complete") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            header("Idempotency-Key", completeKey)
            header(HttpHeaders.IF_MATCH, stageEtag0)
            contentType = MediaType.APPLICATION_JSON
            content = """{"completionSummary":"Done"}"""
        }.andExpect {
            status { isPreconditionFailed() }
        }

        // complete stage succeeds with fresh stageEtag1
        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/complete") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            header("Idempotency-Key", completeKey)
            header(HttpHeaders.IF_MATCH, stageEtag1)
            contentType = MediaType.APPLICATION_JSON
            content = """{"completionSummary":"Done"}"""
        }.andExpect {
            status { isOk() }
            jsonPath("$.status") { value(StageStatus.COMPLETED.name) }
        }

        // Replay with same key and different completionSummary returns 409
        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/complete") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            header("Idempotency-Key", completeKey)
            contentType = MediaType.APPLICATION_JSON
            content = """{"completionSummary":"Different summary"}"""
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ErrorCodes.IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_PAYLOAD) }
        }

        // Verify 7-day idempotency TTL
        val record = checkNotNull(
            idempotencyRecordRepository.findByUserIdAndEndpointAndIdempotencyKey(
                userId = adminA.id,
                endpoint = "POST /api/v1/projects/${project.id}/stages/${stage.id}/start",
                idempotencyKey = startKey
            )
        )
        assertEquals(Duration.ofDays(7), Duration.between(record.createdAt, record.expiresAt))

        // Attachment upload idempotency: same file replays same ID with no orphan file; different file -> 409 with no orphan
        val uploadKey = "upload-key-${UUID.randomUUID()}"
        val firstUpload = mockMvc.multipart("/api/v1/projects/${project.id}/attachments") {
            file(MockMultipartFile("file", "photo.png", MediaType.IMAGE_PNG_VALUE, VALID_PNG))
            param("type", AttachmentType.SITE_PHOTO.name)
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            header("Idempotency-Key", uploadKey)
        }.andExpect {
            status { isCreated() }
        }.andReturn()
        val firstId = objectMapper.readTree(firstUpload.response.contentAsString).get("id").asString()

        val replayUpload = mockMvc.multipart("/api/v1/projects/${project.id}/attachments") {
            file(MockMultipartFile("file", "photo.png", MediaType.IMAGE_PNG_VALUE, VALID_PNG))
            param("type", AttachmentType.SITE_PHOTO.name)
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            header("Idempotency-Key", uploadKey)
        }.andExpect {
            status { isCreated() }
        }.andReturn()
        assertEquals(firstId, objectMapper.readTree(replayUpload.response.contentAsString).get("id").asString())

        mockMvc.multipart("/api/v1/projects/${project.id}/attachments") {
            file(MockMultipartFile("file", "other.png", MediaType.IMAGE_PNG_VALUE, VALID_PNG + byteArrayOf(0x01)))
            param("type", AttachmentType.SITE_PHOTO.name)
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            header("Idempotency-Key", uploadKey)
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ErrorCodes.IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_PAYLOAD) }
        }

        assertEquals(1, attachmentRepository.countByProjectId(project.id))
        val storedFiles = Files.walk(Path.of(storageProperties.rootPath)).use { stream ->
            stream.filter { Files.isRegularFile(it) }.toList()
        }
        assertEquals(1, storedFiles.size, "Expected zero orphan files, found: $storedFiles")

        // Stale strong If-Match on PATCH /projects/{id} returns 412
        mockMvc.patch("/api/v1/projects/${project.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            header(HttpHeaders.IF_MATCH, "\"p-99\"")
            contentType = MediaType.APPLICATION_JSON
            content = """{"title":"Stale Strong Fail"}"""
        }.andExpect {
            status { isPreconditionFailed() }
            jsonPath("$.code") { value(ErrorCodes.PRECONDITION_FAILED) }
        }

        // Stale If-Match on CLOSED project still returns 409 PROJECT_CLOSED (irreversibility guard wins)
        mockMvc.patch("/api/v1/projects/${project.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            contentType = MediaType.APPLICATION_JSON
            content = """{"status":"CLOSED","closureReason":"Handed over"}"""
        }.andExpect {
            status { isOk() }
        }

        mockMvc.patch("/api/v1/projects/${project.id}/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            header(HttpHeaders.IF_MATCH, "\"p-999\"")
            contentType = MediaType.APPLICATION_JSON
            content = """{"status":"IN_PROGRESS"}"""
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.PROJECT_CLOSED) }
        }

        // Idempotent attachment replay STILL succeeds (201, zero extra disk writes) after project is CLOSED
        mockMvc.multipart("/api/v1/projects/${project.id}/attachments") {
            file(MockMultipartFile("file", "photo.png", MediaType.IMAGE_PNG_VALUE, VALID_PNG))
            param("type", AttachmentType.SITE_PHOTO.name)
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            header("Idempotency-Key", uploadKey)
        }.andExpect {
            status { isCreated() }
            jsonPath("$.id") { value(firstId) }
        }

        // Fresh key on CLOSED project fails with 409 PROJECT_CLOSED and writes zero files
        mockMvc.multipart("/api/v1/projects/${project.id}/attachments") {
            file(MockMultipartFile("file", "blocked.png", MediaType.IMAGE_PNG_VALUE, VALID_PNG))
            param("type", AttachmentType.SITE_PHOTO.name)
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            header("Idempotency-Key", "fresh-after-close-${UUID.randomUUID()}")
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.PROJECT_CLOSED) }
        }
        val filesAfterClosed = Files.walk(Path.of(storageProperties.rootPath)).use { stream ->
            stream.filter { Files.isRegularFile(it) }.toList()
        }
        assertEquals(1, filesAfterClosed.size, "Expected zero extra files after CLOSED checks")
    }

    @Test
    fun `unassigned worker cannot replay startStage idempotency key and stage PATCH accepts project ETag`() {
        val (project, stage) = saveProjectWithStage(companyA, supervisorA, workerA, "Drywall")
        val workerAToken = login(companyA.slug, workerA.username)
        val adminAToken = login(companyA.slug, adminA.username)

        // Stage PATCH accepts parent project ETag
        val initialProjectEtag = HttpPreconditions.projectEtag(0L)
        mockMvc.patch("/api/v1/projects/${project.id}/stages/${stage.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            header(HttpHeaders.IF_MATCH, initialProjectEtag)
            contentType = MediaType.APPLICATION_JSON
            content = """{"title":"Drywall Phase 1"}"""
        }.andExpect {
            status { isOk() }
            jsonPath("$.title") { value("Drywall Phase 1") }
        }

        // Worker starts stage with Idempotency-Key, then gets unassigned -> replay MUST return 403 (never cached 200)
        val startKey = "worker-start-${UUID.randomUUID()}"
        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/start") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            header("Idempotency-Key", startKey)
        }.andExpect {
            status { isOk() }
        }

        mockMvc.delete("/api/v1/projects/${project.id}/stages/${stage.id}/assignments/${workerA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
        }.andExpect {
            status { isNoContent() }
        }

        mockMvc.post("/api/v1/projects/${project.id}/stages/${stage.id}/start") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            header("Idempotency-Key", startKey)
        }.andExpect {
            status { isForbidden() }
        }
    }

    @Test
    fun `CORS preflight allows If-None-Match and If-Match and exposes ETag and X-Server-Time`() {
        val result = mockMvc.options("/api/v1/projects") {
            header(HttpHeaders.ORIGIN, "http://localhost:5173")
            header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
            header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization, If-None-Match, If-Match")
        }.andExpect {
            status { isOk() }
        }.andReturn()

        val allowedHeaders = result.response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS).orEmpty()
        assertTrue(allowedHeaders.contains("If-None-Match", ignoreCase = true))
        assertTrue(allowedHeaders.contains("If-Match", ignoreCase = true))

        val exposedHeaders = mockMvc.get("/api/v1/projects") {
            header(HttpHeaders.ORIGIN, "http://localhost:5173")
            header(HttpHeaders.AUTHORIZATION, "Bearer ${login(companyA.slug, adminA.username)}")
        }.andExpect {
            status { isOk() }
        }.andReturn().response.getHeader(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS).orEmpty()

        assertNotNull(exposedHeaders)
        assertTrue(exposedHeaders.contains("ETag", ignoreCase = true))
        assertTrue(exposedHeaders.contains(HttpPreconditions.SERVER_TIME_HEADER, ignoreCase = true))
    }

    private fun saveUser(company: CompanyEntity, username: String, role: UserRole, hash: String): UserEntity =
        userRepository.save(
            UserEntity(
                companyId = company.id,
                username = username,
                fullName = username,
                specialization = role.name.lowercase(),
                role = role,
                passwordHash = hash,
                mustChangePassword = false,
                isActive = true
            )
        )

    private fun saveProject(
        company: CompanyEntity,
        supervisor: UserEntity,
        title: String,
        updatedAt: Instant = clock.instant()
    ): ProjectEntity = projectRepository.save(
        ProjectEntity(
            companyId = company.id,
            title = title,
            address = "ul. Testowa 1",
            description = "Description",
            status = ProjectStatus.PLANNED,
            supervisorId = supervisor.id,
            createdById = supervisor.id,
            createdAt = updatedAt,
            updatedAt = updatedAt
        )
    )

    private fun saveProjectWithPoolStage(
        company: CompanyEntity,
        supervisor: UserEntity,
        title: String
    ): Pair<ProjectEntity, StageEntity> {
        val now = clock.instant()
        val project = saveProject(company, supervisor, title, now)
        val stage = stageRepository.save(
            StageEntity(
                projectId = project.id,
                title = "Main stage",
                status = StageStatus.PENDING,
                sortOrder = 1,
                updatedAt = now
            )
        )
        return project to stage
    }

    private fun saveProjectWithStage(
        company: CompanyEntity,
        supervisor: UserEntity,
        worker: UserEntity,
        title: String,
        updatedAt: Instant = clock.instant()
    ): Pair<ProjectEntity, StageEntity> {
        val project = saveProject(company, supervisor, title, updatedAt)
        val stage = stageRepository.save(
            StageEntity(
                projectId = project.id,
                title = "Main stage",
                status = StageStatus.PENDING,
                sortOrder = 1,
                updatedAt = updatedAt
            )
        )
        stageAssignmentRepository.save(
            StageAssignmentEntity(
                stageId = stage.id,
                userId = worker.id,
                assignedById = supervisor.id,
                assignmentSource = AssignmentSource.ASSIGNED
            )
        )
        return project to stage
    }

    private fun login(companySlug: String, username: String): String {
        val body = mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                LoginRequest(companySlug = companySlug, username = username, password = PASSWORD)
            )
        }.andExpect {
            status { isOk() }
        }.andReturn().response.contentAsString
        return objectMapper.readValue(body, AuthTokenResponse::class.java).accessToken
    }

    companion object {
        private const val PASSWORD = "StrongPassword123!"
        private val VALID_PDF = "%PDF-1.7\n1 0 obj <<>> endobj\n%%EOF".toByteArray()
        private val VALID_PNG = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        )
    }
}

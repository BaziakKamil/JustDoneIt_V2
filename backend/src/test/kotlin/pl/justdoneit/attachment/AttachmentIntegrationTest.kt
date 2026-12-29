package pl.justdoneit.attachment

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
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
import org.springframework.test.web.servlet.post
import pl.justdoneit.IntegrationTestBase
import pl.justdoneit.company.CompanyEntity
import pl.justdoneit.auth.AuthTokenResponse
import pl.justdoneit.auth.LoginRateLimiter
import pl.justdoneit.auth.LoginRequest
import pl.justdoneit.auth.UserAuthStateCache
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
import pl.justdoneit.shared.UserRole
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserRepository
import tools.jackson.databind.ObjectMapper
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.util.UUID

class AttachmentIntegrationTest : IntegrationTestBase() {

    companion object {
        private const val PASSWORD = "StrongPassword123!"
        private val VALID_PDF = "%PDF-1.7\n1 0 obj <<>> endobj\n%%EOF".toByteArray()
        private val VALID_PNG = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        )
        private val FAKE_EXE = "MZ\u0090\u0000\u0003\u0000\u0000\u0000fake-executable".toByteArray(Charsets.ISO_8859_1)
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
    private lateinit var attachmentRepository: AttachmentRepository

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
        val storageDir = Path.of(storageProperties.rootPath).toFile()
        storageDir.listFiles()?.forEach { it.deleteRecursively() }

        val encoded = checkNotNull(passwordEncoder.encode(PASSWORD))
        val now = clock.instant()

        admin = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "admin_att", fullName = "Szef", phone = "+48500500001", specialization = "admin", role = UserRole.ADMIN, passwordHash = encoded, createdAt = now)
        )
        supervisorA = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "sup_a_att", fullName = "Brygadzista A", phone = "+48500500002", specialization = "brygadzista", role = UserRole.SUPERVISOR, passwordHash = encoded, createdAt = now)
        )
        supervisorB = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "sup_b_att", fullName = "Brygadzista B", phone = "+48500500003", specialization = "brygadzista", role = UserRole.SUPERVISOR, passwordHash = encoded, createdAt = now)
        )
        workerA = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "worker_a_att", fullName = "Pracownik A", phone = "+48500500004", specialization = "glazurnik", role = UserRole.WORKER, passwordHash = encoded, createdAt = now)
        )
        workerB = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "worker_b_att", fullName = "Pracownik B", phone = "+48500500005", specialization = "hydraulik", role = UserRole.WORKER, passwordHash = encoded, createdAt = now)
        )
    }

    @Test
    fun `uploads, lists, downloads with safe headers, and deletes PDF and photo attachments including physical file cleanup`() {
        val (project, stage) = saveProjectWithMainStage("Living Room", supervisorA.id, ProjectStatus.IN_PROGRESS)
        assignWorker(stage.id, workerA.id)

        val supervisorAToken = login(supervisorA.username)
        val workerAToken = login(workerA.username)

        // Supervisor uploads PLAN_PDF (with path traversal in filename -> sanitized)
        val pdfUploadBody = mockMvc.multipart("/api/v1/projects/${project.id}/attachments") {
            file(MockMultipartFile("file", "../../plan_pietra.pdf", "application/octet-stream", VALID_PDF))
            param("type", AttachmentType.PLAN_PDF.name)
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
        }.andExpect {
            status { isCreated() }
            jsonPath("$.type") { value(AttachmentType.PLAN_PDF.name) }
            jsonPath("$.mimeType") { value(AttachmentFileValidator.MIME_PDF) }
            jsonPath("$.fileName") { value("plan_pietra.pdf") }
            jsonPath("$.fileSizeBytes") { value(VALID_PDF.size) }
            jsonPath("$.storageKey") { doesNotExist() }
        }.andReturn().response.contentAsString

        val pdfAttachment = objectMapper.readValue(pdfUploadBody, AttachmentResponse::class.java)
        val storedPdfEntity = attachmentRepository.findById(pdfAttachment.id).orElseThrow()
        val storedPdfPath = Path.of(storageProperties.rootPath).resolve(storedPdfEntity.storageKey)
        assertTrue(Files.isRegularFile(storedPdfPath))

        // Assigned worker uploads STAGE_PHOTO
        val photoUploadBody = mockMvc.multipart("/api/v1/projects/${project.id}/attachments") {
            file(MockMultipartFile("file", "kafelki.png", "image/png", VALID_PNG))
            param("type", AttachmentType.STAGE_PHOTO.name)
            param("stageId", stage.id.toString())
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isCreated() }
            jsonPath("$.stageId") { value(stage.id.toString()) }
            jsonPath("$.mimeType") { value(AttachmentFileValidator.MIME_PNG) }
        }.andReturn().response.contentAsString
        val photoAttachment = objectMapper.readValue(photoUploadBody, AttachmentResponse::class.java)
        val storedPhotoPath = Path.of(storageProperties.rootPath)
            .resolve(attachmentRepository.findById(photoAttachment.id).orElseThrow().storageKey)
        assertTrue(Files.isRegularFile(storedPhotoPath))

        // List all & filter by type
        mockMvc.get("/api/v1/projects/${project.id}/attachments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(2) }
        }

        mockMvc.get("/api/v1/projects/${project.id}/attachments?type=PLAN_PDF") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(1) }
            jsonPath("$.content[0].id") { value(pdfAttachment.id.toString()) }
        }

        // Download PDF content -> verified MIME, Content-Disposition attachment, CORS exposes Content-Disposition
        val downloadResult = mockMvc.get("/api/v1/projects/${project.id}/attachments/${pdfAttachment.id}/content") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
            header(HttpHeaders.ORIGIN, "http://localhost:3000")
        }.andExpect {
            status { isOk() }
            header { string(HttpHeaders.CONTENT_TYPE, AttachmentFileValidator.MIME_PDF) }
            header { string("X-Content-Type-Options", "nosniff") }
            header { string(HttpHeaders.CONTENT_DISPOSITION, org.hamcrest.Matchers.containsString("attachment")) }
            header { string(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, org.hamcrest.Matchers.containsString("Content-Disposition")) }
        }.andReturn()
        assertArrayEquals(VALID_PDF, downloadResult.response.contentAsByteArray)

        // Worker CANNOT delete supervisor's attachment -> 403
        mockMvc.delete("/api/v1/projects/${project.id}/attachments/${pdfAttachment.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect { status { isForbidden() } }

        // Worker CAN delete their own photo -> 204 and physical file deleted from disk
        mockMvc.delete("/api/v1/projects/${project.id}/attachments/${photoAttachment.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect { status { isNoContent() } }

        assertFalse(attachmentRepository.existsById(photoAttachment.id))
        assertFalse(Files.exists(storedPhotoPath))

        // Supervisor can delete PDF -> 204 and physical file deleted
        mockMvc.delete("/api/v1/projects/${project.id}/attachments/${pdfAttachment.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
        }.andExpect { status { isNoContent() } }
        assertFalse(Files.exists(storedPdfPath))
    }

    @Test
    fun `rejects fake exe renamed to pdf, files exceeding 15 MB, worker PLAN_PDF upload, BOLA, IDOR, and CLOSED mutations`() {
        val (project, stage) = saveProjectWithMainStage("Security Project", supervisorA.id, ProjectStatus.IN_PROGRESS)
        val (poolProject, poolStage) = saveProjectWithMainStage("Pool Project", supervisorA.id, ProjectStatus.PLANNED)
        val (closedProject, _) = saveProjectWithMainStage("Closed Project", supervisorA.id, ProjectStatus.CLOSED)
        assignWorker(stage.id, workerA.id)

        val adminToken = login(admin.username)
        val supervisorAToken = login(supervisorA.username)
        val supervisorBToken = login(supervisorB.username)
        val workerAToken = login(workerA.username)
        val workerBToken = login(workerB.username)

        // 1. Fake .exe renamed to .pdf -> 415 UNSUPPORTED_FILE_TYPE
        mockMvc.multipart("/api/v1/projects/${project.id}/attachments") {
            file(MockMultipartFile("file", "invoice.pdf", "application/pdf", FAKE_EXE))
            param("type", AttachmentType.PLAN_PDF.name)
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
        }.andExpect {
            status { isUnsupportedMediaType() }
            jsonPath("$.code") { value(AttachmentErrorCodes.UNSUPPORTED_FILE_TYPE) }
        }
        assertEquals(0, attachmentRepository.count())

        // 2. Oversized file (> 15 MB) -> 413 FILE_TOO_LARGE
        val oversizedPdf = ByteArray(AttachmentFileValidator.MAX_FILE_SIZE_BYTES.toInt() + 1).apply {
            VALID_PDF.copyInto(this)
        }
        mockMvc.multipart("/api/v1/projects/${project.id}/attachments") {
            file(MockMultipartFile("file", "huge.pdf", "application/pdf", oversizedPdf))
            param("type", AttachmentType.PLAN_PDF.name)
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
        }.andExpect {
            status { isContentTooLarge() }
            jsonPath("$.code") { value(ErrorCodes.FILE_TOO_LARGE) }
        }
        assertEquals(0, attachmentRepository.count())

        // 3. WORKER cannot upload PLAN_PDF -> 403
        mockMvc.multipart("/api/v1/projects/${project.id}/attachments") {
            file(MockMultipartFile("file", "plan.pdf", "application/pdf", VALID_PDF))
            param("type", AttachmentType.PLAN_PDF.name)
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect { status { isForbidden() } }

        // Upload a legitimate attachment on project for IDOR/BOLA/CLOSED tests
        val uploadedBody = mockMvc.multipart("/api/v1/projects/${project.id}/attachments") {
            file(MockMultipartFile("file", "valid.pdf", "application/pdf", VALID_PDF))
            param("type", AttachmentType.PLAN_PDF.name)
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
        }.andExpect { status { isCreated() } }.andReturn().response.contentAsString
        val attachment = objectMapper.readValue(uploadedBody, AttachmentResponse::class.java)

        // 4. BOLA: unassigned workerB & supervisorB get 404 on private project; unassigned workerA gets 403 on POOL
        mockMvc.get("/api/v1/projects/${project.id}/attachments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerBToken")
        }.andExpect { status { isNotFound() } }

        mockMvc.get("/api/v1/projects/${project.id}/attachments/${attachment.id}/content") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorBToken")
        }.andExpect { status { isNotFound() } }

        mockMvc.get("/api/v1/projects/${poolProject.id}/attachments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect { status { isForbidden() } }

        // Missing 'file' multipart part -> 400 VALIDATION_ERROR
        mockMvc.multipart("/api/v1/projects/${project.id}/attachments") {
            param("type", AttachmentType.PLAN_PDF.name)
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorAToken")
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value(ErrorCodes.VALIDATION_ERROR) }
            jsonPath("$.fieldErrors.file") { isNotEmpty() }
        }

        // Unassigned worker on POOL project -> 403 on POST as well
        mockMvc.multipart("/api/v1/projects/${poolProject.id}/attachments") {
            file(MockMultipartFile("file", "pool.png", "image/png", VALID_PNG))
            param("type", AttachmentType.SITE_PHOTO.name)
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect { status { isForbidden() } }

        // 5. Cross-project stageId & attachmentId IDOR -> 404
        mockMvc.multipart("/api/v1/projects/${project.id}/attachments") {
            file(MockMultipartFile("file", "photo.png", "image/png", VALID_PNG))
            param("type", AttachmentType.STAGE_PHOTO.name)
            param("stageId", poolStage.id.toString())
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value(ProjectErrorCodes.STAGE_NOT_FOUND) }
        }

        mockMvc.get("/api/v1/projects/${poolProject.id}/attachments/${attachment.id}/content") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value(AttachmentErrorCodes.ATTACHMENT_NOT_FOUND) }
        }

        // 6. CLOSED project blocks upload & delete (409 PROJECT_CLOSED)
        mockMvc.multipart("/api/v1/projects/${closedProject.id}/attachments") {
            file(MockMultipartFile("file", "after_close.pdf", "application/pdf", VALID_PDF))
            param("type", AttachmentType.PLAN_PDF.name)
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.PROJECT_CLOSED) }
        }

        // Transition project to CLOSED (reload after attachment upload bumped version/updatedAt)
        val projectToClose = projectRepository.findById(project.id).orElseThrow()
        projectToClose.status = ProjectStatus.CLOSED
        projectToClose.closureReason = "Done"
        projectToClose.closedAt = clock.instant()
        projectToClose.closedById = admin.id
        projectRepository.save(projectToClose)

        mockMvc.delete("/api/v1/projects/${project.id}/attachments/${attachment.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(ProjectErrorCodes.PROJECT_CLOSED) }
        }

        mockMvc.get("/api/v1/projects/${project.id}/attachments/${attachment.id}/content") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerAToken")
        }.andExpect { status { isOk() } }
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
                address = "ul. Zalacznikowa 9",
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

package pl.justdoneit.dev

import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.DefaultApplicationArguments
import org.springframework.http.MediaType
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import pl.justdoneit.IntegrationTestBase
import pl.justdoneit.attachment.AttachmentRepository
import pl.justdoneit.attachment.AttachmentType
import pl.justdoneit.attachment.FileStorageService
import pl.justdoneit.comment.ProjectCommentRepository
import pl.justdoneit.materialrequest.MaterialRequestRepository
import pl.justdoneit.materialrequest.MaterialRequestStatus
import pl.justdoneit.notification.NotificationRepository
import pl.justdoneit.project.ProjectRepository
import pl.justdoneit.project.ProjectStatus
import pl.justdoneit.project.ProjectStatusHistoryRepository
import pl.justdoneit.project.stage.StageAssignmentRepository
import pl.justdoneit.project.stage.StageRepository
import pl.justdoneit.shared.UserRole
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserRepository
import tools.jackson.databind.ObjectMapper

@ActiveProfiles("dev")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DevDemoDataSeederDevProfileIntegrationTest : IntegrationTestBase() {

    @Autowired
    private lateinit var seederProvider: ObjectProvider<DevDemoDataSeeder>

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
    private lateinit var materialRequestRepository: MaterialRequestRepository

    @Autowired
    private lateinit var projectCommentRepository: ProjectCommentRepository

    @Autowired
    private lateinit var attachmentRepository: AttachmentRepository

    @Autowired
    private lateinit var notificationRepository: NotificationRepository

    @Autowired
    private lateinit var fileStorageService: FileStorageService

    @Autowired
    private lateinit var passwordEncoder: PasswordEncoder

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @BeforeEach
    fun setUp() {
        cleanupStorageAndDb()
    }

    @AfterAll
    fun tearDownAll() {
        cleanupStorageAndDb()
    }

    @Test
    fun `dev profile seeds realistic dataset idempotently with readable PDF and PNG attachments`() {
        val seeder = checkNotNull(seederProvider.ifAvailable)

        seeder.run(DefaultApplicationArguments())

        val users = userRepository.findAll().associateBy { it.username }
        assertEquals(6, users.size)
        assertEquals(UserRole.ADMIN, users["k.baziak"]?.role)
        assertEquals(UserRole.SUPERVISOR, users["m.kowalski"]?.role)
        assertEquals(UserRole.WORKER, users["t.nowak"]?.role)
        assertEquals(UserRole.WORKER, users["p.zielinski"]?.role)
        assertNull(users["l.wojcik"]?.email)
        assertNull(users["l.wojcik"]?.phone)
        assertEquals(false, users["d.mazur"]?.isActive)

        val projects = projectRepository.findAll()
        assertEquals(5, projects.size)
        assertEquals(ProjectStatus.entries.toSet(), projects.map { it.status }.toSet())

        val poolProject = projects.single { it.status == ProjectStatus.PLANNED }
        val poolStage = stageRepository.findAllByProjectIdOrderBySortOrderAsc(poolProject.id).single()
        assertTrue(stageAssignmentRepository.findAllByStageIdAndFinishedAtIsNullOrderByIdAsc(poolStage.id).isEmpty())

        val closedProject = projects.single { it.status == ProjectStatus.CLOSED }
        assertNotNull(closedProject.closureReason)
        assertNotNull(closedProject.closedAt)
        assertEquals(users["k.baziak"]?.id, closedProject.closedById)

        val materialRequests = materialRequestRepository.findAll()
        val notifications = notificationRepository.findAll()

        assertEquals(5, stageRepository.count())
        assertEquals(5, stageAssignmentRepository.count())
        assertEquals(13, projectStatusHistoryRepository.count())
        assertEquals(4, materialRequests.size)
        assertEquals(2, materialRequests.count { it.status == MaterialRequestStatus.OPEN })
        assertEquals(1, materialRequests.count { it.status == MaterialRequestStatus.PREPARED })
        assertEquals(1, materialRequests.count { it.status == MaterialRequestStatus.RESOLVED })
        assertEquals(5, projectCommentRepository.count())
        assertEquals(6, attachmentRepository.count())
        assertEquals(5, notifications.size)
        assertEquals(4, notifications.count { !it.isRead })
        assertEquals(1, notifications.count { it.isRead })

        // Verify second execution is 100% idempotent
        seeder.run(DefaultApplicationArguments())
        assertEquals(6, userRepository.count())
        assertEquals(5, projectRepository.count())
        assertEquals(5, stageRepository.count())
        assertEquals(5, stageAssignmentRepository.count())
        assertEquals(13, projectStatusHistoryRepository.count())
        assertEquals(4, materialRequestRepository.count())
        assertEquals(5, projectCommentRepository.count())
        assertEquals(6, attachmentRepository.count())
        assertEquals(5, notificationRepository.count())

        val adminToken = loginAndGetAccessToken("k.baziak")
        val workerToken = loginAndGetAccessToken("t.nowak")

        // Inactive demo worker cannot log in
        mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.APPLICATION_JSON
            content = """{"username":"d.mazur","password":"${DevDemoDataSeeder.DEMO_PASSWORD}"}"""
        }.andExpect {
            status { isUnauthorized() }
        }

        // POOL view exposes Project 2 for claim testing
        val poolResponse = mockMvc.get("/api/v1/projects?view=POOL") {
            header("Authorization", "Bearer $workerToken")
        }.andExpect {
            status { isOk() }
        }.andReturn().response.contentAsString
        val poolItems = objectMapper.readTree(poolResponse).get("content")
        assertEquals(1, poolItems.size())
        assertEquals(poolProject.id.toString(), poolItems.get(0).get("id").asString())

        // Assigned worker t.nowak can open CLOSED project p5 from PROJECT_CLOSED notification
        mockMvc.get("/api/v1/projects/${closedProject.id}") {
            header("Authorization", "Bearer $workerToken")
        }.andExpect {
            status { isOk() }
        }

        // Every seeded attachment is readable via API with valid magic bytes
        val attachments = attachmentRepository.findAll()
        assertEquals(6, attachments.size)
        for (attachment in attachments) {
            val result = mockMvc.get("/api/v1/projects/${attachment.projectId}/attachments/${attachment.id}/content") {
                header("Authorization", "Bearer $adminToken")
            }.andExpect {
                status { isOk() }
                content { contentType(attachment.mimeType) }
            }.andReturn().response.contentAsByteArray

            if (attachment.type == AttachmentType.PLAN_PDF) {
                assertTrue(result.size >= 5)
                assertEquals("%PDF-", String(result.copyOfRange(0, 5), Charsets.US_ASCII))
            } else {
                val pngMagic = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
                assertTrue(result.size >= 8)
                assertTrue(result.copyOfRange(0, 8).contentEquals(pngMagic))
            }
        }
    }

    @Test
    fun `seeder reuses pre-existing bootstrapped admin account without duplicates`() {
        val existingAdmin = userRepository.save(
            UserEntity(
                username = "k.baziak",
                fullName = "Kamil Baziak",
                email = "kamil@justdoneit.pl",
                phone = "+48601200100",
                specialization = "admin",
                role = UserRole.ADMIN,
                passwordHash = checkNotNull(passwordEncoder.encode("BootstrapPass123!")),
                mustChangePassword = false,
                isActive = true
            )
        )

        val seeder = checkNotNull(seederProvider.ifAvailable)
        seeder.run(DefaultApplicationArguments())

        assertEquals(6, userRepository.count())
        assertEquals(5, projectRepository.count())
        val reused = userRepository.findByUsername("k.baziak")
        assertEquals(existingAdmin.id, reused?.id)
    }

    @Test
    fun `seeder skips colliding email and phone when held by another account`() {
        userRepository.save(
            UserEntity(
                username = "szef.admin",
                fullName = "Existing Admin",
                email = "kamil@justdoneit.pl",
                phone = "+48601200100",
                specialization = "admin",
                role = UserRole.ADMIN,
                passwordHash = checkNotNull(passwordEncoder.encode("BootstrapPass123!")),
                mustChangePassword = false,
                isActive = true
            )
        )

        val seeder = checkNotNull(seederProvider.ifAvailable)
        seeder.run(DefaultApplicationArguments())

        assertEquals(7, userRepository.count())
        val demoAdmin = checkNotNull(userRepository.findByUsername("k.baziak"))
        assertNull(demoAdmin.email)
        assertNull(demoAdmin.phone)
    }

    private fun loginAndGetAccessToken(username: String): String {
        val loginBody = mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.APPLICATION_JSON
            content = """{"username":"$username","password":"${DevDemoDataSeeder.DEMO_PASSWORD}"}"""
        }.andExpect {
            status { isOk() }
        }.andReturn().response.contentAsString
        return objectMapper.readTree(loginBody).get("accessToken").asString()
    }

    private fun cleanupStorageAndDb() {
        attachmentRepository.findAll().forEach { attachment ->
            fileStorageService.deleteIfExists(attachment.storageKey)
        }
        resetDatabase()
    }
}

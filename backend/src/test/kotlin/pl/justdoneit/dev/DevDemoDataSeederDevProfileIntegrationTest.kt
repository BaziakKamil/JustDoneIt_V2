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
    fun `dev profile seeds 3 companies and superadmin idempotently with tenant-prefixed attachments`() {
        val seeder = checkNotNull(seederProvider.ifAvailable)

        seeder.run(DefaultApplicationArguments())

        val companies = companyRepository.findAll().associateBy { it.slug }
        assertEquals(setOf("justdoneit", "budmax", "krakremont"), companies.keys)
        val justDoneIt = checkNotNull(companies["justdoneit"])
        val budMax = checkNotNull(companies["budmax"])
        val krakRemont = checkNotNull(companies["krakremont"])

        // 1 superadmin + 6 justdoneit + 3 budmax + 2 krakremont = 12 users
        assertEquals(12, userRepository.count())
        val superAdmin = checkNotNull(userRepository.findByCompanyIdIsNullAndUsername("superadmin"))
        assertEquals(UserRole.SUPER_ADMIN, superAdmin.role)
        assertNull(superAdmin.companyId)

        val jdiUsers = userRepository.findAll().filter { it.companyId == justDoneIt.id }.associateBy { it.username }
        assertEquals(6, jdiUsers.size)
        assertEquals(UserRole.ADMIN, jdiUsers["k.baziak"]?.role)
        assertEquals(UserRole.SUPERVISOR, jdiUsers["m.kowalski"]?.role)
        assertEquals(UserRole.WORKER, jdiUsers["t.nowak"]?.role)
        assertEquals(UserRole.WORKER, jdiUsers["p.zielinski"]?.role)
        assertNull(jdiUsers["l.wojcik"]?.email)
        assertNull(jdiUsers["l.wojcik"]?.phone)
        assertEquals(false, jdiUsers["d.mazur"]?.isActive)

        // Duplicate username t.nowak exists independently in budmax
        val budMaxTNowak = checkNotNull(userRepository.findByCompanyIdAndUsername(budMax.id, "t.nowak"))
        assertEquals(UserRole.WORKER, budMaxTNowak.role)
        assertTrue(budMaxTNowak.id != jdiUsers["t.nowak"]?.id)

        // Projects per company: 5 justdoneit + 2 budmax + 1 krakremont = 8
        val allProjects = projectRepository.findAll()
        assertEquals(8, allProjects.size)
        val jdiProjects = allProjects.filter { it.companyId == justDoneIt.id }
        assertEquals(5, jdiProjects.size)
        assertEquals(ProjectStatus.entries.toSet(), jdiProjects.map { it.status }.toSet())
        assertEquals(2, allProjects.count { it.companyId == budMax.id })
        assertEquals(1, allProjects.count { it.companyId == krakRemont.id })

        val poolProject = jdiProjects.single { it.status == ProjectStatus.PLANNED }
        val poolStage = stageRepository.findAllByProjectIdOrderBySortOrderAsc(poolProject.id).single()
        assertTrue(stageAssignmentRepository.findAllByStageIdAndFinishedAtIsNullOrderByIdAsc(poolStage.id).isEmpty())

        val closedProject = jdiProjects.single { it.status == ProjectStatus.CLOSED }
        assertNotNull(closedProject.closureReason)
        assertNotNull(closedProject.closedAt)
        assertEquals(jdiUsers["k.baziak"]?.id, closedProject.closedById)

        assertEquals(5, notificationRepository.findAll().count { it.companyId == justDoneIt.id })
        assertEquals(4, materialRequestRepository.findAll().count { mr -> jdiProjects.any { it.id == mr.projectId } })
        assertEquals(2, materialRequestRepository.findAll().count { it.status == MaterialRequestStatus.OPEN && jdiProjects.any { p -> p.id == it.projectId } })

        // Verify second execution is 100% idempotent
        seeder.run(DefaultApplicationArguments())
        assertEquals(3, companyRepository.count())
        assertEquals(12, userRepository.count())
        assertEquals(8, projectRepository.count())
        assertEquals(7, attachmentRepository.count())

        // Login for superadmin (no companySlug), justdoneit users, and budmax duplicate username
        val superAdminToken = loginAndGetAccessToken(companySlug = null, username = "superadmin")
        val adminToken = loginAndGetAccessToken(companySlug = "justdoneit", username = "k.baziak")
        val workerToken = loginAndGetAccessToken(companySlug = "justdoneit", username = "t.nowak")
        val budMaxWorkerToken = loginAndGetAccessToken(companySlug = "budmax", username = "t.nowak")

        mockMvc.get("/api/v1/platform/companies") {
            header("Authorization", "Bearer $superAdminToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(3) }
        }

        // Inactive demo worker cannot log in
        mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.APPLICATION_JSON
            content = """{"companySlug":"justdoneit","username":"d.mazur","password":"${DevDemoDataSeeder.DEMO_PASSWORD}"}"""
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

        // budmax t.nowak cannot see justdoneit's closed project (404)
        mockMvc.get("/api/v1/projects/${closedProject.id}") {
            header("Authorization", "Bearer $budMaxWorkerToken")
        }.andExpect {
            status { isNotFound() }
        }

        // Assigned justdoneit worker t.nowak can open CLOSED project p5
        mockMvc.get("/api/v1/projects/${closedProject.id}") {
            header("Authorization", "Bearer $workerToken")
        }.andExpect {
            status { isOk() }
        }

        // Every seeded attachment uses {companyId}/{projectId}/{attachmentId} and has valid magic bytes
        val projectCompanyById = allProjects.associate { it.id to it.companyId }
        val attachments = attachmentRepository.findAll()
        assertEquals(7, attachments.size)
        for (attachment in attachments) {
            val expectedPrefix = "${projectCompanyById[attachment.projectId]}/${attachment.projectId}/${attachment.id}"
            assertEquals(expectedPrefix, attachment.storageKey)
        }
        for (attachment in attachments.filter { projectCompanyById[it.projectId] == justDoneIt.id }) {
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
        val company = ensureTestCompany("justdoneit", "JustDoneIt Wykończenia Sp. z o.o.")
        val existingAdmin = userRepository.save(
            UserEntity(
                companyId = company.id,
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

        assertEquals(12, userRepository.count())
        assertEquals(8, projectRepository.count())
        val reused = userRepository.findByCompanyIdAndUsername(company.id, "k.baziak")
        assertEquals(existingAdmin.id, reused?.id)
    }

    @Test
    fun `seeder skips colliding email and phone when held by another account in same company`() {
        val company = ensureTestCompany("justdoneit", "JustDoneIt Wykończenia Sp. z o.o.")
        userRepository.save(
            UserEntity(
                companyId = company.id,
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

        assertEquals(13, userRepository.count())
        val demoAdmin = checkNotNull(userRepository.findByCompanyIdAndUsername(company.id, "k.baziak"))
        assertNull(demoAdmin.email)
        assertNull(demoAdmin.phone)
    }

    private fun loginAndGetAccessToken(companySlug: String?, username: String): String {
        val slugField = if (companySlug != null) """"companySlug":"$companySlug",""" else ""
        val loginBody = mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.APPLICATION_JSON
            content = """{${slugField}"username":"$username","password":"${DevDemoDataSeeder.DEMO_PASSWORD}"}"""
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

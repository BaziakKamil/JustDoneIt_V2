package pl.justdoneit.platform

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.DefaultApplicationArguments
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
import pl.justdoneit.attachment.AttachmentRepository
import pl.justdoneit.attachment.FileStorageService
import pl.justdoneit.attachment.StorageProperties
import pl.justdoneit.auth.AuthTokenResponse
import pl.justdoneit.auth.ConfirmPasswordResetRequest
import pl.justdoneit.auth.ForgotPasswordRequest
import pl.justdoneit.auth.LoginRateLimiter
import pl.justdoneit.auth.LoginRequest
import pl.justdoneit.auth.PasswordResetCodeGenerator
import pl.justdoneit.auth.PasswordResetTokenEntity
import pl.justdoneit.auth.PasswordResetTokenRepository
import pl.justdoneit.auth.RefreshRequest
import pl.justdoneit.auth.UserAuthStateCache
import pl.justdoneit.company.CompanyEntity
import pl.justdoneit.company.CompanyErrorCodes
import pl.justdoneit.notification.NotificationPublisher
import pl.justdoneit.notification.NotificationType
import pl.justdoneit.project.CreateProjectRequest
import pl.justdoneit.project.ProjectDetailsResponse
import pl.justdoneit.shared.CompanySlugNormalizer
import pl.justdoneit.shared.EmailNormalizer
import pl.justdoneit.shared.PhoneNumberNormalizer
import pl.justdoneit.shared.UserRole
import pl.justdoneit.shared.UsernameNormalizer
import pl.justdoneit.user.BootstrapSuperAdminProperties
import pl.justdoneit.user.BootstrapSuperAdminRunner
import pl.justdoneit.user.CreateUserRequest
import pl.justdoneit.user.ResetPasswordResponse
import pl.justdoneit.user.UpdateUserRequest
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserRepository
import tools.jackson.databind.ObjectMapper
import java.nio.file.Path
import java.time.Clock
import java.time.Duration
import java.util.UUID

class MultiTenantIsolationIntegrationTest : IntegrationTestBase() {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var userRepository: UserRepository

    @Autowired
    private lateinit var attachmentRepository: AttachmentRepository

    @Autowired
    private lateinit var notificationPublisher: NotificationPublisher

    @Autowired
    private lateinit var passwordResetTokenRepository: PasswordResetTokenRepository

    @Autowired
    private lateinit var passwordResetCodeGenerator: PasswordResetCodeGenerator

    @Autowired
    private lateinit var fileStorageService: FileStorageService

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
    private lateinit var superAdmin: UserEntity
    private lateinit var adminA: UserEntity
    private lateinit var adminB: UserEntity
    private lateinit var workerA: UserEntity
    private lateinit var workerB: UserEntity

    @BeforeEach
    fun setUp() {
        loginRateLimiter.clear()
        userAuthStateCache.evictAll()
        resetDatabase()
        Path.of(storageProperties.rootPath).toFile().listFiles()?.forEach { it.deleteRecursively() }

        val encoded = checkNotNull(passwordEncoder.encode(PASSWORD))
        val now = clock.instant()

        companyA = ensureTestCompany(slug = "alfa-bud", name = "Alfa Bud")
        companyB = ensureTestCompany(slug = "beta-rem", name = "Beta Remont")

        superAdmin = userRepository.save(
            UserEntity(
                companyId = null,
                username = "superadmin",
                fullName = "Platform Super Admin",
                email = "superadmin@justdoneit.pl",
                specialization = "platform",
                role = UserRole.SUPER_ADMIN,
                passwordHash = encoded,
                isActive = true,
                createdAt = now
            )
        )
        adminA = userRepository.save(
            UserEntity(
                companyId = companyA.id,
                username = "admin",
                fullName = "Admin A",
                email = "admin@alfa.pl",
                phone = "+48601100100",
                specialization = "owner",
                role = UserRole.ADMIN,
                passwordHash = encoded,
                isActive = true,
                createdAt = now
            )
        )
        adminB = userRepository.save(
            UserEntity(
                companyId = companyB.id,
                username = "admin",
                fullName = "Admin B",
                email = "admin@beta.pl",
                phone = "+48601100100", // Same phone across different companies is allowed
                specialization = "owner",
                role = UserRole.ADMIN,
                passwordHash = encoded,
                isActive = true,
                createdAt = now
            )
        )
        workerA = userRepository.save(
            UserEntity(
                companyId = companyA.id,
                username = "t.nowak",
                fullName = "Tomasz Alfa",
                email = "shared@worker.pl",
                phone = "+48602200200",
                specialization = "glazurnik",
                role = UserRole.WORKER,
                passwordHash = encoded,
                isActive = true,
                createdAt = now
            )
        )
        workerB = userRepository.save(
            UserEntity(
                companyId = companyB.id,
                username = "t.nowak",
                fullName = "Tomasz Beta",
                email = "shared@worker.pl", // Same email across different companies is allowed
                phone = "+48602200200",
                specialization = "elektryk",
                role = UserRole.WORKER,
                passwordHash = encoded,
                isActive = true,
                createdAt = now
            )
        )
    }

    @Test
    fun `enforces strict cross-tenant IDOR isolation across projects, stages, materials, comments, attachments, users, and notifications`() {
        val adminAToken = login("alfa-bud", "admin").accessToken
        val adminBToken = login("beta-rem", "admin").accessToken

        val projectA = createProject(adminAToken, "Alfa Project", adminA.id)
        val stageAId = projectA.stages.single().id

        // Create material request, comment, attachment, and notification inside company A
        val materialId = objectMapper.readTree(
            mockMvc.post("/api/v1/projects/${projectA.id}/material-requests") {
                header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
                contentType = MediaType.APPLICATION_JSON
                content = """{"itemName":"Klej","quantityNote":"2 worki","stageId":"$stageAId"}"""
            }.andExpect { status { isCreated() } }.andReturn().response.contentAsString
        ).get("id").asString()

        mockMvc.post("/api/v1/projects/${projectA.id}/comments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            contentType = MediaType.APPLICATION_JSON
            content = """{"content":"Tajny komentarz firmy A"}"""
        }.andExpect { status { isCreated() } }

        val pdfBytes = "%PDF-1.4\n%alfa\n".toByteArray(Charsets.US_ASCII)
        val attachmentId = objectMapper.readTree(
            mockMvc.multipart("/api/v1/projects/${projectA.id}/attachments") {
                file(MockMultipartFile("file", "plan.pdf", "application/pdf", pdfBytes))
                param("type", "PLAN_PDF")
                header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            }.andExpect { status { isCreated() } }.andReturn().response.contentAsString
        ).get("id").asString()

        // Verify storage key uses {companyId}/{projectId}/{attachmentId}
        val attachmentEntity = attachmentRepository.findById(UUID.fromString(attachmentId)).orElseThrow()
        assertEquals("${companyA.id}/${projectA.id}/$attachmentId", attachmentEntity.storageKey)

        val notificationA = notificationPublisher.publish(
            companyId = companyA.id,
            recipientUserId = adminA.id,
            type = NotificationType.PROJECT_CLOSED,
            title = "Tajne powiadomienie",
            body = "Tylko firma A",
            projectId = projectA.id
        )

        // Company B sees empty project list and gets 404 on every company A resource
        mockMvc.get("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(0) }
        }
        mockMvc.get("/api/v1/projects/${projectA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
        }.andExpect { status { isNotFound() } }
        mockMvc.patch("/api/v1/projects/${projectA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
            contentType = MediaType.APPLICATION_JSON
            content = """{"title":"Hacked"}"""
        }.andExpect { status { isNotFound() } }
        mockMvc.post("/api/v1/projects/${projectA.id}/stages/$stageAId/claim") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
        }.andExpect { status { isNotFound() } }
        mockMvc.get("/api/v1/projects/${projectA.id}/material-requests") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
        }.andExpect { status { isNotFound() } }
        mockMvc.patch("/api/v1/projects/${projectA.id}/material-requests/$materialId/status") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
            contentType = MediaType.APPLICATION_JSON
            content = """{"status":"PREPARED"}"""
        }.andExpect { status { isNotFound() } }
        mockMvc.get("/api/v1/projects/${projectA.id}/comments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
        }.andExpect { status { isNotFound() } }
        mockMvc.get("/api/v1/projects/${projectA.id}/attachments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
        }.andExpect { status { isNotFound() } }
        mockMvc.get("/api/v1/projects/${projectA.id}/attachments/$attachmentId/content") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
        }.andExpect { status { isNotFound() } }
        mockMvc.delete("/api/v1/projects/${projectA.id}/attachments/$attachmentId") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
        }.andExpect { status { isNotFound() } }

        // Cross-tenant user access -> 404
        mockMvc.get("/api/v1/users/${workerA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
        }.andExpect { status { isNotFound() } }
        mockMvc.patch("/api/v1/users/${workerA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateUserRequest(isActive = false))
        }.andExpect { status { isNotFound() } }
        mockMvc.post("/api/v1/users/${workerA.id}/reset-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
        }.andExpect { status { isNotFound() } }

        // Cross-tenant notification read -> 404
        mockMvc.post("/api/v1/notifications/${notificationA.id}/read") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
        }.andExpect { status { isNotFound() } }

        // Cross-tenant supervisor and worker assignment -> 400 validation error
        mockMvc.post("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateProjectRequest(
                    title = "Cross-tenant sup",
                    address = "ul. Test 1",
                    description = "Attempt",
                    supervisorId = adminA.id
                )
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.fieldErrors.supervisorId") { exists() }
        }
        mockMvc.post("/api/v1/projects/${projectA.id}/stages/$stageAId/assignments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            contentType = MediaType.APPLICATION_JSON
            content = """{"userIds":["${workerB.id}"]}"""
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.fieldErrors.userIds") { exists() }
        }

        mockMvc.post("/api/v1/projects/${projectA.id}/comments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
            contentType = MediaType.APPLICATION_JSON
            content = """{"content":"Cross-tenant comment attempt"}"""
        }.andExpect { status { isNotFound() } }

        // Cross-tenant list filtering on users and notifications + read-all isolation
        mockMvc.get("/api/v1/users") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(2) }
        }
        mockMvc.get("/api/v1/notifications") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.unreadCount") { value(0) }
            jsonPath("$.totalElements") { value(0) }
        }
        mockMvc.post("/api/v1/notifications/read-all") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
        }.andExpect { status { isNoContent() } }
        mockMvc.get("/api/v1/notifications") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.unreadCount") { value(1) }
        }

        // Same Idempotency-Key across different companies does not collide
        val projectB = createProject(adminBToken, "Beta Project", adminB.id)
        val sharedKey = "idem-shared-cross-tenant-1"
        mockMvc.post("/api/v1/projects/${projectA.id}/comments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            header("Idempotency-Key", sharedKey)
            contentType = MediaType.APPLICATION_JSON
            content = """{"content":"Firma A comment"}"""
        }.andExpect { status { isCreated() } }
        mockMvc.post("/api/v1/projects/${projectB.id}/comments") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminBToken")
            header("Idempotency-Key", sharedKey)
            contentType = MediaType.APPLICATION_JSON
            content = """{"content":"Firma B comment"}"""
        }.andExpect { status { isCreated() } }

        // Physical file cleanup check
        fileStorageService.deleteIfExists(attachmentEntity.storageKey)
    }

    @Test
    fun `same username logs into separate companies with isolated rate-limit buckets`() {
        val alfaAuth = login("alfa-bud", "t.nowak")
        val betaAuth = login("beta-rem", "t.nowak")
        assertNotEquals(alfaAuth.user.id, betaAuth.user.id)
        assertEquals(companyA.id, alfaAuth.user.companyId)
        assertEquals("alfa-bud", alfaAuth.user.companySlug)
        assertEquals(companyB.id, betaAuth.user.companyId)
        assertEquals("beta-rem", betaAuth.user.companySlug)

        // Exhaust failed login attempts on alfa-bud/t.nowak -> beta-rem/t.nowak must still succeed
        repeat(5) {
            mockMvc.post("/api/v1/auth/login") {
                contentType = MediaType.APPLICATION_JSON
                content = objectMapper.writeValueAsString(
                    LoginRequest(companySlug = "alfa-bud", username = "t.nowak", password = "WrongPassword!")
                )
            }.andExpect { status { isUnauthorized() } }
        }
        mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                LoginRequest(companySlug = "alfa-bud", username = "t.nowak", password = PASSWORD)
            )
        }.andExpect { status { isTooManyRequests() } }

        // beta-rem/t.nowak is unaffected
        login("beta-rem", "t.nowak")
    }

    @Test
    fun `suspending a company immediately cuts off JWT, refresh, login, and password reset without affecting other companies`() {
        val superToken = login(null, "superadmin").accessToken
        val alfaTokens = login("alfa-bud", "admin")
        val betaTokens = login("beta-rem", "admin")

        // Create active password reset token for adminA
        val resetTokenId = UUID.randomUUID()
        val generated = passwordResetCodeGenerator.generate(adminA.id, resetTokenId)
        val now = clock.instant()
        passwordResetTokenRepository.save(
            PasswordResetTokenEntity(
                id = resetTokenId,
                userId = adminA.id,
                codeHash = generated.codeHash,
                channel = pl.justdoneit.auth.PasswordResetChannel.EMAIL,
                failedAttempts = 0,
                expiresAt = now.plus(Duration.ofMinutes(15)),
                createdAt = now
            )
        )

        // Prime auth cache for adminA
        mockMvc.get("/api/v1/me") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${alfaTokens.accessToken}")
        }.andExpect { status { isOk() } }

        // Suspend companyA
        mockMvc.patch("/api/v1/platform/companies/${companyA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $superToken")
            contentType = MediaType.APPLICATION_JSON
            content = """{"isActive":false}"""
        }.andExpect {
            status { isOk() }
            jsonPath("$.isActive") { value(false) }
        }

        // Immediate JWT cutoff for companyA
        mockMvc.get("/api/v1/me") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${alfaTokens.accessToken}")
        }.andExpect { status { isUnauthorized() } }

        // Refresh cutoff for companyA
        mockMvc.post("/api/v1/auth/refresh") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(RefreshRequest(alfaTokens.refreshToken))
        }.andExpect { status { isUnauthorized() } }

        // Login neutral 401 for suspended company
        mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                LoginRequest(companySlug = "alfa-bud", username = "admin", password = PASSWORD)
            )
        }.andExpect { status { isUnauthorized() } }

        // Forgot password remains neutral 202 and confirm fails with 400
        mockMvc.post("/api/v1/auth/forgot-password") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(ForgotPasswordRequest("alfa-bud", "admin@alfa.pl"))
        }.andExpect { status { isAccepted() } }
        mockMvc.post("/api/v1/auth/reset-password/confirm") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ConfirmPasswordResetRequest("alfa-bud", "admin@alfa.pl", generated.formattedCode, "NewStrongPass123!")
            )
        }.andExpect { status { isBadRequest() } }

        // Company B is completely unaffected
        mockMvc.get("/api/v1/me") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${betaTokens.accessToken}")
        }.andExpect { status { isOk() } }

        // Reactivate companyA -> old pre-suspension JWT/refresh remain permanently revoked, fresh login works
        mockMvc.patch("/api/v1/platform/companies/${companyA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $superToken")
            contentType = MediaType.APPLICATION_JSON
            content = """{"isActive":true}"""
        }.andExpect {
            status { isOk() }
            jsonPath("$.isActive") { value(true) }
        }
        mockMvc.get("/api/v1/me") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${alfaTokens.accessToken}")
        }.andExpect { status { isUnauthorized() } }
        mockMvc.post("/api/v1/auth/refresh") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(RefreshRequest(alfaTokens.refreshToken))
        }.andExpect { status { isUnauthorized() } }
        login("alfa-bud", "admin")
    }

    @Test
    fun `enforces SUPER_ADMIN RBAC, platform company CRUD, stats, limits, and blocks company ADMIN from SUPER_ADMIN escalation`() {
        val superToken = login(null, "superadmin").accessToken
        val adminAToken = login("alfa-bud", "admin").accessToken

        // SUPER_ADMIN is strictly blocked from company-scoped endpoints (RODO)
        mockMvc.get("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $superToken")
        }.andExpect { status { isForbidden() } }
        mockMvc.get("/api/v1/users") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $superToken")
        }.andExpect { status { isForbidden() } }
        mockMvc.get("/api/v1/notifications") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $superToken")
        }.andExpect { status { isForbidden() } }

        // Company ADMIN is strictly blocked from platform endpoints and cannot create/promote SUPER_ADMIN
        mockMvc.get("/api/v1/platform/companies") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
        }.andExpect { status { isForbidden() } }
        mockMvc.post("/api/v1/users") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateUserRequest(
                    username = "fake.super",
                    fullName = "Fake Super",
                    specialization = "hacker",
                    role = UserRole.SUPER_ADMIN
                )
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.fieldErrors.role") { exists() }
        }
        mockMvc.patch("/api/v1/users/${workerA.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminAToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateUserRequest(role = UserRole.SUPER_ADMIN))
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.fieldErrors.role") { exists() }
        }

        // SUPER_ADMIN creates a new company with maxUsers=1 and maxProjects=1
        val createdBody = mockMvc.post("/api/v1/platform/companies") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $superToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateCompanyRequest(
                    slug = "Gamma-Build",
                    name = "Gamma Build Sp. z o.o.",
                    maxUsers = 1,
                    maxProjects = 1,
                    admin = CreateCompanyAdminRequest(
                        username = "g.admin",
                        fullName = "Grzegorz Admin",
                        email = "g@gamma.pl"
                    )
                )
            )
        }.andExpect {
            status { isCreated() }
            jsonPath("$.company.slug") { value("gamma-build") }
            jsonPath("$.company.stats.usersCount") { value(1) }
            jsonPath("$.admin.mustChangePassword") { value(true) }
            jsonPath("$.temporaryPassword") { isNotEmpty() }
        }.andReturn().response.contentAsString
        val created = objectMapper.readValue(createdBody, CreateCompanyResponse::class.java)
        val gammaAdminTempPass = checkNotNull(created.temporaryPassword)

        // Duplicate slug -> 409 COMPANY_SLUG_ALREADY_EXISTS
        mockMvc.post("/api/v1/platform/companies") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $superToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateCompanyRequest(
                    slug = "gamma-build",
                    name = "Duplicate",
                    admin = CreateCompanyAdminRequest(username = "dup.admin", fullName = "Dup")
                )
            )
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(CompanyErrorCodes.COMPANY_SLUG_ALREADY_EXISTS) }
        }

        // Login new admin, change temp password, then verify maxUsers=1 and maxProjects=1 limits
        val gammaLogin = login("gamma-build", "g.admin", gammaAdminTempPass)
        val gammaChanged = mockMvc.post("/api/v1/auth/change-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${gammaLogin.accessToken}")
            contentType = MediaType.APPLICATION_JSON
            content = """{"currentPassword":"$gammaAdminTempPass","newPassword":"GammaNewPassword123!"}"""
        }.andExpect { status { isOk() } }.andReturn().response.contentAsString
        val gammaToken = objectMapper.readTree(gammaChanged).get("accessToken").asString()

        mockMvc.post("/api/v1/users") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $gammaToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateUserRequest(username = "second.user", fullName = "Second", specialization = "malarz", role = UserRole.WORKER)
            )
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(CompanyErrorCodes.COMPANY_USER_LIMIT_EXCEEDED) }
        }

        val gammaProject = createProject(gammaToken, "Gamma Job 1", created.admin.id)
        val pdfBytes = "%PDF-1.4\n%gamma\n".toByteArray(Charsets.US_ASCII)
        mockMvc.multipart("/api/v1/projects/${gammaProject.id}/attachments") {
            file(MockMultipartFile("file", "g.pdf", "application/pdf", pdfBytes))
            param("type", "PLAN_PDF")
            header(HttpHeaders.AUTHORIZATION, "Bearer $gammaToken")
        }.andExpect { status { isCreated() } }

        mockMvc.post("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $gammaToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateProjectRequest(
                    title = "Gamma Job 2",
                    address = "ul. Limitowa 2",
                    description = "Over limit",
                    supervisorId = created.admin.id
                )
            )
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value(CompanyErrorCodes.COMPANY_PROJECT_LIMIT_EXCEEDED) }
        }

        // Verify accurate stats on GET /api/v1/platform/companies/{id}
        mockMvc.get("/api/v1/platform/companies/${created.company.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $superToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.stats.usersCount") { value(1) }
            jsonPath("$.stats.activeUsersCount") { value(1) }
            jsonPath("$.stats.projectsCount") { value(1) }
            jsonPath("$.stats.storageUsedBytes") { value(pdfBytes.size) }
        }

        // Reserved slug -> 400 validation error
        mockMvc.post("/api/v1/platform/companies") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $superToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateCompanyRequest(
                    slug = "superadmin",
                    name = "Reserved",
                    admin = CreateCompanyAdminRequest(username = "res.admin", fullName = "Reserved")
                )
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.fieldErrors.slug") { exists() }
        }

        // List companies search, isActive filter, and missing company -> 404
        mockMvc.get("/api/v1/platform/companies?search=gamma&isActive=true") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $superToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(1) }
            jsonPath("$.content[0].slug") { value("gamma-build") }
        }
        mockMvc.get("/api/v1/platform/companies/${UUID.randomUUID()}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $superToken")
        }.andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value(CompanyErrorCodes.COMPANY_NOT_FOUND) }
        }

        // Update company validation: contradictory clearMaxUsers + maxUsers -> 400, blank name -> 400
        mockMvc.patch("/api/v1/platform/companies/${created.company.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $superToken")
            contentType = MediaType.APPLICATION_JSON
            content = """{"maxUsers":5,"clearMaxUsers":true}"""
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.fieldErrors.maxUsers") { exists() }
        }
        mockMvc.patch("/api/v1/platform/companies/${created.company.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $superToken")
            contentType = MediaType.APPLICATION_JSON
            content = """{"name":"   "}"""
        }.andExpect { status { isBadRequest() } }

        // Clear limits works
        mockMvc.patch("/api/v1/platform/companies/${created.company.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $superToken")
            contentType = MediaType.APPLICATION_JSON
            content = """{"clearMaxUsers":true,"clearMaxProjects":true}"""
        }.andExpect {
            status { isOk() }
            jsonPath("$.maxUsers") { doesNotExist() }
            jsonPath("$.maxProjects") { doesNotExist() }
        }

        // Non-ADMIN or cross-company userId on reset-password -> 404
        mockMvc.post("/api/v1/platform/companies/${created.company.id}/admins/${workerA.id}/reset-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $superToken")
        }.andExpect { status { isNotFound() } }

        // Emergency admin password reset by SUPER_ADMIN invalidates previous token
        val resetBody = mockMvc.post("/api/v1/platform/companies/${created.company.id}/admins/${created.admin.id}/reset-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $superToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.userId") { value(created.admin.id.toString()) }
            jsonPath("$.temporaryPassword") { isNotEmpty() }
        }.andReturn().response.contentAsString
        val resetResp = objectMapper.readValue(resetBody, ResetPasswordResponse::class.java)
        assertNotNull(resetResp.temporaryPassword)

        mockMvc.get("/api/v1/me") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $gammaToken")
        }.andExpect { status { isUnauthorized() } }

        val gammaResetLogin = login("gamma-build", "g.admin", resetResp.temporaryPassword)
        assertEquals(true, gammaResetLogin.user.mustChangePassword)

        // Cleanup files
        attachmentRepository.findAll().forEach { fileStorageService.deleteIfExists(it.storageKey) }
    }

    @Test
    fun `BootstrapSuperAdminRunner creates initial SUPER_ADMIN only once`() {
        userRepository.delete(superAdmin)
        val runner = BootstrapSuperAdminRunner(
            properties = BootstrapSuperAdminProperties(
                username = "Root.Platform",
                password = "PlatformBootstrapPass123!",
                fullName = "Root Platform"
            ),
            userRepository = userRepository,
            usernameNormalizer = UsernameNormalizer(),
            emailNormalizer = EmailNormalizer(),
            phoneNumberNormalizer = PhoneNumberNormalizer(),
            passwordEncoder = passwordEncoder,
            clock = clock
        )
        runner.run(DefaultApplicationArguments())
        val created = userRepository.findByCompanyIdIsNullAndUsername("root.platform")
        assertNotNull(created)
        assertEquals(UserRole.SUPER_ADMIN, created?.role)
        assertEquals(null, created?.companyId)

        // Running a second time is a safe no-op
        runner.run(DefaultApplicationArguments())
        assertEquals(1, userRepository.findAll().count { it.role == UserRole.SUPER_ADMIN })
    }

    private fun createProject(token: String, title: String, supervisorId: UUID): ProjectDetailsResponse {
        val body = mockMvc.post("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $token")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateProjectRequest(
                    title = title,
                    address = "ul. Testowa 1",
                    description = "Opis $title",
                    supervisorId = supervisorId
                )
            )
        }.andExpect { status { isCreated() } }.andReturn().response.contentAsString
        return objectMapper.readValue(body, ProjectDetailsResponse::class.java)
    }

    private fun login(companySlug: String?, username: String, password: String = PASSWORD): AuthTokenResponse {
        val body = mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                LoginRequest(companySlug = companySlug, username = username, password = password)
            )
        }.andExpect { status { isOk() } }.andReturn().response.contentAsString
        return objectMapper.readValue(body, AuthTokenResponse::class.java)
    }

    companion object {
        private const val PASSWORD = "TenantPassword123!"
    }
}

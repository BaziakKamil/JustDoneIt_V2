package pl.justdoneit.user

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.DefaultApplicationArguments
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
import pl.justdoneit.auth.RefreshRequest
import pl.justdoneit.auth.RefreshTokenRepository
import pl.justdoneit.auth.UserAuthStateCache
import pl.justdoneit.shared.CompanySlugNormalizer
import pl.justdoneit.shared.EmailNormalizer
import pl.justdoneit.shared.PhoneNumberNormalizer
import pl.justdoneit.shared.UserRole
import pl.justdoneit.shared.UsernameNormalizer
import tools.jackson.databind.ObjectMapper
import java.time.Clock
import java.util.UUID

class UserManagementIntegrationTest : IntegrationTestBase() {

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
    private lateinit var refreshTokenRepository: RefreshTokenRepository

    @Autowired
    private lateinit var passwordEncoder: PasswordEncoder

    @Autowired
    private lateinit var usernameNormalizer: UsernameNormalizer

    @Autowired
    private lateinit var emailNormalizer: EmailNormalizer

    @Autowired
    private lateinit var phoneNumberNormalizer: PhoneNumberNormalizer

    @Autowired
    private lateinit var loginRateLimiter: LoginRateLimiter

    @Autowired
    private lateinit var userAuthStateCache: UserAuthStateCache

    @Autowired
    private lateinit var clock: Clock

    private lateinit var admin: UserEntity
    private lateinit var supervisor: UserEntity
    private lateinit var worker: UserEntity
    private lateinit var inactiveWorker: UserEntity

    private lateinit var testCompany: CompanyEntity

    @BeforeEach
    fun setUp() {
        loginRateLimiter.clear()
        userAuthStateCache.evictAll()
        resetDatabase()
        testCompany = ensureTestCompany()

        val now = clock.instant()
        val encoded = checkNotNull(passwordEncoder.encode(PASSWORD))

        admin = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "admin",
                fullName = "Szef Admin",
                email = "admin@justdoneit.pl",
                phone = "+48500000001",
                specialization = "admin",
                role = UserRole.ADMIN,
                passwordHash = encoded,
                isActive = true,
                createdAt = now.minusSeconds(300)
            )
        )
        supervisor = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "m.brygadzista",
                fullName = "Brygadzista Marek",
                email = "marek@justdoneit.pl",
                phone = "+48500000002",
                specialization = "brygadzista",
                role = UserRole.SUPERVISOR,
                passwordHash = encoded,
                isActive = true,
                createdAt = now.minusSeconds(200)
            )
        )
        worker = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "j.glazurnik",
                fullName = "Jan Glazurnik",
                email = "jan@justdoneit.pl",
                phone = "+48500000003",
                specialization = "glazurnik",
                role = UserRole.WORKER,
                passwordHash = encoded,
                isActive = true,
                createdAt = now.minusSeconds(100)
            )
        )
        inactiveWorker = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "b.pracownik",
                fullName = "Byly Pracownik",
                phone = "+48500000004",
                specialization = "malarz",
                role = UserRole.WORKER,
                passwordHash = encoded,
                isActive = false,
                createdAt = now
            )
        )
    }

    @Test
    fun `GET me returns authenticated user profile for all roles and allows mustChangePassword`() {
        mockMvc.get("/api/v1/me")
            .andExpect { status { isUnauthorized() } }

        worker.mustChangePassword = true
        userRepository.save(worker)

        val workerTokens = login(worker.username, PASSWORD)
        val body = mockMvc.get("/api/v1/me") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${workerTokens.accessToken}")
        }.andExpect {
            status { isOk() }
            jsonPath("$.id") { value(worker.id.toString()) }
            jsonPath("$.username") { value("j.glazurnik") }
            jsonPath("$.email") { value("jan@justdoneit.pl") }
            jsonPath("$.fullName") { value("Jan Glazurnik") }
            jsonPath("$.role") { value("WORKER") }
            jsonPath("$.mustChangePassword") { value(true) }
            jsonPath("$.passwordHash") { doesNotExist() }
        }.andReturn().response.contentAsString

        assertFalse(body.contains("passwordHash"))
    }

    @Test
    fun `GET users enforces role permission matrix and pagination`() {
        val adminToken = login(admin.username, PASSWORD).accessToken
        val supervisorToken = login(supervisor.username, PASSWORD).accessToken
        val workerToken = login(worker.username, PASSWORD).accessToken

        // ADMIN sees all 4 users (active + inactive)
        mockMvc.get("/api/v1/users?page=0&size=10&sort=fullName,asc") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(4) }
            jsonPath("$.page") { value(0) }
            jsonPath("$.size") { value(10) }
            jsonPath("$.content[0].fullName") { value("Brygadzista Marek") }
        }

        // ADMIN can filter by search (username, email, specialization) and sort by username
        mockMvc.get("/api/v1/users?search=glazur&isActive=true") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(1) }
            jsonPath("$.content[0].id") { value(worker.id.toString()) }
        }

        mockMvc.get("/api/v1/users?search=marek@justdoneit&sort=username,asc") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(1) }
            jsonPath("$.content[0].username") { value("m.brygadzista") }
        }

        // SQL LIKE wildcards (%, _) are escaped and treated literally
        mockMvc.get("/api/v1/users?search=%25") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(0) }
        }

        // SUPERVISOR sees ONLY active users by default, and gets an empty page when requesting isActive=false
        mockMvc.get("/api/v1/users") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(3) }
        }

        mockMvc.get("/api/v1/users?isActive=false") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(0) }
        }

        // WORKER gets 403 Forbidden
        mockMvc.get("/api/v1/users") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerToken")
        }.andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("FORBIDDEN") }
        }
    }

    @Test
    fun `GET users by id enforces ADMIN full read, SUPERVISOR active-only read, and WORKER 403`() {
        val adminToken = login(admin.username, PASSWORD).accessToken
        val supervisorToken = login(supervisor.username, PASSWORD).accessToken
        val workerToken = login(worker.username, PASSWORD).accessToken

        // ADMIN can read inactive user
        mockMvc.get("/api/v1/users/${inactiveWorker.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.id") { value(inactiveWorker.id.toString()) }
            jsonPath("$.isActive") { value(false) }
        }

        // SUPERVISOR can read active user, but gets 404 for inactive user
        mockMvc.get("/api/v1/users/${worker.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.id") { value(worker.id.toString()) }
        }

        mockMvc.get("/api/v1/users/${inactiveWorker.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
        }.andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("NOT_FOUND") }
        }

        // WORKER gets 403 Forbidden
        mockMvc.get("/api/v1/users/${worker.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerToken")
        }.andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("FORBIDDEN") }
        }
    }

    @Test
    fun `POST users allows ADMIN with generated or explicit password and denies SUPERVISOR and WORKER`() {
        val adminToken = login(admin.username, PASSWORD).accessToken
        val supervisorToken = login(supervisor.username, PASSWORD).accessToken
        val workerToken = login(worker.username, PASSWORD).accessToken

        // 1. Without password and without optional email/phone -> succeeds and generates temporaryPassword
        val generatedResult = mockMvc.post("/api/v1/users") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateUserRequest(
                    username = "Nowy.Hydraulik",
                    fullName = "Nowy Hydraulik",
                    email = "Hydraulik@JustDoneIt.pl",
                    phone = "500 111 222",
                    specialization = "hydraulik",
                    role = UserRole.WORKER
                )
            )
        }.andExpect {
            status { isCreated() }
            jsonPath("$.user.username") { value("nowy.hydraulik") }
            jsonPath("$.user.email") { value("hydraulik@justdoneit.pl") }
            jsonPath("$.user.phone") { value("+48500111222") }
            jsonPath("$.user.mustChangePassword") { value(true) }
            jsonPath("$.user.isActive") { value(true) }
            jsonPath("$.temporaryPassword") { isNotEmpty() }
        }.andReturn()

        val created = objectMapper.readValue(generatedResult.response.contentAsString, CreateUserResponse::class.java)
        val tempPassword = checkNotNull(created.temporaryPassword)
        val createdLogin = login("nowy.hydraulik", tempPassword)
        assertTrue(createdLogin.user.mustChangePassword)

        // 2. With explicit password and NO email/phone (both optional!) -> temporaryPassword is null, mustChangePassword = true
        val explicitResult = mockMvc.post("/api/v1/users") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateUserRequest(
                    username = "nowy_elektryk",
                    fullName = "Nowy Elektryk",
                    specialization = "elektryk",
                    role = UserRole.SUPERVISOR,
                    password = "ExplicitInitPassword1!"
                )
            )
        }.andExpect {
            status { isCreated() }
            jsonPath("$.user.username") { value("nowy_elektryk") }
            jsonPath("$.user.email") { doesNotExist() }
            jsonPath("$.user.phone") { doesNotExist() }
            jsonPath("$.user.mustChangePassword") { value(true) }
        }.andReturn()
        val explicitCreated = objectMapper.readValue(explicitResult.response.contentAsString, CreateUserResponse::class.java)
        assertNull(explicitCreated.temporaryPassword)
        login("nowy_elektryk", "ExplicitInitPassword1!")

        // 3. Duplicate normalized username, email, and phone -> 409 conflicts
        mockMvc.post("/api/v1/users") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateUserRequest(
                    username = "NOWY.HYDRAULIK",
                    fullName = "Duplikat User",
                    specialization = "malarz",
                    role = UserRole.WORKER
                )
            )
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("USERNAME_ALREADY_EXISTS") }
        }

        mockMvc.post("/api/v1/users") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateUserRequest(
                    username = "dup_email_user",
                    fullName = "Duplikat Email",
                    email = "HYDRAULIK@justdoneit.pl",
                    specialization = "malarz",
                    role = UserRole.WORKER
                )
            )
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("EMAIL_ALREADY_EXISTS") }
        }

        mockMvc.post("/api/v1/users") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateUserRequest(
                    username = "dup_phone_user",
                    fullName = "Duplikat",
                    phone = "500-111-222",
                    specialization = "malarz",
                    role = UserRole.WORKER
                )
            )
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("PHONE_ALREADY_EXISTS") }
        }

        // 4. Blank 10-space password & invalid username/email/phone -> 400 VALIDATION_ERROR
        mockMvc.post("/api/v1/users") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateUserRequest(
                    username = "a!",
                    fullName = "Bledny",
                    email = "not-an-email",
                    phone = "not-a-phone",
                    specialization = "malarz",
                    role = UserRole.WORKER,
                    password = "          "
                )
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
            jsonPath("$.fieldErrors.username") { isNotEmpty() }
            jsonPath("$.fieldErrors.email") { isNotEmpty() }
            jsonPath("$.fieldErrors.phone") { isNotEmpty() }
            jsonPath("$.fieldErrors.password") { isNotEmpty() }
        }

        // 5. SUPERVISOR & WORKER -> 403
        listOf(supervisorToken, workerToken).forEach { token ->
            mockMvc.post("/api/v1/users") {
                header(HttpHeaders.AUTHORIZATION, "Bearer $token")
                contentType = MediaType.APPLICATION_JSON
                content = objectMapper.writeValueAsString(
                    CreateUserRequest(
                        username = "blocked_user",
                        fullName = "Blocked",
                        phone = "500999888",
                        specialization = "malarz",
                        role = UserRole.WORKER
                    )
                )
            }.andExpect {
                status { isForbidden() }
                jsonPath("$.code") { value("FORBIDDEN") }
            }
        }
    }

    @Test
    fun `PATCH users updates user, invalidates sessions immediately on deactivation, and guards admin self-lockout`() {
        val adminToken = login(admin.username, PASSWORD).accessToken
        val supervisorToken = login(supervisor.username, PASSWORD).accessToken
        val workerTokens = login(worker.username, PASSWORD)

        // Populate worker auth state cache
        mockMvc.get("/api/v1/me") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${workerTokens.accessToken}")
        }.andExpect { status { isOk() } }

        // ADMIN updates and deactivates worker
        mockMvc.patch("/api/v1/users/${worker.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                UpdateUserRequest(
                    fullName = "Jan Glazurnik Senior",
                    specialization = "glazurnik / wykończenia",
                    isActive = false
                )
            )
        }.andExpect {
            status { isOk() }
            jsonPath("$.fullName") { value("Jan Glazurnik Senior") }
            jsonPath("$.isActive") { value(false) }
        }

        // Worker's existing JWT and refresh token are immediately rejected
        mockMvc.get("/api/v1/me") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${workerTokens.accessToken}")
        }.andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("UNAUTHORIZED") }
        }

        mockMvc.post("/api/v1/auth/refresh") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(RefreshRequest(workerTokens.refreshToken))
        }.andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("INVALID_TOKEN") }
        }

        // Admin cannot deactivate self or change own role
        mockMvc.patch("/api/v1/users/${admin.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateUserRequest(isActive = false))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("CANNOT_DEACTIVATE_SELF") }
        }

        mockMvc.patch("/api/v1/users/${admin.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateUserRequest(role = UserRole.WORKER))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("CANNOT_CHANGE_OWN_ROLE") }
        }

        // SUPERVISOR -> 403 on PATCH
        mockMvc.patch("/api/v1/users/${worker.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateUserRequest(fullName = "Nope"))
        }.andExpect {
            status { isForbidden() }
        }

        // Reactivate worker and verify WORKER gets 403 on PATCH, plus immediate role downgrade cache eviction on supervisor
        mockMvc.patch("/api/v1/users/${worker.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateUserRequest(isActive = true))
        }.andExpect {
            status { isOk() }
            jsonPath("$.isActive") { value(true) }
        }

        val reactivatedWorkerToken = login(worker.username, PASSWORD).accessToken
        mockMvc.patch("/api/v1/users/${admin.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $reactivatedWorkerToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateUserRequest(fullName = "Hacked"))
        }.andExpect {
            status { isForbidden() }
        }

        // Duplicate username, email, and phone on PATCH -> 409 conflicts
        mockMvc.patch("/api/v1/users/${worker.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateUserRequest(username = supervisor.username))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("USERNAME_ALREADY_EXISTS") }
        }

        mockMvc.patch("/api/v1/users/${worker.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateUserRequest(email = supervisor.email))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("EMAIL_ALREADY_EXISTS") }
        }

        mockMvc.patch("/api/v1/users/${worker.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateUserRequest(phone = supervisor.phone))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("PHONE_ALREADY_EXISTS") }
        }

        // Updating username & email succeeds with normalization
        mockMvc.patch("/api/v1/users/${worker.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                UpdateUserRequest(username = "Jan.Senior", email = "Jan.Senior@JustDoneIt.pl")
            )
        }.andExpect {
            status { isOk() }
            jsonPath("$.username") { value("jan.senior") }
            jsonPath("$.email") { value("jan.senior@justdoneit.pl") }
        }

        // Immediate cache eviction on role downgrade (SUPERVISOR -> WORKER)
        mockMvc.get("/api/v1/users") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
        }.andExpect { status { isOk() } }

        mockMvc.patch("/api/v1/users/${supervisor.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateUserRequest(role = UserRole.WORKER))
        }.andExpect { status { isOk() } }

        // Role downgrade immediately invalidates old JWT (401) and new session gets 403 on /users
        mockMvc.get("/api/v1/users") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
        }.andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("UNAUTHORIZED") }
        }

        val demotedToken = login(supervisor.username, PASSWORD).accessToken
        mockMvc.get("/api/v1/users") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $demotedToken")
        }.andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("FORBIDDEN") }
        }
    }

    @Test
    fun `POST reset-password generates temporary password, forces change, revokes sessions, and is ADMIN-only`() {
        val adminToken = login(admin.username, PASSWORD).accessToken
        val supervisorToken = login(supervisor.username, PASSWORD).accessToken
        val workerTokens = login(worker.username, PASSWORD)

        // SUPERVISOR & WORKER -> 403
        listOf(supervisorToken, workerTokens.accessToken).forEach { token ->
            mockMvc.post("/api/v1/users/${worker.id}/reset-password") {
                header(HttpHeaders.AUTHORIZATION, "Bearer $token")
            }.andExpect {
                status { isForbidden() }
            }
        }

        // Inactive user -> 409 USER_INACTIVE
        mockMvc.post("/api/v1/users/${inactiveWorker.id}/reset-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("USER_INACTIVE") }
        }

        // Unknown user -> 404
        mockMvc.post("/api/v1/users/${UUID.randomUUID()}/reset-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isNotFound() }
        }

        // ADMIN resets worker's password
        val resetResult = mockMvc.post("/api/v1/users/${worker.id}/reset-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.userId") { value(worker.id.toString()) }
            jsonPath("$.temporaryPassword") { isNotEmpty() }
        }.andReturn()

        val reset = objectMapper.readValue(resetResult.response.contentAsString, ResetPasswordResponse::class.java)
        assertNotNull(reset.temporaryPassword)

        // Old refresh token is revoked
        mockMvc.post("/api/v1/auth/refresh") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(RefreshRequest(workerTokens.refreshToken))
        }.andExpect {
            status { isUnauthorized() }
        }

        // Worker logs in with temporary password and sees mustChangePassword = true
        val newTokens = login(worker.username, reset.temporaryPassword)
        assertTrue(newTokens.user.mustChangePassword)

        // Protected non-whitelisted endpoints return 403 PASSWORD_CHANGE_REQUIRED
        mockMvc.get("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${newTokens.accessToken}")
        }.andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("PASSWORD_CHANGE_REQUIRED") }
        }
    }

    @Test
    fun `BootstrapAdminRunner creates initial admin only when users table is empty`() {
        refreshTokenRepository.deleteAll()
        userRepository.deleteAll()

        val runner = BootstrapAdminRunner(
            properties = BootstrapAdminProperties(
                companySlug = DEFAULT_COMPANY_SLUG,
                companyName = DEFAULT_COMPANY_NAME,
                username = "Szef.Admin",
                password = "BootstrapAdminPassword1!",
                fullName = "Pierwszy Szef",
                email = "Szef@JustDoneIt.pl",
                phone = "500 777 888",
                specialization = "admin"
            ),
            companyRepository = companyRepository,
            userRepository = userRepository,
            companySlugNormalizer = CompanySlugNormalizer(),
            usernameNormalizer = usernameNormalizer,
            emailNormalizer = emailNormalizer,
            phoneNumberNormalizer = phoneNumberNormalizer,
            passwordEncoder = passwordEncoder,
            clock = clock
        )

        runner.run(DefaultApplicationArguments())
        val created = userRepository.findByCompanyIdAndUsername(testCompany.id, "szef.admin")
        assertNotNull(created)
        assertEquals("szef@justdoneit.pl", created?.email)
        assertEquals("+48500777888", created?.phone)
        assertEquals(UserRole.ADMIN, created?.role)
        assertEquals(true, created?.mustChangePassword)

        // Running again when users exist is a no-op
        runner.run(DefaultApplicationArguments())
        assertEquals(1L, userRepository.count())

        // Partial BootstrapAdminProperties configuration fails fast
        assertThrows(IllegalArgumentException::class.java) {
            BootstrapAdminProperties(username = "szef.admin", password = "")
        }
        assertThrows(IllegalArgumentException::class.java) {
            BootstrapAdminProperties(username = "", password = "SomePassword123!")
        }
    }

    @Test
    fun `SUPERVISOR receives minimized PII on GET users and cannot search by email or phone`() {
        worker.mustChangePassword = true
        userRepository.save(worker)

        val adminToken = login(admin.username, PASSWORD).accessToken
        val supervisorToken = login(supervisor.username, PASSWORD).accessToken

        // SUPERVISOR GET /users/{workerId}: email redacted, mustChangePassword hidden, work phone retained
        mockMvc.get("/api/v1/users/${worker.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.username") { value("j.glazurnik") }
            jsonPath("$.email") { doesNotExist() }
            jsonPath("$.phone") { value("+48500000003") }
            jsonPath("$.mustChangePassword") { value(false) }
        }

        // SUPERVISOR GET /users/{adminId}: both email AND ADMIN recovery phone are redacted
        mockMvc.get("/api/v1/users/${admin.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.username") { value("admin") }
            jsonPath("$.email") { doesNotExist() }
            jsonPath("$.phone") { doesNotExist() }
            jsonPath("$.mustChangePassword") { value(false) }
        }

        // SUPERVISOR cannot probe users by private email or phone via search query
        mockMvc.get("/api/v1/users?search=jan@justdoneit.pl") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(0) }
        }
        mockMvc.get("/api/v1/users?search=500000003") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(0) }
        }
        // SUPERVISOR can still search by username / fullName / specialization
        mockMvc.get("/api/v1/users?search=glazurnik") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(1) }
            jsonPath("$.content[0].email") { doesNotExist() }
            jsonPath("$.content[0].mustChangePassword") { value(false) }
        }

        // SUPERVISOR GET /me still returns own full profile including email
        mockMvc.get("/api/v1/me") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $supervisorToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.email") { value("marek@justdoneit.pl") }
            jsonPath("$.phone") { value("+48500000002") }
        }

        // ADMIN retains full access including email, phone, mustChangePassword, and email search
        mockMvc.get("/api/v1/users?search=jan@justdoneit.pl") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(1) }
            jsonPath("$.content[0].email") { value("jan@justdoneit.pl") }
            jsonPath("$.content[0].mustChangePassword") { value(true) }
        }
    }

    private fun login(username: String, password: String): AuthTokenResponse {
        val result = mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = username, password = password))
        }.andExpect {
            status { isOk() }
        }.andReturn()

        return objectMapper.readValue(result.response.contentAsString, AuthTokenResponse::class.java)
    }
}

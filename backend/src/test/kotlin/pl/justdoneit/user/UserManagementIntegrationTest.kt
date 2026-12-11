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
import pl.justdoneit.auth.AuthTokenResponse
import pl.justdoneit.auth.LoginRateLimiter
import pl.justdoneit.auth.LoginRequest
import pl.justdoneit.auth.RefreshRequest
import pl.justdoneit.auth.RefreshTokenRepository
import pl.justdoneit.auth.UserAuthStateCache
import pl.justdoneit.shared.PhoneNumberNormalizer
import pl.justdoneit.shared.UserRole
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

    @BeforeEach
    fun setUp() {
        loginRateLimiter.clear()
        userAuthStateCache.evictAll()
        resetDatabase()

        val now = clock.instant()
        val encoded = checkNotNull(passwordEncoder.encode(PASSWORD))

        admin = userRepository.save(
            UserEntity(
                fullName = "Szef Admin",
                phone = "+48500000001",
                specialization = "admin",
                role = UserRole.ADMIN,
                passwordHash = encoded,
                isActive = true,
                createdAt = now.minusSeconds(300)
            )
        )
        supervisor = userRepository.save(
            UserEntity(
                fullName = "Brygadzista Marek",
                phone = "+48500000002",
                specialization = "brygadzista",
                role = UserRole.SUPERVISOR,
                passwordHash = encoded,
                isActive = true,
                createdAt = now.minusSeconds(200)
            )
        )
        worker = userRepository.save(
            UserEntity(
                fullName = "Jan Glazurnik",
                phone = "+48500000003",
                specialization = "glazurnik",
                role = UserRole.WORKER,
                passwordHash = encoded,
                isActive = true,
                createdAt = now.minusSeconds(100)
            )
        )
        inactiveWorker = userRepository.save(
            UserEntity(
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

        val workerTokens = login(worker.phone, PASSWORD)
        val body = mockMvc.get("/api/v1/me") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${workerTokens.accessToken}")
        }.andExpect {
            status { isOk() }
            jsonPath("$.id") { value(worker.id.toString()) }
            jsonPath("$.fullName") { value("Jan Glazurnik") }
            jsonPath("$.role") { value("WORKER") }
            jsonPath("$.mustChangePassword") { value(true) }
            jsonPath("$.passwordHash") { doesNotExist() }
        }.andReturn().response.contentAsString

        assertFalse(body.contains("passwordHash"))
    }

    @Test
    fun `GET users enforces role permission matrix and pagination`() {
        val adminToken = login(admin.phone, PASSWORD).accessToken
        val supervisorToken = login(supervisor.phone, PASSWORD).accessToken
        val workerToken = login(worker.phone, PASSWORD).accessToken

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

        // ADMIN can filter by search and isActive
        mockMvc.get("/api/v1/users?search=glazur&isActive=true") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect {
            status { isOk() }
            jsonPath("$.totalElements") { value(1) }
            jsonPath("$.content[0].id") { value(worker.id.toString()) }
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
        val adminToken = login(admin.phone, PASSWORD).accessToken
        val supervisorToken = login(supervisor.phone, PASSWORD).accessToken
        val workerToken = login(worker.phone, PASSWORD).accessToken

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
        val adminToken = login(admin.phone, PASSWORD).accessToken
        val supervisorToken = login(supervisor.phone, PASSWORD).accessToken
        val workerToken = login(worker.phone, PASSWORD).accessToken

        // 1. Without password -> generates temporaryPassword and sets mustChangePassword = true
        val generatedResult = mockMvc.post("/api/v1/users") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateUserRequest(
                    fullName = "Nowy Hydraulik",
                    phone = "500 111 222",
                    specialization = "hydraulik",
                    role = UserRole.WORKER
                )
            )
        }.andExpect {
            status { isCreated() }
            jsonPath("$.user.phone") { value("+48500111222") }
            jsonPath("$.user.mustChangePassword") { value(true) }
            jsonPath("$.user.isActive") { value(true) }
            jsonPath("$.temporaryPassword") { isNotEmpty() }
        }.andReturn()

        val created = objectMapper.readValue(generatedResult.response.contentAsString, CreateUserResponse::class.java)
        val tempPassword = checkNotNull(created.temporaryPassword)
        val createdLogin = login("+48500111222", tempPassword)
        assertTrue(createdLogin.user.mustChangePassword)

        // 2. With explicit password -> temporaryPassword is null, mustChangePassword = true
        val explicitResult = mockMvc.post("/api/v1/users") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateUserRequest(
                    fullName = "Nowy Elektryk",
                    phone = "+48 500 111 333",
                    specialization = "elektryk",
                    role = UserRole.SUPERVISOR,
                    password = "ExplicitInitPassword1!"
                )
            )
        }.andExpect {
            status { isCreated() }
            jsonPath("$.user.phone") { value("+48500111333") }
            jsonPath("$.user.mustChangePassword") { value(true) }
        }.andReturn()
        val explicitCreated = objectMapper.readValue(explicitResult.response.contentAsString, CreateUserResponse::class.java)
        assertNull(explicitCreated.temporaryPassword)
        login("+48500111333", "ExplicitInitPassword1!")

        // 3. Duplicate normalized phone -> 409 PHONE_ALREADY_EXISTS
        mockMvc.post("/api/v1/users") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateUserRequest(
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

        // 4. Blank 10-space password & invalid phone -> 400 VALIDATION_ERROR
        mockMvc.post("/api/v1/users") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                CreateUserRequest(
                    fullName = "Bledny",
                    phone = "not-a-phone",
                    specialization = "malarz",
                    role = UserRole.WORKER,
                    password = "          "
                )
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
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
        val adminToken = login(admin.phone, PASSWORD).accessToken
        val supervisorToken = login(supervisor.phone, PASSWORD).accessToken
        val workerTokens = login(worker.phone, PASSWORD)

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

        val reactivatedWorkerToken = login(worker.phone, PASSWORD).accessToken
        mockMvc.patch("/api/v1/users/${admin.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $reactivatedWorkerToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateUserRequest(fullName = "Hacked"))
        }.andExpect {
            status { isForbidden() }
        }

        // Duplicate phone on PATCH -> 409 PHONE_ALREADY_EXISTS
        mockMvc.patch("/api/v1/users/${worker.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateUserRequest(phone = supervisor.phone))
        }.andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("PHONE_ALREADY_EXISTS") }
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

        val demotedToken = login(supervisor.phone, PASSWORD).accessToken
        mockMvc.get("/api/v1/users") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $demotedToken")
        }.andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("FORBIDDEN") }
        }
    }

    @Test
    fun `POST reset-password generates temporary password, forces change, revokes sessions, and is ADMIN-only`() {
        val adminToken = login(admin.phone, PASSWORD).accessToken
        val supervisorToken = login(supervisor.phone, PASSWORD).accessToken
        val workerTokens = login(worker.phone, PASSWORD)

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
        val newTokens = login(worker.phone, reset.temporaryPassword)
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
                phone = "500 777 888",
                password = "BootstrapAdminPassword1!",
                fullName = "Pierwszy Szef",
                specialization = "admin"
            ),
            userRepository = userRepository,
            phoneNumberNormalizer = phoneNumberNormalizer,
            passwordEncoder = passwordEncoder,
            clock = clock
        )

        runner.run(DefaultApplicationArguments())
        val created = userRepository.findByPhone("+48500777888")
        assertNotNull(created)
        assertEquals(UserRole.ADMIN, created?.role)
        assertEquals(false, created?.mustChangePassword)

        // Running again when users exist is a no-op
        runner.run(DefaultApplicationArguments())
        assertEquals(1L, userRepository.count())

        // Partial BootstrapAdminProperties configuration fails fast
        assertThrows(IllegalArgumentException::class.java) {
            BootstrapAdminProperties(phone = "+48500777888", password = "")
        }
        assertThrows(IllegalArgumentException::class.java) {
            BootstrapAdminProperties(phone = "", password = "SomePassword123!")
        }
    }

    private fun login(phone: String, password: String): AuthTokenResponse {
        val result = mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(LoginRequest(phone = phone, password = password))
        }.andExpect {
            status { isOk() }
        }.andReturn()

        return objectMapper.readValue(result.response.contentAsString, AuthTokenResponse::class.java)
    }
}

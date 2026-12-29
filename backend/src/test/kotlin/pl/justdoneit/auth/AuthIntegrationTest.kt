package pl.justdoneit.auth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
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
import org.springframework.test.web.servlet.post
import pl.justdoneit.IntegrationTestBase
import pl.justdoneit.company.CompanyEntity
import pl.justdoneit.shared.UserRole
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserRepository
import tools.jackson.databind.ObjectMapper
import java.time.Clock
import java.time.temporal.ChronoUnit
import java.util.UUID

class AuthIntegrationTest : IntegrationTestBase() {

    companion object {
        private const val USER_USERNAME = "m.nowak"
        private const val USER_EMAIL = "marek.nowak@justdoneit.pl"
        private const val USER_PHONE = "+48501200300"
        private const val INITIAL_PASSWORD = "StrongPassword123!"
        private const val NEW_PASSWORD = "NewStrongPassword456!"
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
    private lateinit var refreshTokenGenerator: RefreshTokenGenerator

    @Autowired
    private lateinit var refreshTokenCleanupJob: RefreshTokenCleanupJob

    @Autowired
    private lateinit var loginRateLimiter: LoginRateLimiter

    @Autowired
    private lateinit var userAuthStateCache: UserAuthStateCache

    @Autowired
    private lateinit var userSessionService: UserSessionService

    @Autowired
    private lateinit var clock: Clock

    private lateinit var activeUser: UserEntity

    private lateinit var testCompany: CompanyEntity

    @BeforeEach
    fun setUp() {
        loginRateLimiter.clear()
        userAuthStateCache.evictAll()
        resetDatabase()
        testCompany = ensureTestCompany()

        activeUser = userRepository.save(
            UserEntity(companyId = testCompany.id, username = USER_USERNAME,
                fullName = "Marek Nowak",
                email = USER_EMAIL,
                phone = USER_PHONE,
                specialization = "hydraulik",
                role = UserRole.WORKER,
                passwordHash = checkNotNull(passwordEncoder.encode(INITIAL_PASSWORD)),
                mustChangePassword = true,
                isActive = true,
                createdAt = clock.instant()
            )
        )
    }

    @Test
    fun `logs in using case-insensitive username and never exposes passwordHash`() {
        val result = mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = "  M.Nowak  ", password = INITIAL_PASSWORD)
            )
        }.andExpect {
            status { isOk() }
            jsonPath("$.accessToken") { isNotEmpty() }
            jsonPath("$.refreshToken") { isNotEmpty() }
            jsonPath("$.expiresInSeconds") { value(900) }
            jsonPath("$.user.id") { value(activeUser.id.toString()) }
            jsonPath("$.user.username") { value(USER_USERNAME) }
            jsonPath("$.user.email") { value(USER_EMAIL) }
            jsonPath("$.user.phone") { value(USER_PHONE) }
            jsonPath("$.user.role") { value("WORKER") }
            jsonPath("$.user.mustChangePassword") { value(true) }
            jsonPath("$.user.passwordHash") { doesNotExist() }
        }.andReturn()

        val body = result.response.contentAsString
        assertFalse(body.contains("passwordHash"))
        assertFalse(body.contains(activeUser.passwordHash))
    }

    @Test
    fun `returns identical neutral 401 for wrong password, unknown username, invalid username, and inactive account`() {
        val inactiveUser = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "inactive.worker",
                fullName = "Nieaktywny Pracownik",
                phone = "+48509999888",
                specialization = "elektryk",
                role = UserRole.WORKER,
                passwordHash = checkNotNull(passwordEncoder.encode(INITIAL_PASSWORD)),
                isActive = false,
                createdAt = clock.instant()
            )
        )

        val invalidAttempts = listOf(
            LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = USER_USERNAME, password = "WrongPassword123!"),
            LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = "unknown.user", password = INITIAL_PASSWORD),
            LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = "bad username!", password = INITIAL_PASSWORD),
            LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = inactiveUser.username, password = INITIAL_PASSWORD)
        )

        val responses = invalidAttempts.map { request ->
            mockMvc.post("/api/v1/auth/login") {
                contentType = MediaType.APPLICATION_JSON
                content = objectMapper.writeValueAsString(request)
            }.andExpect {
                status { isUnauthorized() }
                content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
                jsonPath("$.code") { value("INVALID_CREDENTIALS") }
                jsonPath("$.detail") { value("Invalid username or password") }
            }.andReturn().response.contentAsString
        }

        assertEquals(1, responses.toSet().size)
    }

    @Test
    fun `rotates refresh token chain, stores hashed tokens, and isolates revocation to compromised family`() {
        val familyAStep1 = login(USER_USERNAME, INITIAL_PASSWORD)
        val familyB = login(USER_USERNAME, INITIAL_PASSWORD)

        val storedStep1 = checkNotNull(
            refreshTokenRepository.findByTokenHash(
                refreshTokenGenerator.sha256Hex(familyAStep1.refreshToken)
            )
        )
        assertNotEquals(familyAStep1.refreshToken, storedStep1.tokenHash)
        assertEquals(64, storedStep1.tokenHash.length)

        // Rotate Family A: T1 -> T2 -> T3
        val familyAStep2 = refresh(familyAStep1.refreshToken)
        val familyAStep3 = refresh(familyAStep2.refreshToken)
        assertNotEquals(familyAStep1.refreshToken, familyAStep2.refreshToken)
        assertNotEquals(familyAStep2.refreshToken, familyAStep3.refreshToken)

        // Rotated access token works on a protected endpoint (reaches validation/business logic instead of 401)
        mockMvc.post("/api/v1/auth/change-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${familyAStep3.accessToken}")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangePasswordRequest(currentPassword = "WrongCurrent123!", newPassword = NEW_PASSWORD)
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("INVALID_CURRENT_PASSWORD") }
        }

        // Reusing T1 revokes entire Family A (including T3)
        mockMvc.post("/api/v1/auth/refresh") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(RefreshRequest(familyAStep1.refreshToken))
        }.andExpect {
            status { isUnauthorized() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("INVALID_TOKEN") }
        }

        mockMvc.post("/api/v1/auth/refresh") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(RefreshRequest(familyAStep3.refreshToken))
        }.andExpect {
            status { isUnauthorized() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("INVALID_TOKEN") }
        }

        val familyATokens = refreshTokenRepository.findAllByFamilyId(storedStep1.familyId)
        assertEquals(3, familyATokens.size)
        assertTrue(familyATokens.all { it.revokedAt != null })

        // Independent Family B remains valid and can still refresh
        val familyBRotated = refresh(familyB.refreshToken)
        assertNotEquals(familyB.refreshToken, familyBRotated.refreshToken)
    }

    @Test
    fun `rejects expired refresh token and persists revocation`() {
        val rawToken = refreshTokenGenerator.generateRawToken()
        val tokenHash = refreshTokenGenerator.sha256Hex(rawToken)
        val now = clock.instant()
        val expiredEntity = refreshTokenRepository.save(
            RefreshTokenEntity(
                userId = activeUser.id,
                tokenHash = tokenHash,
                familyId = UUID.randomUUID(),
                expiresAt = now.minus(1, ChronoUnit.MINUTES),
                createdAt = now.minus(31, ChronoUnit.DAYS)
            )
        )

        mockMvc.post("/api/v1/auth/refresh") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(RefreshRequest(rawToken))
        }.andExpect {
            status { isUnauthorized() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("INVALID_TOKEN") }
        }

        val reloaded = refreshTokenRepository.findById(expiredEntity.id).orElseThrow()
        assertNotNull(reloaded.revokedAt)
    }

    @Test
    fun `rejects unknown refresh token with 401`() {
        mockMvc.post("/api/v1/auth/refresh") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(RefreshRequest("non-existent-refresh-token"))
        }.andExpect {
            status { isUnauthorized() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("INVALID_TOKEN") }
        }
    }

    @Test
    fun `logout invalidates target session idempotently without affecting other sessions`() {
        val sessionA = login(USER_USERNAME, INITIAL_PASSWORD)
        val sessionB = login(USER_USERNAME, INITIAL_PASSWORD)

        mockMvc.post("/api/v1/auth/logout") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(LogoutRequest(sessionA.refreshToken))
        }.andExpect {
            status { isNoContent() }
        }

        val firstRevokedAt = checkNotNull(
            refreshTokenRepository.findByTokenHash(refreshTokenGenerator.sha256Hex(sessionA.refreshToken))
        ).revokedAt
        assertNotNull(firstRevokedAt)

        // Second logout with same token is idempotent and preserves original revokedAt
        mockMvc.post("/api/v1/auth/logout") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(LogoutRequest(sessionA.refreshToken))
        }.andExpect {
            status { isNoContent() }
        }
        val secondRevokedAt = checkNotNull(
            refreshTokenRepository.findByTokenHash(refreshTokenGenerator.sha256Hex(sessionA.refreshToken))
        ).revokedAt
        assertEquals(firstRevokedAt, secondRevokedAt)

        // Unknown token logout also returns 204 without leaking existence
        mockMvc.post("/api/v1/auth/logout") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(LogoutRequest("unknown-token"))
        }.andExpect {
            status { isNoContent() }
        }

        // Session A refresh fails, Session B remains usable
        mockMvc.post("/api/v1/auth/refresh") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(RefreshRequest(sessionA.refreshToken))
        }.andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("INVALID_TOKEN") }
        }

        refresh(sessionB.refreshToken)
    }

    @Test
    fun `blocks deactivated user immediately on JWT endpoint and revokes tokens on refresh`() {
        val tokens = login(USER_USERNAME, INITIAL_PASSWORD)

        activeUser.isActive = false
        userRepository.save(activeUser)
        userSessionService.invalidateUserSessions(activeUser.id)

        mockMvc.post("/api/v1/auth/change-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${tokens.accessToken}")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangePasswordRequest(currentPassword = INITIAL_PASSWORD, newPassword = NEW_PASSWORD)
            )
        }.andExpect {
            status { isUnauthorized() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("UNAUTHORIZED") }
        }

        mockMvc.post("/api/v1/auth/refresh") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(RefreshRequest(tokens.refreshToken))
        }.andExpect {
            status { isUnauthorized() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("INVALID_TOKEN") }
        }

        assertTrue(refreshTokenRepository.findAllByUserIdAndRevokedAtIsNull(activeUser.id).isEmpty())
    }

    @Test
    fun `rejects malformed, tampered, and deleted-user JWTs with ProblemDetail 401`() {
        val tokens = login(USER_USERNAME, INITIAL_PASSWORD)
        val tampered = tokens.accessToken.dropLast(4) + "AAAA"

        listOf("Bearer invalid-jwt", "Bearer $tampered", "Bearer ").forEach { headerValue ->
            mockMvc.post("/api/v1/auth/change-password") {
                header(HttpHeaders.AUTHORIZATION, headerValue)
                contentType = MediaType.APPLICATION_JSON
                content = objectMapper.writeValueAsString(
                    ChangePasswordRequest(currentPassword = INITIAL_PASSWORD, newPassword = NEW_PASSWORD)
                )
            }.andExpect {
                status { isUnauthorized() }
                content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
                jsonPath("$.code") { value("UNAUTHORIZED") }
            }
        }

        // Valid JWT for a deleted user -> 401
        refreshTokenRepository.deleteAll()
        userRepository.deleteById(activeUser.id)
        userAuthStateCache.evict(activeUser.id)

        mockMvc.post("/api/v1/auth/change-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${tokens.accessToken}")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangePasswordRequest(currentPassword = INITIAL_PASSWORD, newPassword = NEW_PASSWORD)
            )
        }.andExpect {
            status { isUnauthorized() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("UNAUTHORIZED") }
        }
    }

    @Test
    fun `rejects unauthenticated change-password request with 401`() {
        mockMvc.post("/api/v1/auth/change-password") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangePasswordRequest(currentPassword = INITIAL_PASSWORD, newPassword = NEW_PASSWORD)
            )
        }.andExpect {
            status { isUnauthorized() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("UNAUTHORIZED") }
        }
    }

    @Test
    fun `rejects invalid newPassword length or byte size on change-password`() {
        val tokens = login(USER_USERNAME, INITIAL_PASSWORD)

        mockMvc.post("/api/v1/auth/change-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${tokens.accessToken}")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangePasswordRequest(currentPassword = INITIAL_PASSWORD, newPassword = "short")
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
            jsonPath("$.fieldErrors.newPassword") { isNotEmpty() }
        }

        // 40 Polish multibyte chars = 80 UTF-8 bytes (> 72-byte BCrypt limit), reported under fieldErrors.newPassword
        mockMvc.post("/api/v1/auth/change-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${tokens.accessToken}")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangePasswordRequest(currentPassword = INITIAL_PASSWORD, newPassword = "ą".repeat(40))
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
            jsonPath("$.fieldErrors.newPassword") { isNotEmpty() }
        }
    }

    @Test
    fun `rejects change-password when current password is wrong or new password equals current`() {
        val tokens = login(USER_USERNAME, INITIAL_PASSWORD)

        mockMvc.post("/api/v1/auth/change-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${tokens.accessToken}")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangePasswordRequest(currentPassword = "WrongCurrent123!", newPassword = NEW_PASSWORD)
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("INVALID_CURRENT_PASSWORD") }
        }

        mockMvc.post("/api/v1/auth/change-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${tokens.accessToken}")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangePasswordRequest(currentPassword = INITIAL_PASSWORD, newPassword = INITIAL_PASSWORD)
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("NEW_PASSWORD_SAME_AS_CURRENT") }
        }
    }

    @Test
    fun `changes password, returns fresh token pair, clears mustChangePassword, revokes old sessions, and rejects old password`() {
        val tokens = login(USER_USERNAME, INITIAL_PASSWORD)

        val changeResult = mockMvc.post("/api/v1/auth/change-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${tokens.accessToken}")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangePasswordRequest(currentPassword = INITIAL_PASSWORD, newPassword = NEW_PASSWORD)
            )
        }.andExpect {
            status { isOk() }
            jsonPath("$.accessToken") { isNotEmpty() }
            jsonPath("$.refreshToken") { isNotEmpty() }
            jsonPath("$.expiresInSeconds") { value(900) }
        }.andReturn()

        val rotatedAfterChange = objectMapper.readValue(
            changeResult.response.contentAsString,
            TokenPairResponse::class.java
        )
        assertNotEquals(tokens.refreshToken, rotatedAfterChange.refreshToken)

        val updatedUser = userRepository.findById(activeUser.id).orElseThrow()
        assertFalse(updatedUser.mustChangePassword)

        // Old refresh token is revoked
        mockMvc.post("/api/v1/auth/refresh") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(RefreshRequest(tokens.refreshToken))
        }.andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("INVALID_TOKEN") }
        }

        // Fresh refresh token issued by change-password works immediately
        refresh(rotatedAfterChange.refreshToken)

        // Old password no longer works
        mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = USER_USERNAME, password = INITIAL_PASSWORD))
        }.andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("INVALID_CREDENTIALS") }
        }

        // New password works and reflects mustChangePassword = false
        val newTokens = login(USER_USERNAME, NEW_PASSWORD)
        assertFalse(newTokens.user.mustChangePassword)
    }

    @Test
    fun `rate-limits repeated wrong currentPassword attempts on change-password`() {
        val tokens = login(USER_USERNAME, INITIAL_PASSWORD)

        repeat(5) {
            mockMvc.post("/api/v1/auth/change-password") {
                header(HttpHeaders.AUTHORIZATION, "Bearer ${tokens.accessToken}")
                contentType = MediaType.APPLICATION_JSON
                content = objectMapper.writeValueAsString(
                    ChangePasswordRequest(currentPassword = "WrongCurrent123!", newPassword = NEW_PASSWORD)
                )
            }.andExpect {
                status { isBadRequest() }
                jsonPath("$.code") { value("INVALID_CURRENT_PASSWORD") }
            }
        }

        mockMvc.post("/api/v1/auth/change-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${tokens.accessToken}")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangePasswordRequest(currentPassword = INITIAL_PASSWORD, newPassword = NEW_PASSWORD)
            )
        }.andExpect {
            status { isTooManyRequests() }
            header { exists(HttpHeaders.RETRY_AFTER) }
            jsonPath("$.code") { value("TOO_MANY_REQUESTS") }
        }
    }

    @Test
    fun `blocks protected endpoints, loose prefix paths, and disallowed HTTP methods when mustChangePassword is true`() {
        val tokens = login(USER_USERNAME, INITIAL_PASSWORD)

        mockMvc.get("/api/v1/projects") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${tokens.accessToken}")
        }.andExpect {
            status { isForbidden() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("PASSWORD_CHANGE_REQUIRED") }
        }

        // Loose prefix bypass check: /v3/api-docs-anything must NOT match /v3/api-docs/**
        mockMvc.get("/v3/api-docs-anything") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${tokens.accessToken}")
        }.andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("PASSWORD_CHANGE_REQUIRED") }
        }

        // Method check: only GET /api/v1/me is allowed, not POST /api/v1/me
        mockMvc.post("/api/v1/me") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${tokens.accessToken}")
        }.andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("PASSWORD_CHANGE_REQUIRED") }
        }
    }

    @Test
    fun `rejects login with password exceeding 72 UTF-8 bytes even if 72-byte prefix matches`() {
        val exact72BytePassword = "ą".repeat(36)
        userRepository.save(
            UserEntity(companyId = testCompany.id, username = "z.lis",
                fullName = "Zofia Lis",
                phone = "+48501200399",
                specialization = "malarz",
                role = UserRole.WORKER,
                passwordHash = checkNotNull(passwordEncoder.encode(exact72BytePassword)),
                isActive = true,
                createdAt = clock.instant()
            )
        )

        // Exact 72-byte password succeeds
        login("z.lis", exact72BytePassword)

        // 74-byte password sharing the exact 72-byte prefix must be rejected (no silent BCrypt truncation match)
        mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = "z.lis", password = exact72BytePassword + "ą")
            )
        }.andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("INVALID_CREDENTIALS") }
        }
    }

    @Test
    fun `validates blank auth DTO fields and password length boundaries`() {
        mockMvc.post("/api/v1/auth/login") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = " ", password = ""))
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
            jsonPath("$.fieldErrors.username") { isNotEmpty() }
            jsonPath("$.fieldErrors.password") { isNotEmpty() }
        }

        val tokens = login(USER_USERNAME, INITIAL_PASSWORD)

        // 9 chars -> rejected
        mockMvc.post("/api/v1/auth/change-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${tokens.accessToken}")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangePasswordRequest(currentPassword = INITIAL_PASSWORD, newPassword = "123456789")
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
        }

        // 72 ASCII chars -> accepted with fresh token pair
        val maxPassword = "A".repeat(72)
        mockMvc.post("/api/v1/auth/change-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${tokens.accessToken}")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangePasswordRequest(currentPassword = INITIAL_PASSWORD, newPassword = maxPassword)
            )
        }.andExpect {
            status { isOk() }
            jsonPath("$.accessToken") { isNotEmpty() }
            jsonPath("$.refreshToken") { isNotEmpty() }
        }
    }

    @Test
    fun `change password immediately invalidates previously issued access tokens while new token works`() {
        activeUser.mustChangePassword = false
        userRepository.save(activeUser)
        val oldSession = login(activeUser.username, INITIAL_PASSWORD)

        // Old access token works before password change
        mockMvc.get("/api/v1/me") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${oldSession.accessToken}")
        }.andExpect { status { isOk() } }

        val changeResult = mockMvc.post("/api/v1/auth/change-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${oldSession.accessToken}")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangePasswordRequest(
                    currentPassword = INITIAL_PASSWORD,
                    newPassword = "BrandNewPassword123!"
                )
            )
        }.andExpect {
            status { isOk() }
        }.andReturn()

        val newTokens = objectMapper.readValue(changeResult.response.contentAsString, TokenPairResponse::class.java)

        // Previously issued JWT is immediately rejected (401)
        mockMvc.get("/api/v1/me") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${oldSession.accessToken}")
        }.andExpect { status { isUnauthorized() } }

        // Newly issued JWT works immediately (200)
        mockMvc.get("/api/v1/me") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${newTokens.accessToken}")
        }.andExpect { status { isOk() } }
    }

    @Test
    fun `purges only refresh tokens expired more than 7 days ago`() {
        val now = clock.instant()
        val oldExpired = refreshTokenRepository.save(
            RefreshTokenEntity(
                userId = activeUser.id,
                tokenHash = "old-expired-hash",
                familyId = UUID.randomUUID(),
                expiresAt = now.minus(8, ChronoUnit.DAYS),
                createdAt = now.minus(38, ChronoUnit.DAYS)
            )
        )
        val recentExpired = refreshTokenRepository.save(
            RefreshTokenEntity(
                userId = activeUser.id,
                tokenHash = "recent-expired-hash",
                familyId = UUID.randomUUID(),
                expiresAt = now.minus(2, ChronoUnit.DAYS),
                createdAt = now.minus(32, ChronoUnit.DAYS)
            )
        )
        val activeToken = refreshTokenRepository.save(
            RefreshTokenEntity(
                userId = activeUser.id,
                tokenHash = "active-token-hash",
                familyId = UUID.randomUUID(),
                expiresAt = now.plus(20, ChronoUnit.DAYS),
                createdAt = now
            )
        )

        refreshTokenCleanupJob.purgeExpiredTokens()

        assertNull(refreshTokenRepository.findById(oldExpired.id).orElse(null))
        assertNotNull(refreshTokenRepository.findById(recentExpired.id).orElse(null))
        assertNotNull(refreshTokenRepository.findById(activeToken.id).orElse(null))
    }

    @Test
    fun `fails closed when cookie transport is disabled and rejects empty refresh or logout body`() {
        // Requesting cookie mode while web-cookie.enabled=false returns 403 instead of silently issuing JSON token
        mockMvc.post("/api/v1/auth/login") {
            header(WebRefreshCookieHelper.HEADER_REFRESH_TRANSPORT, WebRefreshCookieHelper.TRANSPORT_COOKIE)
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(LoginRequest(companySlug = DEFAULT_COMPANY_SLUG, username = USER_USERNAME, password = INITIAL_PASSWORD))
        }.andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("FORBIDDEN") }
        }

        // Empty body on /refresh and /logout returns 400 VALIDATION_ERROR when web-cookie is disabled
        mockMvc.post("/api/v1/auth/refresh").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
        }
        mockMvc.post("/api/v1/auth/logout").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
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

    private fun refresh(refreshToken: String): TokenPairResponse {
        val result = mockMvc.post("/api/v1/auth/refresh") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(RefreshRequest(refreshToken))
        }.andExpect {
            status { isOk() }
        }.andReturn()

        return objectMapper.readValue(result.response.contentAsString, TokenPairResponse::class.java)
    }
}

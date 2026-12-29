package pl.justdoneit.auth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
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
import pl.justdoneit.shared.UserRole
import pl.justdoneit.user.CreateUserRequest
import pl.justdoneit.user.UpdateUserRequest
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserRepository
import tools.jackson.databind.ObjectMapper
import java.time.Clock
import java.time.temporal.ChronoUnit
import java.util.UUID

class PasswordResetIntegrationTest : IntegrationTestBase() {

    companion object {
        private const val INITIAL_PASSWORD = "InitialPassword123!"
        private const val RESET_PASSWORD = "RecoveredPassword456!"
    }

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var userRepository: UserRepository

    @Autowired
    private lateinit var passwordResetTokenRepository: PasswordResetTokenRepository

    @Autowired
    private lateinit var passwordResetCodeGenerator: PasswordResetCodeGenerator

    @Autowired
    private lateinit var passwordResetTokenCleanupJob: PasswordResetTokenCleanupJob

    @Autowired
    private lateinit var passwordEncoder: PasswordEncoder

    @Autowired
    private lateinit var loginRateLimiter: LoginRateLimiter

    @Autowired
    private lateinit var userAuthStateCache: UserAuthStateCache

    @Autowired
    private lateinit var clock: Clock

    private lateinit var admin: UserEntity
    private lateinit var worker: UserEntity
    private lateinit var inactiveWorker: UserEntity

    private lateinit var testCompany: CompanyEntity

    @BeforeEach
    fun setUp() {
        loginRateLimiter.clear()
        userAuthStateCache.evictAll()
        resetDatabase()
        testCompany = ensureTestCompany()

        val encoded = checkNotNull(passwordEncoder.encode(INITIAL_PASSWORD))
        val now = clock.instant()
        admin = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "admin.recovery",
                fullName = "Szef Firmy",
                email = "szef@justdoneit.pl",
                phone = "+48500800001",
                specialization = "admin",
                role = UserRole.ADMIN,
                passwordHash = encoded,
                isActive = true,
                createdAt = now
            )
        )
        worker = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "t.nowak",
                fullName = "Tomasz Nowak",
                email = "t.nowak@justdoneit.pl",
                phone = "+48500800002",
                specialization = "glazurnik",
                role = UserRole.WORKER,
                passwordHash = encoded,
                mustChangePassword = true,
                isActive = true,
                createdAt = now
            )
        )
        inactiveWorker = userRepository.save(
            UserEntity(companyId = testCompany.id, username = "inactive.recovery",
                fullName = "Nieaktywny",
                email = "inactive@justdoneit.pl",
                phone = "+48500800003",
                specialization = "malarz",
                role = UserRole.WORKER,
                passwordHash = encoded,
                isActive = false,
                createdAt = now
            )
        )
    }

    @Test
    fun `forgot-password returns identical neutral 202 without account enumeration and creates hashed tokens only for active matches`() {
        val inputs = listOf(
            "T.Nowak@JustDoneIt.PL",
            "500 800 002",
            "inactive@justdoneit.pl",
            "nobody@justdoneit.pl",
            "not-a-valid-contact"
        )

        val responses = inputs.mapIndexed { idx, identifier ->
            mockMvc.post("/api/v1/auth/forgot-password") {
                with { req -> req.remoteAddr = "198.51.100.${idx + 1}"; req }
                contentType = MediaType.APPLICATION_JSON
                content = objectMapper.writeValueAsString(ForgotPasswordRequest(companySlug = DEFAULT_COMPANY_SLUG, identifier = identifier))
            }.andExpect {
                status { isAccepted() }
                jsonPath("$.message") { isNotEmpty() }
            }.andReturn().response.contentAsString
        }

        // All 5 responses are byte-for-byte identical (zero enumeration)
        assertEquals(1, responses.toSet().size)

        // First request matched active worker on EMAIL; second request within 60s cooldown on PHONE
        // was silently suppressed (202 Accepted, no second token, no enumeration).
        val afterCooldownTokens = passwordResetTokenRepository.findAll()
        assertEquals(1, afterCooldownTokens.size)
        assertEquals(worker.id, afterCooldownTokens[0].userId)
        assertEquals(PasswordResetChannel.EMAIL, afterCooldownTokens[0].channel)
        assertNull(afterCooldownTokens[0].usedAt)
        assertEquals(64, afterCooldownTokens[0].codeHash.length)

        // Age the first token past the 60s cooldown, then request via PHONE -> revokes EMAIL token and creates PHONE token
        val agedToken = afterCooldownTokens[0]
        passwordResetTokenRepository.delete(agedToken)
        passwordResetTokenRepository.flush()
        passwordResetTokenRepository.save(
            PasswordResetTokenEntity(
                id = agedToken.id,
                userId = agedToken.userId,
                codeHash = agedToken.codeHash,
                channel = agedToken.channel,
                failedAttempts = 0,
                expiresAt = agedToken.expiresAt,
                createdAt = clock.instant().minusSeconds(120)
            )
        )

        mockMvc.post("/api/v1/auth/forgot-password") {
            with { req -> req.remoteAddr = "198.51.100.99"; req }
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(ForgotPasswordRequest(companySlug = DEFAULT_COMPANY_SLUG, identifier = "500 800 002"))
        }.andExpect { status { isAccepted() } }

        val allTokens = passwordResetTokenRepository.findAll().sortedBy { it.createdAt }
        assertEquals(2, allTokens.size)
        assertEquals(PasswordResetChannel.EMAIL, allTokens[0].channel)
        assertNotNull(allTokens[0].usedAt)
        assertEquals(PasswordResetChannel.PHONE, allTokens[1].channel)
        assertNull(allTokens[1].usedAt)
    }

    @Test
    fun `confirm password reset validates 8-char code on EMAIL and PHONE, clears mustChangePassword, revokes sessions, and enforces channel binding`() {
        val oldSession = login(worker.username, INITIAL_PASSWORD)

        val (emailToken, emailCode) = issueToken(worker.id, PasswordResetChannel.EMAIL)

        // Cross-channel redemption must fail and NOT burn failedAttempts on the EMAIL token
        mockMvc.post("/api/v1/auth/reset-password/confirm") {
            with { req -> req.remoteAddr = "198.51.105.1"; req }
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ConfirmPasswordResetRequest(companySlug = DEFAULT_COMPANY_SLUG, 
                    identifier = "500 800 002",
                    code = emailCode.formattedCode,
                    newPassword = RESET_PASSWORD
                )
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("INVALID_RESET_CODE") }
        }
        assertEquals(0, passwordResetTokenRepository.findById(emailToken.id).orElseThrow().failedAttempts)

        // Confirm on matching EMAIL channel using lowercase formatted code
        mockMvc.post("/api/v1/auth/reset-password/confirm") {
            with { req -> req.remoteAddr = "198.51.105.2"; req }
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ConfirmPasswordResetRequest(companySlug = DEFAULT_COMPANY_SLUG, 
                    identifier = "T.NOWAK@justdoneit.pl",
                    code = " ${emailCode.formattedCode.lowercase()} ",
                    newPassword = RESET_PASSWORD
                )
            )
        }.andExpect {
            status { isNoContent() }
        }

        val updatedUser = userRepository.findById(worker.id).orElseThrow()
        assertFalse(updatedUser.mustChangePassword)
        assertEquals(1L, updatedUser.tokenVersion)

        // Old JWT and refresh token are immediately rejected
        mockMvc.get("/api/v1/me") {
            header(HttpHeaders.AUTHORIZATION, "Bearer ${oldSession.accessToken}")
        }.andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("UNAUTHORIZED") }
        }
        mockMvc.post("/api/v1/auth/refresh") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(RefreshRequest(oldSession.refreshToken))
        }.andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("INVALID_TOKEN") }
        }

        // Reusing the same code fails
        mockMvc.post("/api/v1/auth/reset-password/confirm") {
            with { req -> req.remoteAddr = "198.51.105.3"; req }
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ConfirmPasswordResetRequest(companySlug = DEFAULT_COMPANY_SLUG, 
                    identifier = "t.nowak@justdoneit.pl",
                    code = emailCode.formattedCode,
                    newPassword = "AnotherPassword789!"
                )
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("INVALID_RESET_CODE") }
        }

        // PHONE channel happy path also works and rejects cross-channel EMAIL redemption
        val (_, phoneCode) = issueToken(worker.id, PasswordResetChannel.PHONE)
        mockMvc.post("/api/v1/auth/reset-password/confirm") {
            with { req -> req.remoteAddr = "198.51.105.4"; req }
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ConfirmPasswordResetRequest(companySlug = DEFAULT_COMPANY_SLUG, 
                    identifier = "t.nowak@justdoneit.pl",
                    code = phoneCode.formattedCode,
                    newPassword = "PhoneResetPassword9!"
                )
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("INVALID_RESET_CODE") }
        }

        mockMvc.post("/api/v1/auth/reset-password/confirm") {
            with { req -> req.remoteAddr = "198.51.105.5"; req }
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ConfirmPasswordResetRequest(companySlug = DEFAULT_COMPANY_SLUG, 
                    identifier = "500-800-002",
                    code = phoneCode.formattedCode,
                    newPassword = "PhoneResetPassword9!"
                )
            )
        }.andExpect {
            status { isNoContent() }
        }

        val newSession = login(worker.username, "PhoneResetPassword9!")
        assertFalse(newSession.user.mustChangePassword)
    }

    @Test
    fun `invalidates pending reset tokens on contact change, deactivation, password change, and admin reset, and rejects inactive user confirm`() {
        val adminToken = login(admin.username, INITIAL_PASSWORD).accessToken

        // 1. Contact email change revokes pending reset token
        val (emailChangeToken, emailChangeCode) = issueToken(worker.id, PasswordResetChannel.EMAIL)
        mockMvc.patch("/api/v1/users/${worker.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateUserRequest(email = "new.email@justdoneit.pl"))
        }.andExpect { status { isOk() } }
        assertNotNull(passwordResetTokenRepository.findById(emailChangeToken.id).orElseThrow().usedAt)

        mockMvc.post("/api/v1/auth/reset-password/confirm") {
            with { req -> req.remoteAddr = "198.51.106.1"; req }
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ConfirmPasswordResetRequest(companySlug = DEFAULT_COMPANY_SLUG, identifier = "new.email@justdoneit.pl", code = emailChangeCode.formattedCode, newPassword = RESET_PASSWORD)
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("INVALID_RESET_CODE") }
        }

        // 2. Deactivation + reactivation revokes pending reset token
        val (deactToken, _) = issueToken(worker.id, PasswordResetChannel.PHONE)
        mockMvc.patch("/api/v1/users/${worker.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateUserRequest(isActive = false))
        }.andExpect { status { isOk() } }
        assertNotNull(passwordResetTokenRepository.findById(deactToken.id).orElseThrow().usedAt)
        mockMvc.patch("/api/v1/users/${worker.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(UpdateUserRequest(isActive = true))
        }.andExpect { status { isOk() } }

        // 3. User self change-password revokes pending reset token
        val (changePwdToken, _) = issueToken(worker.id, PasswordResetChannel.PHONE)
        val workerToken = login(worker.username, INITIAL_PASSWORD).accessToken
        mockMvc.post("/api/v1/auth/change-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $workerToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ChangePasswordRequest(INITIAL_PASSWORD, "SelfChangedPass123!")
            )
        }.andExpect { status { isOk() } }
        assertNotNull(passwordResetTokenRepository.findById(changePwdToken.id).orElseThrow().usedAt)

        // 4. Admin reset-password revokes pending reset token
        val (adminResetToken, _) = issueToken(worker.id, PasswordResetChannel.PHONE)
        mockMvc.post("/api/v1/users/${worker.id}/reset-password") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
        }.andExpect { status { isOk() } }
        assertNotNull(passwordResetTokenRepository.findById(adminResetToken.id).orElseThrow().usedAt)

        // 5. Inactive account cannot confirm even a pre-existing active token
        val (_, inactiveCode) = issueToken(inactiveWorker.id, PasswordResetChannel.EMAIL)
        mockMvc.post("/api/v1/auth/reset-password/confirm") {
            with { req -> req.remoteAddr = "198.51.106.2"; req }
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ConfirmPasswordResetRequest(companySlug = DEFAULT_COMPANY_SLUG, identifier = "inactive@justdoneit.pl", code = inactiveCode.formattedCode, newPassword = RESET_PASSWORD)
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("INVALID_RESET_CODE") }
        }
    }

    @Test
    fun `enforces hard 5-attempt limit per reset token across distinct IPs and rejects expired tokens and invalid DTOs`() {
        val (token, generated) = issueToken(worker.id, PasswordResetChannel.PHONE)

        // 5 wrong attempts from 5 different IPs exhaust and revoke the token
        repeat(5) { attempt ->
            mockMvc.post("/api/v1/auth/reset-password/confirm") {
                with { req -> req.remoteAddr = "198.51.101.${attempt + 1}"; req }
                contentType = MediaType.APPLICATION_JSON
                content = objectMapper.writeValueAsString(
                    ConfirmPasswordResetRequest(companySlug = DEFAULT_COMPANY_SLUG, 
                        identifier = "500-800-002",
                        code = "AAAA-BBBB",
                        newPassword = RESET_PASSWORD
                    )
                )
            }.andExpect {
                status { isBadRequest() }
                jsonPath("$.code") { value("INVALID_RESET_CODE") }
            }
        }

        val exhausted = passwordResetTokenRepository.findById(token.id).orElseThrow()
        assertEquals(5, exhausted.failedAttempts)
        assertNotNull(exhausted.usedAt)

        // 6th attempt from a fresh IP with the REAL code must still fail because token was burned
        mockMvc.post("/api/v1/auth/reset-password/confirm") {
            with { req -> req.remoteAddr = "198.51.101.99"; req }
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ConfirmPasswordResetRequest(companySlug = DEFAULT_COMPANY_SLUG, 
                    identifier = "+48500800002",
                    code = generated.formattedCode,
                    newPassword = RESET_PASSWORD
                )
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("INVALID_RESET_CODE") }
        }

        // Expired token is rejected and marked used
        val now = clock.instant()
        val expiredTokenId = UUID.randomUUID()
        val expiredCode = passwordResetCodeGenerator.generate(worker.id, expiredTokenId)
        val expiredToken = passwordResetTokenRepository.save(
            PasswordResetTokenEntity(
                id = expiredTokenId,
                userId = worker.id,
                codeHash = expiredCode.codeHash,
                channel = PasswordResetChannel.EMAIL,
                expiresAt = now.minus(1, ChronoUnit.MINUTES),
                createdAt = now.minus(16, ChronoUnit.MINUTES)
            )
        )

        mockMvc.post("/api/v1/auth/reset-password/confirm") {
            with { req -> req.remoteAddr = "198.51.102.1"; req }
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ConfirmPasswordResetRequest(companySlug = DEFAULT_COMPANY_SLUG, 
                    identifier = "t.nowak@justdoneit.pl",
                    code = expiredCode.formattedCode,
                    newPassword = RESET_PASSWORD
                )
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("INVALID_RESET_CODE") }
        }
        assertNotNull(passwordResetTokenRepository.findById(expiredToken.id).orElseThrow().usedAt)

        // DTO validation errors on forgot-password and confirm
        mockMvc.post("/api/v1/auth/forgot-password") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(ForgotPasswordRequest(companySlug = DEFAULT_COMPANY_SLUG, identifier = "   "))
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
            jsonPath("$.fieldErrors.identifier") { isNotEmpty() }
        }

        mockMvc.post("/api/v1/auth/reset-password/confirm") {
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(ConfirmPasswordResetRequest(companySlug = DEFAULT_COMPANY_SLUG, identifier = "", code = "", newPassword = "short"))
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
            jsonPath("$.fieldErrors.identifier") { isNotEmpty() }
            jsonPath("$.fieldErrors.code") { isNotEmpty() }
            jsonPath("$.fieldErrors.newPassword") { isNotEmpty() }
        }
    }

    @Test
    fun `rate-limits forgot-password and reset-password confirm endpoints with 429 and Retry-After`() {
        repeat(5) { idx ->
            mockMvc.post("/api/v1/auth/forgot-password") {
                with { req -> req.remoteAddr = "203.0.113.10"; req }
                contentType = MediaType.APPLICATION_JSON
                content = objectMapper.writeValueAsString(ForgotPasswordRequest(companySlug = DEFAULT_COMPANY_SLUG, identifier = "user$idx@justdoneit.pl"))
            }.andExpect { status { isAccepted() } }
        }

        mockMvc.post("/api/v1/auth/forgot-password") {
            with { req -> req.remoteAddr = "203.0.113.10"; req }
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(ForgotPasswordRequest(companySlug = DEFAULT_COMPANY_SLUG, identifier = "t.nowak@justdoneit.pl"))
        }.andExpect {
            status { isTooManyRequests() }
            header { exists(HttpHeaders.RETRY_AFTER) }
            jsonPath("$.code") { value("TOO_MANY_REQUESTS") }
        }

        repeat(5) {
            mockMvc.post("/api/v1/auth/reset-password/confirm") {
                with { req -> req.remoteAddr = "203.0.113.20"; req }
                contentType = MediaType.APPLICATION_JSON
                content = objectMapper.writeValueAsString(
                    ConfirmPasswordResetRequest(companySlug = DEFAULT_COMPANY_SLUG, identifier = "t.nowak@justdoneit.pl", code = "AAAA-BBBB", newPassword = RESET_PASSWORD)
                )
            }.andExpect { status { isBadRequest() } }
        }

        mockMvc.post("/api/v1/auth/reset-password/confirm") {
            with { req -> req.remoteAddr = "203.0.113.20"; req }
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                ConfirmPasswordResetRequest(companySlug = DEFAULT_COMPANY_SLUG, identifier = "t.nowak@justdoneit.pl", code = "AAAA-BBBB", newPassword = RESET_PASSWORD)
            )
        }.andExpect {
            status { isTooManyRequests() }
            header { exists(HttpHeaders.RETRY_AFTER) }
            jsonPath("$.code") { value("TOO_MANY_REQUESTS") }
        }
    }

    @Test
    fun `allows multiple users with null optional contacts, supports clearing email and phone via PATCH, and purges stale reset tokens`() {
        val adminToken = login(admin.username, INITIAL_PASSWORD).accessToken

        // Multiple users with NULL email and NULL phone succeed (partial unique indexes)
        listOf("worker_no_contact_1", "worker_no_contact_2").forEach { username ->
            mockMvc.post("/api/v1/users") {
                header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
                contentType = MediaType.APPLICATION_JSON
                content = objectMapper.writeValueAsString(
                    CreateUserRequest(
                        username = username,
                        fullName = "Pracownik $username",
                        specialization = "malarz",
                        role = UserRole.WORKER
                    )
                )
            }.andExpect {
                status { isCreated() }
                jsonPath("$.user.username") { value(username) }
                jsonPath("$.user.email") { doesNotExist() }
                jsonPath("$.user.phone") { doesNotExist() }
            }
        }

        // Setting email/phone and clearEmail/clearPhone simultaneously -> 400 VALIDATION_ERROR
        mockMvc.patch("/api/v1/users/${worker.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                UpdateUserRequest(email = "new@justdoneit.pl", clearEmail = true, phone = "500111222", clearPhone = true)
            )
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("VALIDATION_ERROR") }
            jsonPath("$.fieldErrors.email") { isNotEmpty() }
            jsonPath("$.fieldErrors.phone") { isNotEmpty() }
        }

        // Clearing optional email and phone works
        mockMvc.patch("/api/v1/users/${worker.id}") {
            header(HttpHeaders.AUTHORIZATION, "Bearer $adminToken")
            contentType = MediaType.APPLICATION_JSON
            content = objectMapper.writeValueAsString(
                UpdateUserRequest(clearEmail = true, clearPhone = true)
            )
        }.andExpect {
            status { isOk() }
            jsonPath("$.email") { doesNotExist() }
            jsonPath("$.phone") { doesNotExist() }
        }

        // Cleanup job purges only expired/used tokens older than 24h while keeping recent expired and fresh active tokens
        val now = clock.instant()
        val oldExpired = passwordResetTokenRepository.save(
            PasswordResetTokenEntity(
                userId = worker.id,
                codeHash = "old-expired-reset-hash",
                channel = PasswordResetChannel.EMAIL,
                expiresAt = now.minus(25, ChronoUnit.HOURS),
                usedAt = now.minus(25, ChronoUnit.HOURS),
                createdAt = now.minus(26, ChronoUnit.HOURS)
            )
        )
        val oldUsed = passwordResetTokenRepository.save(
            PasswordResetTokenEntity(
                userId = worker.id,
                codeHash = "old-used-reset-hash",
                channel = PasswordResetChannel.PHONE,
                expiresAt = now.plus(10, ChronoUnit.MINUTES),
                usedAt = now.minus(25, ChronoUnit.HOURS),
                createdAt = now.minus(26, ChronoUnit.HOURS)
            )
        )
        val recentExpired = passwordResetTokenRepository.save(
            PasswordResetTokenEntity(
                userId = worker.id,
                codeHash = "recent-expired-reset-hash",
                channel = PasswordResetChannel.EMAIL,
                expiresAt = now.minus(2, ChronoUnit.HOURS),
                usedAt = now.minus(2, ChronoUnit.HOURS),
                createdAt = now.minus(3, ChronoUnit.HOURS)
            )
        )
        val freshActive = passwordResetTokenRepository.save(
            PasswordResetTokenEntity(
                userId = worker.id,
                codeHash = "fresh-active-reset-hash",
                channel = PasswordResetChannel.EMAIL,
                expiresAt = now.plus(15, ChronoUnit.MINUTES),
                createdAt = now
            )
        )

        passwordResetTokenCleanupJob.purgeExpiredTokens()

        assertNull(passwordResetTokenRepository.findById(oldExpired.id).orElse(null))
        assertNull(passwordResetTokenRepository.findById(oldUsed.id).orElse(null))
        assertNotNull(passwordResetTokenRepository.findById(recentExpired.id).orElse(null))
        assertNotNull(passwordResetTokenRepository.findById(freshActive.id).orElse(null))
    }

    private fun issueToken(
        userId: UUID,
        channel: PasswordResetChannel
    ): Pair<PasswordResetTokenEntity, PasswordResetCodeGenerator.GeneratedResetCode> {
        val now = clock.instant()
        val tokenId = UUID.randomUUID()
        val generated = passwordResetCodeGenerator.generate(userId, tokenId)
        val saved = passwordResetTokenRepository.save(
            PasswordResetTokenEntity(
                id = tokenId,
                userId = userId,
                codeHash = generated.codeHash,
                channel = channel,
                expiresAt = now.plus(15, ChronoUnit.MINUTES),
                createdAt = now
            )
        )
        return saved to generated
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

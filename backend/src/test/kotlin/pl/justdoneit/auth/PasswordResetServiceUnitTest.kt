package pl.justdoneit.auth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.transaction.TransactionStatus
import org.springframework.transaction.support.TransactionCallback
import org.springframework.transaction.support.TransactionTemplate
import pl.justdoneit.platform.CompanyStatsResponse
import pl.justdoneit.platform.CreateCompanyAdminRequest
import pl.justdoneit.platform.CreateCompanyRequest
import pl.justdoneit.platform.CreateCompanyResponse
import pl.justdoneit.platform.UpdateCompanyRequest
import pl.justdoneit.platform.toResponse
import pl.justdoneit.company.CompanyEntity
import pl.justdoneit.company.CompanyRepository
import pl.justdoneit.shared.CompanySlugNormalizer
import pl.justdoneit.shared.CryptoHashing
import pl.justdoneit.shared.EmailNormalizer
import pl.justdoneit.shared.PhoneNumberNormalizer
import pl.justdoneit.shared.SqlLikeUtils
import pl.justdoneit.shared.UserRole
import pl.justdoneit.shared.UserSessionInvalidator
import pl.justdoneit.shared.UsernameNormalizer
import pl.justdoneit.user.BootstrapAdminProperties
import pl.justdoneit.user.BootstrapSuperAdminProperties
import pl.justdoneit.user.CreateUserRequest
import pl.justdoneit.user.CreateUserResponse
import pl.justdoneit.user.ResetPasswordResponse
import pl.justdoneit.user.UpdateUserRequest
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserProfileResponse
import pl.justdoneit.user.UserRepository
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executor

class PasswordResetServiceUnitTest {

    @Test
    fun `delivers generated code asynchronously after commit, enforces cooldown and daily cap silently, and suppresses delivery failures`() {
        val now = Instant.parse("2026-12-27T12:00:00Z")
        var currentNow = now
        val clock = object : Clock() {
            override fun getZone() = ZoneOffset.UTC
            override fun withZone(zone: java.time.ZoneId?) = this
            override fun instant(): Instant = currentNow
        }
        val companyRepository = mock(CompanyRepository::class.java)
        val userRepository = mock(UserRepository::class.java)
        val tokenRepository = mock(PasswordResetTokenRepository::class.java)
        val sessionInvalidator = mock(UserSessionInvalidator::class.java)
        val passwordEncoder = BCryptPasswordEncoder(4)
        val codeGenerator = PasswordResetCodeGenerator(
            jwtProperties = JwtProperties(secret = "unit-test-hmac-secret-at-least-32-bytes-long"),
            passwordResetProperties = PasswordResetProperties()
        )
        val storedTokens = mutableListOf<PasswordResetTokenEntity>()
        val delivered = mutableListOf<PasswordResetDeliveryRequest>()
        val dispatchedTasks = mutableListOf<Runnable>()
        var failDelivery = false

        val company = CompanyEntity(slug = "justdoneit", name = "JustDoneIt", isActive = true)
        val user = UserEntity(
            companyId = company.id,
            username = "t.nowak",
            fullName = "Tomasz Nowak",
            email = "t.nowak@justdoneit.pl",
            phone = "+48500800002",
            specialization = "glazurnik",
            role = UserRole.WORKER,
            passwordHash = checkNotNull(passwordEncoder.encode("OldPassword123!")),
            mustChangePassword = true,
            isActive = true,
            createdAt = now
        )

        `when`(companyRepository.findBySlug("justdoneit")).thenReturn(company)
        `when`(companyRepository.findById(company.id)).thenReturn(java.util.Optional.of(company))
        `when`(userRepository.findIdByCompanyIdAndEmail(company.id, "t.nowak@justdoneit.pl")).thenReturn(user.id)
        `when`(userRepository.findByIdForUpdate(user.id)).thenReturn(user)
        `when`(userRepository.save(user)).thenReturn(user)
        `when`(tokenRepository.save(any(PasswordResetTokenEntity::class.java))).thenAnswer { invocation ->
            val entity = invocation.getArgument<PasswordResetTokenEntity>(0)
            storedTokens.removeAll { it.id == entity.id }
            storedTokens.add(entity)
            entity
        }
        `when`(tokenRepository.findActiveByUserIdForUpdate(user.id)).thenAnswer {
            storedTokens.filter { it.userId == user.id && it.usedAt == null }
        }
        `when`(tokenRepository.existsByUserIdAndCreatedAtAfter(anyNonNull(user.id), anyNonNull(now))).thenAnswer { invocation ->
            val uid = invocation.getArgument<UUID>(0)
            val since = invocation.getArgument<Instant>(1)
            storedTokens.any { it.userId == uid && it.createdAt.isAfter(since) }
        }
        `when`(tokenRepository.countByUserIdAndCreatedAtAfter(anyNonNull(user.id), anyNonNull(now))).thenAnswer { invocation ->
            val uid = invocation.getArgument<UUID>(0)
            val since = invocation.getArgument<Instant>(1)
            storedTokens.count { it.userId == uid && it.createdAt.isAfter(since) }.toLong()
        }

        val immediateTxTemplate = object : TransactionTemplate() {
            override fun <T : Any?> execute(action: TransactionCallback<T>): T =
                action.doInTransaction(mock(TransactionStatus::class.java))
        }

        val deliveryService = object : PasswordResetDeliveryService {
            override fun deliver(request: PasswordResetDeliveryRequest) {
                if (failDelivery) throw RuntimeException("SMTP timeout")
                delivered.add(request)
            }
        }

        val capturingExecutor = Executor { runnable -> dispatchedTasks.add(runnable) }

        val service = PasswordResetService(
            companyRepository = companyRepository,
            userRepository = userRepository,
            passwordResetTokenRepository = tokenRepository,
            passwordResetCodeGenerator = codeGenerator,
            passwordResetDeliveryService = deliveryService,
            passwordResetProperties = PasswordResetProperties(
                cooldown = Duration.ofSeconds(60),
                maxRequestsPerDay = 2
            ),
            companySlugNormalizer = CompanySlugNormalizer(),
            emailNormalizer = EmailNormalizer(),
            phoneNumberNormalizer = PhoneNumberNormalizer(),
            passwordEncoder = passwordEncoder,
            loginRateLimiter = LoginRateLimiter(LoginRateLimitProperties(), clock),
            userSessionInvalidator = sessionInvalidator,
            transactionTemplate = immediateTxTemplate,
            clock = clock,
            deliveryExecutor = capturingExecutor
        )

        // 1. Happy path: delivery is queued on async executor AFTER DB commit
        val response = service.requestPasswordReset(
            ForgotPasswordRequest(companySlug = "justdoneit", identifier = "T.Nowak@JustDoneIt.pl"),
            "10.0.0.1"
        )
        assertEquals(PasswordResetService.NEUTRAL_RESPONSE, response)
        assertEquals(0, delivered.size)
        assertEquals(1, dispatchedTasks.size)
        dispatchedTasks.removeFirst().run()
        assertEquals(1, delivered.size)

        val delivery = delivered.single()
        assertEquals(PasswordResetChannel.EMAIL, delivery.channel)
        assertEquals("t.nowak@justdoneit.pl", delivery.destination)
        assertFalse(delivery.toString().contains(delivery.formattedCode))
        assertFalse(delivery.toString().contains(delivery.destination))

        // 2. Request within 60s cooldown is silently suppressed (202 neutral, no new token/delivery)
        currentNow = now.plusSeconds(30)
        val cooldownResp = service.requestPasswordReset(
            ForgotPasswordRequest(companySlug = "justdoneit", identifier = "t.nowak@justdoneit.pl"),
            "10.0.0.2"
        )
        assertEquals(PasswordResetService.NEUTRAL_RESPONSE, cooldownResp)
        assertTrue(dispatchedTasks.isEmpty())
        assertEquals(1, storedTokens.size)

        // 3. Confirm reset using delivered code
        service.confirmPasswordReset(
            ConfirmPasswordResetRequest(
                companySlug = "justdoneit",
                identifier = "t.nowak@justdoneit.pl",
                code = delivery.formattedCode,
                newPassword = "BrandNewPassword123!"
            ),
            "10.0.0.1"
        )
        assertTrue(passwordEncoder.matches("BrandNewPassword123!", user.passwordHash))
        assertFalse(user.mustChangePassword)
        assertEquals(1L, user.tokenVersion)
        assertNotNull(storedTokens.single().usedAt)
        verify(sessionInvalidator).invalidateUserSessions(user.id, currentNow)

        // 4. After cooldown, 2nd request succeeds even if delivery provider fails (no 500 oracle)
        currentNow = now.plusSeconds(120)
        failDelivery = true
        val secondResp = service.requestPasswordReset(
            ForgotPasswordRequest(companySlug = "justdoneit", identifier = "t.nowak@justdoneit.pl"),
            "10.0.0.3"
        )
        assertEquals(PasswordResetService.NEUTRAL_RESPONSE, secondResp)
        assertEquals(1, dispatchedTasks.size)
        dispatchedTasks.removeFirst().run()
        assertEquals(2, storedTokens.size)

        // 5. After cooldown again, 3rd request within 24h hits daily cap (maxRequestsPerDay=2) -> silent suppress
        currentNow = now.plusSeconds(240)
        val dailyCapResp = service.requestPasswordReset(
            ForgotPasswordRequest(companySlug = "justdoneit", identifier = "t.nowak@justdoneit.pl"),
            "10.0.0.4"
        )
        assertEquals(PasswordResetService.NEUTRAL_RESPONSE, dailyCapResp)
        assertTrue(dispatchedTasks.isEmpty())
        assertEquals(2, storedTokens.size)
    }

    @Test
    fun `derives domain-separated HMAC subkey and supports dedicated hmacSecret`() {
        val jwtProps = JwtProperties(secret = "jwt-signing-secret-must-be-at-least-32-bytes")
        val userId = UUID.randomUUID()
        val tokenId = UUID.randomUUID()
        val code = "A7K9M2P4"

        val derivedGen = PasswordResetCodeGenerator(jwtProps, PasswordResetProperties())
        val rawJwtHmac = CryptoHashing.hmacSha256Hex(jwtProps.secret, "pwd-reset:$userId:$tokenId:$code")
        assertNotEquals(rawJwtHmac, derivedGen.computeCodeHash(userId, tokenId, code))

        val dedicatedGen = PasswordResetCodeGenerator(
            jwtProps,
            PasswordResetProperties(hmacSecret = "dedicated-password-reset-hmac-secret-32b!")
        )
        assertNotEquals(
            derivedGen.computeCodeHash(userId, tokenId, code),
            dedicatedGen.computeCodeHash(userId, tokenId, code)
        )

        assertThrows(IllegalArgumentException::class.java) {
            PasswordResetProperties(hmacSecret = "too-short")
        }
    }

    @Test
    fun `fails fast when logCodeEnabled is true outside exclusive dev, local, or test profiles`() {
        val enabledProps = PasswordResetProperties(logCodeEnabled = true)
        assertThrows(IllegalStateException::class.java) {
            LoggingPasswordResetDeliveryService(enabledProps, activeProfiles = emptySet())
        }
        assertThrows(IllegalStateException::class.java) {
            LoggingPasswordResetDeliveryService(enabledProps, activeProfiles = setOf("prod"))
        }
        assertThrows(IllegalStateException::class.java) {
            LoggingPasswordResetDeliveryService(enabledProps, activeProfiles = setOf("prod", "dev"))
        }
        // Allowed only when all active profiles are in dev/local/test
        LoggingPasswordResetDeliveryService(enabledProps, activeProfiles = setOf("dev"))
        LoggingPasswordResetDeliveryService(enabledProps, activeProfiles = setOf("local"))
        LoggingPasswordResetDeliveryService(enabledProps, activeProfiles = setOf("test"))
        LoggingPasswordResetDeliveryService(enabledProps, activeProfiles = setOf("local", "dev"))
    }

    @Test
    fun `normalization is immune to Turkish default locale`() {
        val previousLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertEquals("admin.info", UsernameNormalizer().normalize("ADMIN.INFO"))
            assertEquals("info@justdoneit.pl", EmailNormalizer().normalize("INFO@JUSTDONEIT.PL"))
            assertEquals("%info%", SqlLikeUtils.containsPattern("INFO"))

            val gen = PasswordResetCodeGenerator(
                JwtProperties(secret = "locale-test-secret-at-least-32-bytes-long"),
                PasswordResetProperties()
            )
            assertEquals("ABCD2345", gen.normalizeOrNull("abcd-2345"))
        } finally {
            Locale.setDefault(previousLocale)
        }
    }

    @Test
    fun `masks secrets and PII in auth and user DTO toString`() {
        val loginStr = LoginRequest(companySlug = "justdoneit", username = "t.nowak", password = "SecretPass123!").toString()
        val forgotStr = ForgotPasswordRequest(companySlug = "justdoneit", identifier = "t.nowak@justdoneit.pl").toString()
        val confirmStr = ConfirmPasswordResetRequest(
            companySlug = "justdoneit",
            identifier = "t.nowak@justdoneit.pl",
            code = "A7K9-M2P4",
            newPassword = "NewSecret123!"
        ).toString()
        val changeStr = ChangePasswordRequest("OldSecret123!", "NewSecret123!").toString()
        val profile = UserProfileResponse(
            id = UUID.randomUUID(),
            username = "t.nowak",
            fullName = "Tomasz Nowak",
            email = "t.nowak@justdoneit.pl",
            phone = "+48500800002",
            specialization = "glazurnik",
            role = UserRole.WORKER,
            mustChangePassword = false,
            isActive = true
        )
        val createUserStr = CreateUserRequest(
            username = "t.nowak",
            fullName = "Tomasz Nowak",
            email = "t.nowak@justdoneit.pl",
            phone = "+48500800002",
            specialization = "glazurnik",
            role = UserRole.WORKER,
            password = "InitialSecretPassword1!"
        ).toString()
        val updateUserStr = UpdateUserRequest(
            username = "t.nowak2",
            fullName = "Tomasz Zmieniony",
            email = "changed@justdoneit.pl",
            phone = "+48500999888"
        ).toString()
        val createRespStr = CreateUserResponse(profile, "TempPass!99999").toString()
        val resetRespStr = ResetPasswordResponse(profile.id, "ResetTemp!88888").toString()
        val bootstrapStr = BootstrapAdminProperties(
            username = "root.admin",
            password = "SuperSecretBootstrap1!",
            fullName = "Jan Szef"
        ).toString()

        assertFalse(loginStr.contains("SecretPass123!"))
        assertFalse(loginStr.contains("justdoneit"))
        assertFalse(loginStr.contains("t.nowak"))
        assertFalse(forgotStr.contains("justdoneit"))
        assertFalse(forgotStr.contains("t.nowak@justdoneit.pl"))
        assertFalse(confirmStr.contains("justdoneit"))
        assertFalse(confirmStr.contains("t.nowak@justdoneit.pl"))
        assertFalse(confirmStr.contains("A7K9-M2P4"))
        assertFalse(confirmStr.contains("NewSecret123!"))
        assertFalse(changeStr.contains("OldSecret123!"))
        assertFalse(changeStr.contains("NewSecret123!"))

        assertFalse(profile.toString().contains("t.nowak"))
        assertFalse(profile.toString().contains("Tomasz Nowak"))
        assertFalse(profile.toString().contains("t.nowak@justdoneit.pl"))
        assertFalse(profile.toString().contains("+48500800002"))
        assertFalse(createUserStr.contains("InitialSecretPassword1!"))
        assertFalse(createUserStr.contains("t.nowak@justdoneit.pl"))
        assertFalse(createUserStr.contains("Tomasz Nowak"))
        assertFalse(updateUserStr.contains("changed@justdoneit.pl"))
        assertFalse(updateUserStr.contains("+48500999888"))
        assertFalse(updateUserStr.contains("Tomasz Zmieniony"))
        assertFalse(createRespStr.contains("TempPass!99999"))
        assertFalse(resetRespStr.contains("ResetTemp!88888"))
        assertFalse(bootstrapStr.contains("root.admin"))
        assertFalse(bootstrapStr.contains("SuperSecretBootstrap1!"))
        assertFalse(bootstrapStr.contains("Jan Szef"))
        assertTrue(bootstrapStr.contains("requirePasswordChange=true"))

        val superBootstrapStr = BootstrapSuperAdminProperties(
            username = "platform.root",
            password = "SuperPlatformPassword1!",
            fullName = "Root Owner"
        ).toString()
        val companyAdminReq = CreateCompanyAdminRequest(
            username = "c.admin",
            fullName = "Company Owner",
            email = "owner@acme.pl",
            phone = "+48500111222",
            password = "CompanyAdminPassword1!"
        )
        val createCompanyReq = CreateCompanyRequest(
            slug = "acme-build",
            name = "Acme Secret Name",
            maxUsers = 10,
            admin = companyAdminReq
        )
        val createCompanyResp = CreateCompanyResponse(
            company = CompanyEntity(slug = "acme-build", name = "Acme Secret Name").toResponse(CompanyStatsResponse(1, 1, 0, 0)),
            admin = profile,
            temporaryPassword = "OneTimeTempPassword1!"
        )
        val updateCompanyReq = UpdateCompanyRequest(name = "Renamed Corp", isActive = false)

        assertFalse(superBootstrapStr.contains("platform.root"))
        assertFalse(superBootstrapStr.contains("SuperPlatformPassword1!"))
        assertFalse(companyAdminReq.toString().contains("c.admin"))
        assertFalse(companyAdminReq.toString().contains("CompanyAdminPassword1!"))
        assertFalse(companyAdminReq.toString().contains("owner@acme.pl"))
        assertFalse(createCompanyReq.toString().contains("acme-build"))
        assertFalse(createCompanyReq.toString().contains("Acme Secret Name"))
        assertFalse(createCompanyResp.toString().contains("OneTimeTempPassword1!"))
        assertFalse(updateCompanyReq.toString().contains("Renamed Corp"))
    }

    private fun <T> anyNonNull(fallback: T): T {
        any<T>()
        return fallback
    }
}

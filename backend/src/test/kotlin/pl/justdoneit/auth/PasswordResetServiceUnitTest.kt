package pl.justdoneit.auth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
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
import pl.justdoneit.shared.EmailNormalizer
import pl.justdoneit.shared.PhoneNumberNormalizer
import pl.justdoneit.shared.UserRole
import pl.justdoneit.shared.UserSessionInvalidator
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserRepository
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class PasswordResetServiceUnitTest {

    @Test
    fun `delivers generated code end-to-end and confirms reset, and suppresses delivery failures without 500 enumeration`() {
        val now = Instant.parse("2026-12-27T12:00:00Z")
        val clock = Clock.fixed(now, ZoneOffset.UTC)
        val userRepository = mock(UserRepository::class.java)
        val tokenRepository = mock(PasswordResetTokenRepository::class.java)
        val sessionInvalidator = mock(UserSessionInvalidator::class.java)
        val passwordEncoder = BCryptPasswordEncoder(4)
        val codeGenerator = PasswordResetCodeGenerator(
            JwtProperties(secret = "unit-test-hmac-secret-at-least-32-bytes-long")
        )
        val storedTokens = mutableListOf<PasswordResetTokenEntity>()
        val delivered = mutableListOf<PasswordResetDeliveryRequest>()
        var failDelivery = false

        val user = UserEntity(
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

        `when`(userRepository.findIdByEmail("t.nowak@justdoneit.pl")).thenReturn(user.id)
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

        val service = PasswordResetService(
            userRepository = userRepository,
            passwordResetTokenRepository = tokenRepository,
            passwordResetCodeGenerator = codeGenerator,
            passwordResetDeliveryService = deliveryService,
            passwordResetProperties = PasswordResetProperties(),
            emailNormalizer = EmailNormalizer(),
            phoneNumberNormalizer = PhoneNumberNormalizer(),
            passwordEncoder = passwordEncoder,
            loginRateLimiter = LoginRateLimiter(LoginRateLimitProperties(), clock),
            userSessionInvalidator = sessionInvalidator,
            transactionTemplate = immediateTxTemplate,
            clock = clock
        )

        // 1. Happy path delivery -> confirm using delivered code
        val response = service.requestPasswordReset(ForgotPasswordRequest("T.Nowak@JustDoneIt.pl"), "10.0.0.1")
        assertEquals(PasswordResetService.NEUTRAL_RESPONSE, response)
        assertEquals(1, delivered.size)
        val delivery = delivered.single()
        assertEquals(PasswordResetChannel.EMAIL, delivery.channel)
        assertEquals("t.nowak@justdoneit.pl", delivery.destination)
        assertFalse(delivery.toString().contains(delivery.formattedCode))
        assertFalse(delivery.toString().contains(delivery.destination))

        service.confirmPasswordReset(
            ConfirmPasswordResetRequest(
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
        verify(sessionInvalidator).invalidateUserSessions(user.id, now)

        // 2. Delivery provider failure still returns neutral 202 response (no 500 enumeration oracle)
        failDelivery = true
        val fallbackResponse = service.requestPasswordReset(ForgotPasswordRequest("t.nowak@justdoneit.pl"), "10.0.0.2")
        assertEquals(PasswordResetService.NEUTRAL_RESPONSE, fallbackResponse)
    }

    @Test
    fun `masks secrets and PII in auth request DTO toString`() {
        val loginStr = LoginRequest("t.nowak", "SecretPass123!").toString()
        val forgotStr = ForgotPasswordRequest("t.nowak@justdoneit.pl").toString()
        val confirmStr = ConfirmPasswordResetRequest("t.nowak@justdoneit.pl", "A7K9-M2P4", "NewSecret123!").toString()
        val changeStr = ChangePasswordRequest("OldSecret123!", "NewSecret123!").toString()

        assertFalse(loginStr.contains("SecretPass123!"))
        assertFalse(loginStr.contains("t.nowak"))
        assertFalse(forgotStr.contains("t.nowak@justdoneit.pl"))
        assertFalse(confirmStr.contains("t.nowak@justdoneit.pl"))
        assertFalse(confirmStr.contains("A7K9-M2P4"))
        assertFalse(confirmStr.contains("NewSecret123!"))
        assertFalse(changeStr.contains("OldSecret123!"))
        assertFalse(changeStr.contains("NewSecret123!"))
    }
}

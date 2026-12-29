package pl.justdoneit.auth

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionTemplate
import pl.justdoneit.company.CompanyRepository
import pl.justdoneit.shared.CompanySlugNormalizer
import pl.justdoneit.shared.EmailNormalizer
import pl.justdoneit.shared.PhoneNumberNormalizer
import pl.justdoneit.shared.UserSessionInvalidator
import pl.justdoneit.user.UserEntity
import pl.justdoneit.user.UserRepository
import java.time.Clock
import java.time.Duration
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executor

@Service
class PasswordResetService(
    private val companyRepository: CompanyRepository,
    private val userRepository: UserRepository,
    private val passwordResetTokenRepository: PasswordResetTokenRepository,
    private val passwordResetCodeGenerator: PasswordResetCodeGenerator,
    private val passwordResetDeliveryService: PasswordResetDeliveryService,
    private val passwordResetProperties: PasswordResetProperties,
    private val companySlugNormalizer: CompanySlugNormalizer,
    private val emailNormalizer: EmailNormalizer,
    private val phoneNumberNormalizer: PhoneNumberNormalizer,
    private val passwordEncoder: PasswordEncoder,
    private val loginRateLimiter: LoginRateLimiter,
    private val userSessionInvalidator: UserSessionInvalidator,
    private val transactionTemplate: TransactionTemplate,
    private val clock: Clock,
    @Qualifier(PasswordResetDeliveryConfig.DELIVERY_EXECUTOR_BEAN)
    private val deliveryExecutor: Executor
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun requestPasswordReset(request: ForgotPasswordRequest, clientIp: String): ForgotPasswordResponse {
        // Rate-limit strictly by IP without rolling back on per-user caps (zero enumeration oracle).
        loginRateLimiter.checkForgotPasswordRateLimit(clientIp)

        val contact = resolveContact(request.identifier) ?: return NEUTRAL_RESPONSE
        val userId = findUserIdByTenantAndContact(request.companySlug, contact) ?: return NEUTRAL_RESPONSE
        val tokenId = UUID.randomUUID()
        val generatedCode = passwordResetCodeGenerator.generate(userId, tokenId)
        val now = clock.instant()
        val expiresAt = now.plus(passwordResetProperties.ttl)

        val deliveryRequest = transactionTemplate.execute {
            val managedUser = lockActiveUserMatchingContact(userId, contact) ?: return@execute null

            // Per-user cooldown & 24h cap: silently suppress while still returning neutral 202 Accepted.
            if (!passwordResetProperties.cooldown.isZero &&
                passwordResetTokenRepository.existsByUserIdAndCreatedAtAfter(
                    managedUser.id,
                    now.minus(passwordResetProperties.cooldown)
                )
            ) {
                return@execute null
            }
            val recentCount = passwordResetTokenRepository.countByUserIdAndCreatedAtAfter(
                managedUser.id,
                now.minus(DAILY_CAP_WINDOW)
            )
            if (recentCount >= passwordResetProperties.maxRequestsPerDay) {
                return@execute null
            }

            passwordResetTokenRepository.revokeAllActiveByUserId(managedUser.id, now)
            passwordResetTokenRepository.save(
                PasswordResetTokenEntity(
                    id = tokenId,
                    userId = managedUser.id,
                    codeHash = generatedCode.codeHash,
                    channel = contact.channel,
                    failedAttempts = 0,
                    expiresAt = expiresAt,
                    createdAt = now
                )
            )
            PasswordResetDeliveryRequest(
                userId = managedUser.id,
                channel = contact.channel,
                destination = contact.normalizedValue,
                formattedCode = generatedCode.formattedCode,
                expiresAt = expiresAt
            )
        }

        if (deliveryRequest != null) {
            deliveryExecutor.execute {
                try {
                    passwordResetDeliveryService.deliver(deliveryRequest)
                } catch (ex: Exception) {
                    log.error(
                        "Password reset delivery failed for userId={} via channel={}",
                        deliveryRequest.userId,
                        deliveryRequest.channel,
                        ex
                    )
                }
            }
        }

        return NEUTRAL_RESPONSE
    }

    fun confirmPasswordReset(request: ConfirmPasswordResetRequest, clientIp: String) {
        val rawCompanySlug = request.companySlug
        val tenantKey = if (rawCompanySlug.isNullOrBlank()) {
            LoginRateLimiter.PLATFORM_TENANT_KEY
        } else {
            companySlugNormalizer.normalizeOrNull(rawCompanySlug) ?: LoginRateLimiter.INVALID_TENANT_KEY
        }
        val contact = resolveContact(request.identifier)
        val rateLimitKey = contact?.normalizedValue ?: request.identifier.trim().lowercase(Locale.ROOT)
        loginRateLimiter.checkResetConfirmRateLimit(clientIp, rateLimitKey, tenantKey)

        val canonicalCode = passwordResetCodeGenerator.normalizeOrNull(request.code)
        // Encode outside DB transaction (also equalizes response timing across invalid/valid contacts)
        val encodedNewPassword = checkNotNull(passwordEncoder.encode(request.newPassword))
        if (contact == null) {
            throw InvalidPasswordResetCodeException()
        }

        val userId = findUserIdByTenantAndContact(rawCompanySlug, contact)
            ?: throw InvalidPasswordResetCodeException()
        val now = clock.instant()

        val outcome = checkNotNull(
            transactionTemplate.execute {
                val managedUser = lockActiveUserMatchingContact(userId, contact)
                    ?: return@execute ConfirmOutcome.INVALID_CODE

                val activeToken = passwordResetTokenRepository.findActiveByUserIdForUpdate(managedUser.id)
                    .firstOrNull()
                    ?: return@execute ConfirmOutcome.INVALID_CODE

                if (!activeToken.expiresAt.isAfter(now)) {
                    activeToken.usedAt = now
                    passwordResetTokenRepository.save(activeToken)
                    return@execute ConfirmOutcome.INVALID_CODE
                }

                if (activeToken.channel != contact.channel) {
                    return@execute ConfirmOutcome.INVALID_CODE
                }

                if (activeToken.failedAttempts >= passwordResetProperties.maxAttempts) {
                    activeToken.usedAt = now
                    passwordResetTokenRepository.save(activeToken)
                    return@execute ConfirmOutcome.INVALID_CODE
                }

                val providedCodeHash = canonicalCode?.let {
                    passwordResetCodeGenerator.computeCodeHash(managedUser.id, activeToken.id, it)
                }
                val codeMatches = providedCodeHash != null &&
                    passwordResetCodeGenerator.constantTimeEquals(activeToken.codeHash, providedCodeHash)

                if (!codeMatches) {
                    activeToken.failedAttempts += 1
                    if (activeToken.failedAttempts >= passwordResetProperties.maxAttempts) {
                        activeToken.usedAt = now
                    }
                    passwordResetTokenRepository.save(activeToken)
                    return@execute ConfirmOutcome.INVALID_CODE
                }

                activeToken.usedAt = now
                passwordResetTokenRepository.save(activeToken)

                managedUser.passwordHash = encodedNewPassword
                managedUser.mustChangePassword = false
                managedUser.tokenVersion += 1L
                managedUser.updatedAt = now
                userRepository.save(managedUser)

                userSessionInvalidator.invalidateUserSessions(managedUser.id, now)
                ConfirmOutcome.SUCCESS
            }
        )

        if (outcome != ConfirmOutcome.SUCCESS) {
            throw InvalidPasswordResetCodeException()
        }
    }

    private fun lockActiveUserMatchingContact(userId: UUID, contact: ResolvedContact): UserEntity? {
        val managedUser = userRepository.findByIdForUpdate(userId) ?: return null
        if (!managedUser.isActive) return null
        val companyId = managedUser.companyId
        if (companyId != null && companyRepository.findById(companyId).orElse(null)?.isActive != true) {
            return null
        }
        val currentDestination = when (contact.channel) {
            PasswordResetChannel.EMAIL -> managedUser.email
            PasswordResetChannel.PHONE -> managedUser.phone
        }
        return managedUser.takeIf { currentDestination == contact.normalizedValue }
    }

    private fun resolveContact(rawIdentifier: String): ResolvedContact? {
        val trimmed = rawIdentifier.trim()
        if (trimmed.isEmpty()) return null
        return if (trimmed.contains('@')) {
            emailNormalizer.normalizeOrNull(trimmed)?.let { ResolvedContact(PasswordResetChannel.EMAIL, it) }
        } else {
            phoneNumberNormalizer.normalizeOrNull(trimmed)?.let { ResolvedContact(PasswordResetChannel.PHONE, it) }
        }
    }

    private fun findUserIdByTenantAndContact(rawCompanySlug: String?, contact: ResolvedContact): UUID? {
        if (rawCompanySlug.isNullOrBlank()) {
            return when (contact.channel) {
                PasswordResetChannel.EMAIL -> userRepository.findIdByCompanyIdIsNullAndEmail(contact.normalizedValue)
                PasswordResetChannel.PHONE -> userRepository.findIdByCompanyIdIsNullAndPhone(contact.normalizedValue)
            }
        }
        val slug = companySlugNormalizer.normalizeOrNull(rawCompanySlug) ?: return null
        val company = companyRepository.findBySlug(slug)?.takeIf { it.isActive } ?: return null
        return when (contact.channel) {
            PasswordResetChannel.EMAIL -> userRepository.findIdByCompanyIdAndEmail(company.id, contact.normalizedValue)
            PasswordResetChannel.PHONE -> userRepository.findIdByCompanyIdAndPhone(company.id, contact.normalizedValue)
        }
    }

    private data class ResolvedContact(
        val channel: PasswordResetChannel,
        val normalizedValue: String
    )

    private enum class ConfirmOutcome {
        SUCCESS,
        INVALID_CODE
    }

    companion object {
        private val DAILY_CAP_WINDOW: Duration = Duration.ofHours(24)
        val NEUTRAL_RESPONSE = ForgotPasswordResponse(
            message = "If the provided contact details match an active account, password reset instructions have been sent."
        )
    }
}

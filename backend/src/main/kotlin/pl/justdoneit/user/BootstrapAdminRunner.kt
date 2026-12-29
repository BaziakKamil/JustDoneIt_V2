package pl.justdoneit.user

import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.core.annotation.Order
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import pl.justdoneit.company.CompanyEntity
import pl.justdoneit.company.CompanyRepository
import pl.justdoneit.shared.CompanySlugNormalizer
import pl.justdoneit.shared.EmailNormalizer
import pl.justdoneit.shared.PasswordPolicy
import pl.justdoneit.shared.PhoneNumberNormalizer
import pl.justdoneit.shared.UserRole
import pl.justdoneit.shared.UsernameNormalizer
import java.time.Clock

@Component
@Order(1)
class BootstrapAdminRunner(
    private val properties: BootstrapAdminProperties,
    private val companyRepository: CompanyRepository,
    private val userRepository: UserRepository,
    private val companySlugNormalizer: CompanySlugNormalizer,
    private val usernameNormalizer: UsernameNormalizer,
    private val emailNormalizer: EmailNormalizer,
    private val phoneNumberNormalizer: PhoneNumberNormalizer,
    private val passwordEncoder: PasswordEncoder,
    private val clock: Clock
) : ApplicationRunner {

    private val log = LoggerFactory.getLogger(javaClass)

    @Transactional
    override fun run(args: ApplicationArguments) {
        if (!properties.isConfigured) return
        if (userRepository.existsByCompanyIdIsNotNull()) return

        val normalizedSlug = companySlugNormalizer.normalize(properties.companySlug)
        require(!companySlugNormalizer.isReserved(normalizedSlug)) {
            CompanySlugNormalizer.RESERVED_MESSAGE
        }
        val normalizedUsername = usernameNormalizer.normalize(properties.username)
        val normalizedEmail = properties.email.takeIf { it.isNotBlank() }?.let { emailNormalizer.normalize(it) }
        val normalizedPhone = properties.phone.takeIf { it.isNotBlank() }?.let { phoneNumberNormalizer.normalize(it) }
        require(PasswordPolicy.isValidNewPassword(properties.password)) {
            "app.bootstrap-admin.password must be at least ${PasswordPolicy.MIN_LENGTH} characters and at most ${PasswordPolicy.BCRYPT_MAX_BYTES} UTF-8 bytes"
        }

        val now = clock.instant()
        val company = companyRepository.findBySlug(normalizedSlug) ?: companyRepository.save(
            CompanyEntity(
                slug = normalizedSlug,
                name = properties.companyName.trim().ifEmpty { normalizedSlug },
                isActive = true,
                createdAt = now,
                updatedAt = now
            )
        )

        val saved = userRepository.save(
            UserEntity(
                companyId = company.id,
                username = normalizedUsername,
                fullName = properties.fullName.trim().ifEmpty { "Administrator" },
                email = normalizedEmail,
                phone = normalizedPhone,
                specialization = properties.specialization.trim().ifEmpty { "admin" },
                role = UserRole.ADMIN,
                passwordHash = checkNotNull(passwordEncoder.encode(properties.password)),
                mustChangePassword = properties.requirePasswordChange,
                isActive = true,
                createdAt = now,
                updatedAt = now
            )
        )
        log.info("Bootstrapped initial ADMIN account with id={} for companyId={}", saved.id, company.id)
    }
}

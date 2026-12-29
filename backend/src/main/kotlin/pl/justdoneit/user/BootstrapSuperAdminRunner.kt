package pl.justdoneit.user

import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.core.annotation.Order
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import pl.justdoneit.shared.EmailNormalizer
import pl.justdoneit.shared.PasswordPolicy
import pl.justdoneit.shared.PhoneNumberNormalizer
import pl.justdoneit.shared.UserRole
import pl.justdoneit.shared.UsernameNormalizer
import java.time.Clock

@Component
@Order(0)
class BootstrapSuperAdminRunner(
    private val properties: BootstrapSuperAdminProperties,
    private val userRepository: UserRepository,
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
        if (userRepository.existsByRole(UserRole.SUPER_ADMIN)) return

        val normalizedUsername = usernameNormalizer.normalize(properties.username)
        val normalizedEmail = properties.email.takeIf { it.isNotBlank() }?.let { emailNormalizer.normalize(it) }
        val normalizedPhone = properties.phone.takeIf { it.isNotBlank() }?.let { phoneNumberNormalizer.normalize(it) }
        require(PasswordPolicy.isValidNewPassword(properties.password)) {
            "app.bootstrap-super-admin.password must be at least ${PasswordPolicy.MIN_LENGTH} characters and at most ${PasswordPolicy.BCRYPT_MAX_BYTES} UTF-8 bytes"
        }

        val now = clock.instant()
        val saved = userRepository.save(
            UserEntity(
                companyId = null,
                username = normalizedUsername,
                fullName = properties.fullName.trim().ifEmpty { "Platform Super Admin" },
                email = normalizedEmail,
                phone = normalizedPhone,
                specialization = properties.specialization.trim().ifEmpty { "platform" },
                role = UserRole.SUPER_ADMIN,
                passwordHash = checkNotNull(passwordEncoder.encode(properties.password)),
                mustChangePassword = properties.requirePasswordChange,
                isActive = true,
                createdAt = now,
                updatedAt = now
            )
        )
        log.info("Bootstrapped initial SUPER_ADMIN account with id={}", saved.id)
    }
}

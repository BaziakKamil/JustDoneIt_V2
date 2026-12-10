package pl.justdoneit.user

import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import pl.justdoneit.shared.PasswordPolicy
import pl.justdoneit.shared.PhoneNumberNormalizer
import pl.justdoneit.shared.UserRole
import java.time.Clock

@Component
class BootstrapAdminRunner(
    private val properties: BootstrapAdminProperties,
    private val userRepository: UserRepository,
    private val phoneNumberNormalizer: PhoneNumberNormalizer,
    private val passwordEncoder: PasswordEncoder,
    private val clock: Clock
) : ApplicationRunner {

    private val log = LoggerFactory.getLogger(javaClass)

    @Transactional
    override fun run(args: ApplicationArguments) {
        if (!properties.isConfigured) return
        if (userRepository.count() > 0L) return

        val normalizedPhone = phoneNumberNormalizer.normalize(properties.phone)
        require(PasswordPolicy.isValidNewPassword(properties.password)) {
            "app.bootstrap-admin.password must be at least ${PasswordPolicy.MIN_LENGTH} characters and at most ${PasswordPolicy.BCRYPT_MAX_BYTES} UTF-8 bytes"
        }

        val now = clock.instant()
        val saved = userRepository.save(
            UserEntity(
                fullName = properties.fullName.trim().ifEmpty { "Administrator" },
                phone = normalizedPhone,
                specialization = properties.specialization.trim().ifEmpty { "admin" },
                role = UserRole.ADMIN,
                passwordHash = checkNotNull(passwordEncoder.encode(properties.password)),
                mustChangePassword = false,
                isActive = true,
                createdAt = now,
                updatedAt = now
            )
        )
        log.info("Bootstrapped initial ADMIN account with id={}", saved.id)
    }
}

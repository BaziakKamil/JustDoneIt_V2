package pl.justdoneit.auth

import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Instant
import java.util.UUID

data class PasswordResetDeliveryRequest(
    val userId: UUID,
    val channel: PasswordResetChannel,
    val destination: String,
    val formattedCode: String,
    val expiresAt: Instant
) {
    override fun toString(): String =
        "PasswordResetDeliveryRequest(userId=$userId, channel=$channel, destination=***, code=***, expiresAt=$expiresAt)"
}

interface PasswordResetDeliveryService {
    fun deliver(request: PasswordResetDeliveryRequest)
}

class LoggingPasswordResetDeliveryService(
    private val properties: PasswordResetProperties
) : PasswordResetDeliveryService {

    private val log = LoggerFactory.getLogger(javaClass)

    init {
        if (properties.logCodeEnabled) {
            log.warn("app.password-reset.log-code-enabled=true: plaintext password reset codes will be logged (DEV ONLY!)")
        }
    }

    override fun deliver(request: PasswordResetDeliveryRequest) {
        if (properties.logCodeEnabled) {
            log.info(
                "DEV password reset code for userId={} via channel={} expiresAt={}: {}",
                request.userId,
                request.channel,
                request.expiresAt,
                request.formattedCode
            )
        } else {
            log.info(
                "Password reset delivery triggered for userId={} via channel={} (expiresAt={})",
                request.userId,
                request.channel,
                request.expiresAt
            )
        }
    }
}

@Configuration
class PasswordResetDeliveryConfig {
    @Bean
    @ConditionalOnMissingBean(PasswordResetDeliveryService::class)
    fun defaultPasswordResetDeliveryService(
        properties: PasswordResetProperties
    ): PasswordResetDeliveryService = LoggingPasswordResetDeliveryService(properties)
}

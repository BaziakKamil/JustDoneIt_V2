package pl.justdoneit.auth

import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.env.Environment
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor
import java.time.Instant
import java.util.Locale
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
    private val properties: PasswordResetProperties,
    activeProfiles: Set<String> = emptySet()
) : PasswordResetDeliveryService {

    private val log = LoggerFactory.getLogger(javaClass)

    init {
        validateLogCodeProfileGuard(properties, activeProfiles)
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

    companion object {
        val ALLOWED_LOG_CODE_PROFILES: Set<String> = setOf("dev", "local", "test")

        /**
         * Fails fast when plaintext reset-code logging is enabled unless ALL active Spring
         * profiles are explicitly in `dev`/`local`/`test` (rejects empty or mixed `prod,dev`).
         */
        fun validateLogCodeProfileGuard(properties: PasswordResetProperties, activeProfiles: Set<String>) {
            if (!properties.logCodeEnabled) return
            val normalizedProfiles = activeProfiles
                .map { it.trim().lowercase(Locale.ROOT) }
                .filter { it.isNotEmpty() }
                .toSet()
            val allowed = normalizedProfiles.isNotEmpty() &&
                normalizedProfiles.all { it in ALLOWED_LOG_CODE_PROFILES }
            check(allowed) {
                "app.password-reset.log-code-enabled=true is forbidden outside exclusive local/dev/test Spring profiles (active=$normalizedProfiles)"
            }
        }
    }
}

@Configuration
class PasswordResetDeliveryConfig(
    properties: PasswordResetProperties,
    environment: Environment
) {
    private val log = LoggerFactory.getLogger(javaClass)

    init {
        // Enforce profile guard unconditionally even if a custom PasswordResetDeliveryService bean is supplied
        LoggingPasswordResetDeliveryService.validateLogCodeProfileGuard(
            properties = properties,
            activeProfiles = environment.activeProfiles.toSet()
        )
    }

    @Bean
    @ConditionalOnMissingBean(PasswordResetDeliveryService::class)
    fun defaultPasswordResetDeliveryService(
        properties: PasswordResetProperties,
        environment: Environment
    ): PasswordResetDeliveryService = LoggingPasswordResetDeliveryService(
        properties = properties,
        activeProfiles = environment.activeProfiles.toSet()
    )

    /**
     * Bounded Spring-managed async executor for dispatching password-reset notifications
     * after DB commit, eliminating response timing side channels once SMTP/SMS delivery
     * providers are plugged in and draining gracefully on shutdown.
     */
    @Bean(name = [DELIVERY_EXECUTOR_BEAN])
    fun passwordResetDeliveryExecutor(): ThreadPoolTaskExecutor = ThreadPoolTaskExecutor().apply {
        corePoolSize = 2
        maxPoolSize = 2
        setAllowCoreThreadTimeOut(true)
        keepAliveSeconds = 60
        queueCapacity = MAX_QUEUED_DELIVERIES
        setThreadNamePrefix("pwd-reset-delivery-")
        setWaitForTasksToCompleteOnShutdown(true)
        setAwaitTerminationSeconds(10)
        setRejectedExecutionHandler { _, _ ->
            log.error("Password reset delivery executor queue is full; dropping async delivery task")
        }
        initialize()
    }

    companion object {
        const val DELIVERY_EXECUTOR_BEAN = "passwordResetDeliveryExecutor"
        private const val MAX_QUEUED_DELIVERIES = 256
    }
}

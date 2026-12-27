package pl.justdoneit.auth

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

@ConfigurationProperties(prefix = "app.password-reset")
data class PasswordResetProperties(
    val ttl: Duration = Duration.ofMinutes(15),
    val maxAttempts: Int = 5,
    val logCodeEnabled: Boolean = false
) {
    init {
        require(ttl > Duration.ZERO) { "app.password-reset.ttl must be positive" }
        require(maxAttempts > 0) { "app.password-reset.max-attempts must be positive" }
    }
}

package pl.justdoneit.config

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

@ConfigurationProperties(prefix = "app.rate-limit.login")
data class LoginRateLimitProperties(
    val maxAttempts: Int = 5,
    val window: Duration = Duration.ofMinutes(15)
) {
    init {
        require(maxAttempts > 0) { "app.rate-limit.login.max-attempts must be positive" }
        require(window > Duration.ZERO) { "app.rate-limit.login.window must be positive" }
    }
}

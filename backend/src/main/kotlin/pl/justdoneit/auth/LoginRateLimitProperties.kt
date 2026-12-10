package pl.justdoneit.auth

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

@ConfigurationProperties(prefix = "app.rate-limit.login")
data class LoginRateLimitProperties(
    val maxAttempts: Int = 5,
    val maxAttemptsPerIp: Int = 25,
    val maxAttemptsPerPhone: Int = 15,
    val window: Duration = Duration.ofMinutes(15),
    val authEndpointMaxRequestsPerMinute: Int = 60
) {
    init {
        require(maxAttempts > 0) { "app.rate-limit.login.max-attempts must be positive" }
        require(maxAttemptsPerIp >= maxAttempts) {
            "app.rate-limit.login.max-attempts-per-ip must be >= max-attempts"
        }
        require(maxAttemptsPerPhone >= maxAttempts) {
            "app.rate-limit.login.max-attempts-per-phone must be >= max-attempts"
        }
        require(window > Duration.ZERO) { "app.rate-limit.login.window must be positive" }
        require(authEndpointMaxRequestsPerMinute > 0) {
            "app.rate-limit.login.auth-endpoint-max-requests-per-minute must be positive"
        }
    }
}

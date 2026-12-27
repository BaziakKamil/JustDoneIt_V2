package pl.justdoneit.auth

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

@ConfigurationProperties(prefix = "app.rate-limit.login")
data class LoginRateLimitProperties(
    val maxAttempts: Int = 5,
    val maxAttemptsPerIp: Int = 25,
    val maxAttemptsPerUsername: Int = 15,
    val window: Duration = Duration.ofMinutes(15),
    val authEndpointMaxRequestsPerMinute: Int = 60,
    val forgotPasswordMaxRequestsPerWindow: Int = 5,
    val resetConfirmMaxRequestsPerWindow: Int = 10,
    val resetConfirmMaxRequestsPerIpAndIdentifier: Int = 5
) {
    init {
        require(maxAttempts > 0) { "app.rate-limit.login.max-attempts must be positive" }
        require(maxAttemptsPerIp >= maxAttempts) {
            "app.rate-limit.login.max-attempts-per-ip must be >= max-attempts"
        }
        require(maxAttemptsPerUsername >= maxAttempts) {
            "app.rate-limit.login.max-attempts-per-username must be >= max-attempts"
        }
        require(window > Duration.ZERO) { "app.rate-limit.login.window must be positive" }
        require(authEndpointMaxRequestsPerMinute > 0) {
            "app.rate-limit.login.auth-endpoint-max-requests-per-minute must be positive"
        }
        require(forgotPasswordMaxRequestsPerWindow > 0) {
            "app.rate-limit.login.forgot-password-max-requests-per-window must be positive"
        }
        require(resetConfirmMaxRequestsPerIpAndIdentifier > 0) {
            "app.rate-limit.login.reset-confirm-max-requests-per-ip-and-identifier must be positive"
        }
        require(resetConfirmMaxRequestsPerWindow >= resetConfirmMaxRequestsPerIpAndIdentifier) {
            "app.rate-limit.login.reset-confirm-max-requests-per-window must be >= reset-confirm-max-requests-per-ip-and-identifier"
        }
    }
}

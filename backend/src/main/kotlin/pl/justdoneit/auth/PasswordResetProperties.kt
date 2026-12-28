package pl.justdoneit.auth

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

@ConfigurationProperties(prefix = "app.password-reset")
data class PasswordResetProperties(
    val ttl: Duration = Duration.ofMinutes(15),
    val maxAttempts: Int = 5,
    val cooldown: Duration = Duration.ofSeconds(60),
    val maxRequestsPerDay: Int = 5,
    val hmacSecret: String = "",
    val logCodeEnabled: Boolean = false
) {
    init {
        require(ttl > Duration.ZERO) { "app.password-reset.ttl must be positive" }
        require(maxAttempts > 0) { "app.password-reset.max-attempts must be positive" }
        require(!cooldown.isNegative) { "app.password-reset.cooldown must not be negative" }
        require(maxRequestsPerDay > 0) { "app.password-reset.max-requests-per-day must be positive" }
        if (hmacSecret.isNotBlank()) {
            require(hmacSecret.trim().toByteArray(Charsets.UTF_8).size >= MIN_HMAC_SECRET_BYTES) {
                "app.password-reset.hmac-secret must be at least $MIN_HMAC_SECRET_BYTES bytes (256 bits) when set"
            }
        }
    }

    override fun toString(): String =
        "PasswordResetProperties(ttl=$ttl, maxAttempts=$maxAttempts, cooldown=$cooldown, maxRequestsPerDay=$maxRequestsPerDay, hmacSecret=***, logCodeEnabled=$logCodeEnabled)"

    companion object {
        private const val MIN_HMAC_SECRET_BYTES = 32
    }
}

package pl.justdoneit.config

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

@ConfigurationProperties(prefix = "app.auth")
data class AuthCacheProperties(
    val userStateCacheTtl: Duration = Duration.ofSeconds(30)
) {
    init {
        require(userStateCacheTtl > Duration.ZERO) { "app.auth.user-state-cache-ttl must be positive" }
    }
}

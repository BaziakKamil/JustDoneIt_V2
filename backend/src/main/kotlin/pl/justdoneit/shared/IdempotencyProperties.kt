package pl.justdoneit.shared

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

@ConfigurationProperties(prefix = "app.idempotency")
data class IdempotencyProperties(
    val ttl: Duration = Duration.ofDays(7)
) {
    init {
        require(!ttl.isZero && !ttl.isNegative) { "app.idempotency.ttl must be positive" }
        require(ttl <= MAX_TTL) { "app.idempotency.ttl must not exceed 30 days" }
    }

    companion object {
        private val MAX_TTL: Duration = Duration.ofDays(30)
    }
}

package pl.justdoneit.auth

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

@ConfigurationProperties(prefix = "app.jwt")
data class JwtProperties(
    val secret: String,
    val issuer: String = "justdoneit",
    val accessTokenTtl: Duration = Duration.ofMinutes(15),
    val refreshTokenTtl: Duration = Duration.ofDays(30)
) {
    init {
        require(secret.isNotBlank() && secret.trim().toByteArray(Charsets.UTF_8).size >= MIN_SECRET_BYTES) {
            "app.jwt.secret must be non-blank and at least $MIN_SECRET_BYTES bytes (256 bits) for HS256"
        }
        require(issuer.isNotBlank()) { "app.jwt.issuer must not be blank" }
        require(accessTokenTtl > Duration.ZERO) { "app.jwt.access-token-ttl must be positive" }
        require(refreshTokenTtl > Duration.ZERO) { "app.jwt.refresh-token-ttl must be positive" }
    }

    override fun toString(): String =
        "JwtProperties(secret=***, issuer='$issuer', accessTokenTtl=$accessTokenTtl, refreshTokenTtl=$refreshTokenTtl)"

    companion object {
        private const val MIN_SECRET_BYTES = 32
    }
}

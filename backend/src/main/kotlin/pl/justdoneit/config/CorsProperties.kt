package pl.justdoneit.config

import org.springframework.boot.context.properties.ConfigurationProperties
import pl.justdoneit.shared.CorsOriginAllowlist

@ConfigurationProperties(prefix = "app.cors")
data class CorsProperties(
    val allowedOrigins: List<String> = emptyList(),
    override val allowCredentials: Boolean = true
) : CorsOriginAllowlist {
    override val sanitizedOrigins: List<String> = allowedOrigins.map { it.trim() }.filter { it.isNotEmpty() }

    init {
        require(!(allowCredentials && sanitizedOrigins.any { it == "*" })) {
            "app.cors.allowed-origins must not contain '*' when allow-credentials is true"
        }
        sanitizedOrigins.forEach { origin ->
            require(!origin.equals("null", ignoreCase = true)) {
                "app.cors.allowed-origins must not contain 'null'"
            }
            if (origin != "*") {
                require(CorsOriginAllowlist.normalizeHttpOriginOrNull(origin) != null) {
                    "Invalid CORS origin '$origin': must be scheme://host[:port] with http or https"
                }
            }
        }
    }
}

package pl.justdoneit.config

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app.cors")
data class CorsProperties(
    val allowedOrigins: List<String> = emptyList(),
    val allowCredentials: Boolean = true
) {
    val sanitizedOrigins: List<String> = allowedOrigins.map { it.trim() }.filter { it.isNotEmpty() }

    init {
        require(!(allowCredentials && sanitizedOrigins.any { it == "*" })) {
            "app.cors.allowed-origins must not contain '*' when allow-credentials is true"
        }
        sanitizedOrigins.forEach { origin ->
            require(!origin.equals("null", ignoreCase = true)) {
                "app.cors.allowed-origins must not contain 'null'"
            }
            if (origin != "*") {
                require(ORIGIN_PATTERN.matches(origin)) {
                    "Invalid CORS origin '$origin': must use http:// or https:// without a trailing slash"
                }
            }
        }
    }

    companion object {
        private val ORIGIN_PATTERN = Regex("^https?://[^/]+$")
    }
}

package pl.justdoneit.config

import org.springframework.boot.context.properties.ConfigurationProperties
import java.net.URI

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
                validateOrigin(origin)
            }
        }
    }

    private fun validateOrigin(origin: String) {
        val uri = try {
            URI.create(origin)
        } catch (_: IllegalArgumentException) {
            throw IllegalArgumentException("Invalid CORS origin '$origin'")
        }
        val validScheme = uri.scheme == "http" || uri.scheme == "https"
        val validHost = !uri.host.isNullOrBlank()
        val noExtraParts = uri.userInfo == null &&
            uri.rawPath.isNullOrEmpty() &&
            uri.rawQuery == null &&
            uri.rawFragment == null
        val validPort = uri.port == -1 || uri.port in 1..65535
        require(validScheme && validHost && noExtraParts && validPort) {
            "Invalid CORS origin '$origin': must be scheme://host[:port] with http or https"
        }
    }
}

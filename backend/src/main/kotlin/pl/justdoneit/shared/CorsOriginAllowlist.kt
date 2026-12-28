package pl.justdoneit.shared

import java.net.URI
import java.util.Locale

/**
 * Read-only view of configured CORS origins, exposed in `shared` so `auth` CSRF guards
 * can validate browser `Origin` headers without depending on the `config` package.
 */
interface CorsOriginAllowlist {
    val sanitizedOrigins: List<String>
    val allowCredentials: Boolean

    companion object {
        /**
         * Parses and normalizes an HTTP(S) origin (`scheme://host[:port]`) without path,
         * query, fragment, or userInfo, stripping default ports (`:80` for http, `:443` for https).
         */
        fun normalizeHttpOriginOrNull(raw: String): String? {
            val uri = try {
                URI.create(raw.trim())
            } catch (_: IllegalArgumentException) {
                return null
            }
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
            if (scheme != "http" && scheme != "https") return null
            val host = uri.host?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() } ?: return null
            val noExtraParts = uri.userInfo == null &&
                uri.rawPath.isNullOrEmpty() &&
                uri.rawQuery == null &&
                uri.rawFragment == null
            if (!noExtraParts) return null
            val port = uri.port
            if (port != -1 && port !in 1..65535) return null
            val defaultPort = port == -1 || (scheme == "http" && port == 80) || (scheme == "https" && port == 443)
            return if (defaultPort) "$scheme://$host" else "$scheme://$host:$port"
        }
    }
}

package pl.justdoneit.config

import org.apache.catalina.util.NetMaskSet
import org.springframework.boot.cloud.CloudPlatform
import org.springframework.boot.context.properties.bind.Binder
import org.springframework.core.env.Environment
import org.springframework.stereotype.Component
import java.net.InetAddress
import java.util.Locale
import java.util.regex.Pattern
import java.util.regex.PatternSyntaxException

/**
 * Fails fast on startup when forwarded-header processing is misconfigured:
 * - Resolves properties via Spring Boot's relaxed `Binder` (matching `ServerProperties` and
 *   `TomcatServerProperties` so camelCase / snake_case overrides cannot bypass validation)
 *   and detects `CloudPlatform` auto-activation when strategy is blank.
 * - Rejects `framework` strategy (Spring's `ForwardedHeaderFilter` ignores Tomcat's
 *   `internal-proxies` allowlist and trusts `X-Forwarded-For` from any client IP).
 * - Requires an explicit, non-catch-all `server.tomcat.remoteip.internal-proxies` allowlist
 *   whenever Tomcat's `RemoteIpValve` is active (handling both Tomcat 11 CIDR and regex modes).
 * - Also validates `server.tomcat.remoteip.trusted-proxies` when configured.
 */
@Component
class ForwardHeadersSecurityValidator(
    environment: Environment
) {
    init {
        validate(environment)
    }

    companion object {
        private val DISABLED_STRATEGIES = setOf("", "none")
        private val ALLOWED_NATIVE_STRATEGIES = setOf("native", "web-server")

        // Public IPv4 probes across all four /2 quadrants (+ RFC 5737) and global IPv6 prefixes (+ RFC 3849)
        private val PUBLIC_PROBE_ADDRESSES: List<Pair<String, InetAddress>> = listOf(
            "1.1.1.1",
            "64.233.160.1",
            "128.0.0.1",
            "192.0.2.1",
            "198.51.100.1",
            "203.0.113.1",
            "2001:db8::1",
            "2606:4700::1",
            "2a00:1450::1"
        ).map { literal -> literal to InetAddress.ofLiteral(literal) }

        fun validate(environment: Environment) {
            val binder = Binder.get(environment)
            validate(
                forwardHeadersStrategy = binder.bindString("server.forward-headers-strategy", "none"),
                internalProxies = binder.bindString("server.tomcat.remoteip.internal-proxies"),
                requestHeaderForwardedStrategy = binder.bindString("server.request.header.forwarded.strategy"),
                trustedProxies = binder.bindString("server.tomcat.remoteip.trusted-proxies"),
                remoteIpHeader = binder.bindString("server.tomcat.remoteip.remote-ip-header"),
                protocolHeader = binder.bindString("server.tomcat.remoteip.protocol-header"),
                cloudPlatformUsesForwardHeaders = CloudPlatform.getActive(environment)?.isUsingForwardHeaders == true
            )
        }

        private fun Binder.bindString(name: String, default: String = ""): String =
            bind(name, String::class.java).orElse(null) ?: default

        fun validate(
            forwardHeadersStrategy: String,
            internalProxies: String,
            requestHeaderForwardedStrategy: String = "",
            trustedProxies: String = "",
            remoteIpHeader: String = "",
            protocolHeader: String = "",
            cloudPlatformUsesForwardHeaders: Boolean = false
        ) {
            val effectiveStrategy = requestHeaderForwardedStrategy.trim()
                .ifEmpty { forwardHeadersStrategy.trim() }
                .lowercase(Locale.ROOT)
                .replace('_', '-')

            check(effectiveStrategy in DISABLED_STRATEGIES || effectiveStrategy in ALLOWED_NATIVE_STRATEGIES) {
                "Forwarded headers strategy '$effectiveStrategy' is not allowed. " +
                    "Use 'none' or 'native' (with an explicit server.tomcat.remoteip.internal-proxies allowlist); " +
                    "'framework' trusts X-Forwarded-For from arbitrary clients."
            }

            val cloudAutoEnabled = effectiveStrategy.isEmpty() && cloudPlatformUsesForwardHeaders
            val remoteIpValveActive = effectiveStrategy in ALLOWED_NATIVE_STRATEGIES ||
                cloudAutoEnabled ||
                remoteIpHeader.isNotBlank() ||
                protocolHeader.isNotBlank()
            if (!remoteIpValveActive) {
                return
            }

            check(internalProxies.isNotBlank()) {
                "server.tomcat.remoteip.internal-proxies must be explicitly configured when forwarded headers are enabled"
            }
            validateProxySpec("server.tomcat.remoteip.internal-proxies", internalProxies)

            if (trustedProxies.isNotBlank()) {
                validateProxySpec("server.tomcat.remoteip.trusted-proxies", trustedProxies)
            }
        }

        private fun validateProxySpec(propertyName: String, rawSpec: String) {
            check(rawSpec == rawSpec.trim()) {
                "$propertyName must not have leading or trailing whitespace"
            }
            // Tomcat 11 RemoteIpValve switches to NetMaskSet CIDR mode whenever '/' appears after index 0
            if (rawSpec.indexOf('/') > 0) {
                val segments = rawSpec.split(',')
                check(segments.none { it.trim().isEmpty() }) {
                    "$propertyName contains an empty CIDR entry"
                }
                check(segments.none { it.trim().endsWith("/0") }) {
                    "$propertyName must not contain a catch-all '/0' CIDR range"
                }
                val netMaskSet = try {
                    NetMaskSet.parse(rawSpec)
                } catch (ex: IllegalArgumentException) {
                    throw IllegalStateException("$propertyName is not a valid CIDR list: ${ex.message}", ex)
                }
                PUBLIC_PROBE_ADDRESSES.forEach { (literal, address) ->
                    check(!netMaskSet.contains(address)) {
                        "$propertyName matches public IP '$literal' and is overly permissive"
                    }
                }
            } else {
                val pattern = try {
                    Pattern.compile(rawSpec)
                } catch (ex: PatternSyntaxException) {
                    throw IllegalStateException(
                        "$propertyName is not a valid regular expression: ${ex.description}",
                        ex
                    )
                }
                PUBLIC_PROBE_ADDRESSES.forEach { (literal, _) ->
                    check(!pattern.matcher(literal).matches()) {
                        "$propertyName matches public IP '$literal' and is overly permissive"
                    }
                }
            }
        }
    }
}

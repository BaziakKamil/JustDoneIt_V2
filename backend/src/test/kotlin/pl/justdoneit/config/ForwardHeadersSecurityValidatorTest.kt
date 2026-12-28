package pl.justdoneit.config

import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.mock.env.MockEnvironment

class ForwardHeadersSecurityValidatorTest {

    @Test
    fun `allows disabled strategy and explicit non-wildcard native CIDR or regex allowlists`() {
        ForwardHeadersSecurityValidator.validate("none", "")
        ForwardHeadersSecurityValidator.validate("", "")
        ForwardHeadersSecurityValidator.validate(
            forwardHeadersStrategy = "native",
            internalProxies = "10\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}|127\\.0\\.0\\.1"
        )
        ForwardHeadersSecurityValidator.validate(
            forwardHeadersStrategy = "web-server",
            internalProxies = "10.0.0.0/8,127.0.0.1/32,::1/128"
        )
        ForwardHeadersSecurityValidator.validate(
            forwardHeadersStrategy = "WEB_SERVER",
            internalProxies = "10.0.0.0/8,127.0.0.1/32,::1/128"
        )
        ForwardHeadersSecurityValidator.validate(
            forwardHeadersStrategy = "native",
            internalProxies = "10.0.0.0/8",
            trustedProxies = "172.16.0.0/12"
        )
    }

    @Test
    fun `rejects framework strategy and unknown strategies regardless of property name or relaxed binding`() {
        assertThrows(IllegalStateException::class.java) {
            ForwardHeadersSecurityValidator.validate("framework", "10.0.0.1")
        }
        assertThrows(IllegalStateException::class.java) {
            ForwardHeadersSecurityValidator.validate(
                forwardHeadersStrategy = "none",
                internalProxies = "10.0.0.1",
                requestHeaderForwardedStrategy = "framework"
            )
        }
        assertThrows(IllegalStateException::class.java) {
            ForwardHeadersSecurityValidator.validate("custom-invalid", "10.0.0.1")
        }

        // Relaxed camelCase overrides via Spring Boot Binder cannot bypass validation
        val camelCaseFramework = MockEnvironment()
            .withProperty("server.forwardHeadersStrategy", "framework")
        assertThrows(IllegalStateException::class.java) {
            ForwardHeadersSecurityValidator.validate(camelCaseFramework)
        }

        val camelCaseCatchAll = MockEnvironment()
            .withProperty("server.forwardHeadersStrategy", "native")
            .withProperty("server.tomcat.remoteip.internalProxies", ".*")
        assertThrows(IllegalStateException::class.java) {
            ForwardHeadersSecurityValidator.validate(camelCaseCatchAll)
        }

        val camelCaseProtocolHeader = MockEnvironment()
            .withProperty("server.tomcat.remoteip.protocolHeader", "X-Forwarded-Proto")
        assertThrows(IllegalStateException::class.java) {
            ForwardHeadersSecurityValidator.validate(camelCaseProtocolHeader)
        }

        // CloudPlatform auto-enables forward headers when strategy is blank
        assertThrows(IllegalStateException::class.java) {
            ForwardHeadersSecurityValidator.validate(
                forwardHeadersStrategy = "",
                internalProxies = "",
                cloudPlatformUsesForwardHeaders = true
            )
        }
    }

    @Test
    fun `requires internal proxies when remote-ip-header or protocol-header activates Tomcat valve`() {
        assertThrows(IllegalStateException::class.java) {
            ForwardHeadersSecurityValidator.validate(
                forwardHeadersStrategy = "none",
                internalProxies = "",
                remoteIpHeader = "x-forwarded-for"
            )
        }
        assertThrows(IllegalStateException::class.java) {
            ForwardHeadersSecurityValidator.validate(
                forwardHeadersStrategy = "none",
                internalProxies = "",
                protocolHeader = "x-forwarded-proto"
            )
        }
    }

    @Test
    fun `rejects catch-all CIDR masks across all quadrants, catch-all regex variants, whitespace, and malformed syntax`() {
        val badInternalSpecs = listOf(
            "",
            "   ",
            " 10.0.0.0/8",
            "10.0.0.0/8 ",
            "0.0.0.0/0",
            "0.0.0.0/1",
            "128.0.0.0/2",
            "0.0.0.0/1,128.0.0.0/2",
            "::/0",
            "0.0.0.0/1,128.0.0.0/1",
            "2000::/3",
            "2600::/4",
            "10.0.0.0/8,",
            "not-a-cidr/99",
            ".*",
            "(.*)",
            "10\\.0\\.0\\.1|.*",
            "^.*$",
            "[unclosed-regex"
        )

        badInternalSpecs.forEach { badSpec ->
            assertThrows(IllegalStateException::class.java, {
                ForwardHeadersSecurityValidator.validate("native", badSpec)
            }, "Expected '$badSpec' to be rejected")
        }
    }

    @Test
    fun `rejects catch-all or malformed trusted-proxies when configured`() {
        assertThrows(IllegalStateException::class.java) {
            ForwardHeadersSecurityValidator.validate(
                forwardHeadersStrategy = "native",
                internalProxies = "10.0.0.0/8",
                trustedProxies = "0.0.0.0/0"
            )
        }
        assertThrows(IllegalStateException::class.java) {
            ForwardHeadersSecurityValidator.validate(
                forwardHeadersStrategy = "native",
                internalProxies = "10.0.0.0/8",
                trustedProxies = ".*"
            )
        }
    }
}

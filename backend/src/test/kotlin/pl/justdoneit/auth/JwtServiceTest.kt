package pl.justdoneit.auth

import com.nimbusds.jose.jwk.source.ImmutableSecret
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder
import pl.justdoneit.shared.UserRole
import pl.justdoneit.user.UserEntity
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import javax.crypto.spec.SecretKeySpec

class JwtServiceTest {

    private val baseTime = Instant.parse("2026-12-08T20:00:00Z")
    private val sampleCompanyId = UUID.randomUUID()
    private val properties = JwtProperties(
        secret = "unit-test-secret-key-with-at-least-32-bytes",
        issuer = "justdoneit-unit-test",
        accessTokenTtl = Duration.ofMinutes(15)
    )
    private val sampleUser = UserEntity(
        companyId = sampleCompanyId,
        username = "a.kowalska",
        fullName = "Anna Kowalska",
        phone = "+48500200300",
        specialization = "brygadzista",
        role = UserRole.SUPERVISOR,
        passwordHash = "irrelevant"
    )

    @Test
    fun `generates and parses valid access token`() {
        val clock = Clock.fixed(baseTime, ZoneOffset.UTC)
        val jwtService = JwtService(properties, clock)

        val token = jwtService.generateAccessToken(sampleUser)
        val parsed = jwtService.parseAccessToken(token)

        assertEquals(ParsedAccessToken(sampleUser.id, UserRole.SUPERVISOR, 0L, sampleCompanyId), parsed)
    }

    @Test
    fun `generates and parses SUPER_ADMIN token without cid claim and rejects malformed cid`() {
        val clock = Clock.fixed(baseTime, ZoneOffset.UTC)
        val jwtService = JwtService(properties, clock)
        val superAdmin = UserEntity(
            companyId = null,
            username = "superadmin",
            fullName = "Platform Admin",
            specialization = "platform",
            role = UserRole.SUPER_ADMIN,
            passwordHash = "irrelevant"
        )

        val token = jwtService.generateAccessToken(superAdmin)
        assertEquals(ParsedAccessToken(superAdmin.id, UserRole.SUPER_ADMIN, 0L, null), jwtService.parseAccessToken(token))

        val key = SecretKeySpec(properties.secret.toByteArray(Charsets.UTF_8), "HmacSHA256")
        val encoder = NimbusJwtEncoder(ImmutableSecret(key))
        val badCidToken = encoder.encode(
            JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder()
                    .issuer(properties.issuer)
                    .subject(sampleUser.id.toString())
                    .issuedAt(baseTime)
                    .expiresAt(baseTime.plusSeconds(300))
                    .claim("role", "WORKER")
                    .claim("tv", 0L)
                    .claim("cid", "not-a-uuid")
                    .build()
            )
        ).tokenValue
        assertNull(jwtService.parseAccessToken(badCidToken))
    }

    @Test
    fun `rejects expired access token using injected clock`() {
        val issueService = JwtService(properties, Clock.fixed(baseTime, ZoneOffset.UTC))
        val token = issueService.generateAccessToken(sampleUser)

        val afterExpiryService = JwtService(
            properties,
            Clock.fixed(baseTime.plus(Duration.ofMinutes(16)), ZoneOffset.UTC)
        )

        assertNull(afterExpiryService.parseAccessToken(token))
    }

    @Test
    fun `rejects tampered, malformed, and wrong-issuer tokens`() {
        val clock = Clock.fixed(baseTime, ZoneOffset.UTC)
        val jwtService = JwtService(properties, clock)
        val validToken = jwtService.generateAccessToken(sampleUser)

        val tamperedToken = validToken.dropLast(4) + "AAAA"
        assertNull(jwtService.parseAccessToken(tamperedToken))
        assertNull(jwtService.parseAccessToken("not-a-jwt"))
        assertNull(jwtService.parseAccessToken(""))

        val otherIssuerService = JwtService(properties.copy(issuer = "other-issuer"), clock)
        val wrongIssuerToken = otherIssuerService.generateAccessToken(sampleUser)
        assertNull(jwtService.parseAccessToken(wrongIssuerToken))
    }

    @Test
    fun `rejects token with invalid role or non-UUID subject`() {
        val clock = Clock.fixed(baseTime, ZoneOffset.UTC)
        val jwtService = JwtService(properties, clock)
        val key = SecretKeySpec(properties.secret.toByteArray(Charsets.UTF_8), "HmacSHA256")
        val encoder = NimbusJwtEncoder(ImmutableSecret(key))
        val header = JwsHeader.with(MacAlgorithm.HS256).build()

        val badRoleToken = encoder.encode(
            JwtEncoderParameters.from(
                header,
                JwtClaimsSet.builder()
                    .issuer(properties.issuer)
                    .subject(sampleUser.id.toString())
                    .issuedAt(baseTime)
                    .expiresAt(baseTime.plusSeconds(300))
                    .claim("role", "UNKNOWN_ROLE")
                    .build()
            )
        ).tokenValue
        assertNull(jwtService.parseAccessToken(badRoleToken))

        val badSubjectToken = encoder.encode(
            JwtEncoderParameters.from(
                header,
                JwtClaimsSet.builder()
                    .issuer(properties.issuer)
                    .subject("not-a-uuid")
                    .issuedAt(baseTime)
                    .expiresAt(baseTime.plusSeconds(300))
                    .claim("role", "WORKER")
                    .build()
            )
        ).tokenValue
        val missingTvToken = encoder.encode(
            JwtEncoderParameters.from(
                header,
                JwtClaimsSet.builder()
                    .issuer(properties.issuer)
                    .subject(sampleUser.id.toString())
                    .issuedAt(baseTime)
                    .expiresAt(baseTime.plusSeconds(300))
                    .claim("role", "WORKER")
                    .build()
            )
        ).tokenValue
        assertNull(jwtService.parseAccessToken(missingTvToken))
    }
}

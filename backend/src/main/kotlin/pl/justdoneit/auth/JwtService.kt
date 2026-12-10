package pl.justdoneit.auth

import com.nimbusds.jose.jwk.source.ImmutableSecret
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.security.oauth2.jwt.JwtException
import org.springframework.security.oauth2.jwt.JwtIssuerValidator
import org.springframework.security.oauth2.jwt.JwtTimestampValidator
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder
import org.springframework.stereotype.Service
import pl.justdoneit.shared.AuthenticatedUser
import pl.justdoneit.shared.UserRole
import pl.justdoneit.user.UserEntity
import java.time.Clock
import java.time.Duration
import java.util.UUID
import javax.crypto.spec.SecretKeySpec

@Service
class JwtService(
    private val jwtProperties: JwtProperties,
    private val clock: Clock
) {
    private val secretKey = SecretKeySpec(jwtProperties.secret.toByteArray(Charsets.UTF_8), HMAC_ALGORITHM)
    private val jwtEncoder: JwtEncoder = NimbusJwtEncoder(ImmutableSecret(secretKey))
    private val jwtDecoder: JwtDecoder = NimbusJwtDecoder.withSecretKey(secretKey)
        .macAlgorithm(MacAlgorithm.HS256)
        .build()
        .apply {
            val timestampValidator = JwtTimestampValidator(CLOCK_SKEW).apply { setClock(clock) }
            val issuerValidator = JwtIssuerValidator(jwtProperties.issuer)
            setJwtValidator(DelegatingOAuth2TokenValidator(timestampValidator, issuerValidator))
        }

    fun generateAccessToken(user: UserEntity): String {
        val now = clock.instant()
        val claims = JwtClaimsSet.builder()
            .issuer(jwtProperties.issuer)
            .subject(user.id.toString())
            .issuedAt(now)
            .expiresAt(now.plus(jwtProperties.accessTokenTtl))
            .claim(ROLE_CLAIM, user.role.name)
            .build()

        val header = JwsHeader.with(MacAlgorithm.HS256).build()
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).tokenValue
    }

    fun parseAccessToken(token: String): AuthenticatedUser? = try {
        val jwt = jwtDecoder.decode(token)
        if (jwt.expiresAt == null || jwt.issuedAt == null) {
            null
        } else {
            val subject = jwt.subject ?: return null
            val roleClaim = jwt.getClaimAsString(ROLE_CLAIM) ?: return null
            AuthenticatedUser(
                userId = UUID.fromString(subject),
                role = UserRole.valueOf(roleClaim)
            )
        }
    } catch (_: JwtException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    fun accessTokenExpiresInSeconds(): Long = jwtProperties.accessTokenTtl.toSeconds()

    companion object {
        private const val HMAC_ALGORITHM = "HmacSHA256"
        private const val ROLE_CLAIM = "role"
        private val CLOCK_SKEW: Duration = Duration.ofSeconds(10)
    }
}

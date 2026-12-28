package pl.justdoneit.auth

import org.springframework.stereotype.Component
import pl.justdoneit.shared.CryptoHashing
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID

@Component
class PasswordResetCodeGenerator(
    jwtProperties: JwtProperties,
    passwordResetProperties: PasswordResetProperties
) {
    private val secureRandom = SecureRandom()
    private val hmacKeyBytes: ByteArray = if (passwordResetProperties.hmacSecret.isNotBlank()) {
        passwordResetProperties.hmacSecret.trim().toByteArray(Charsets.UTF_8)
    } else {
        CryptoHashing.deriveSubkey(jwtProperties.secret, HMAC_KEY_DOMAIN_CONTEXT)
    }

    fun generate(userId: UUID, tokenId: UUID): GeneratedResetCode {
        val raw = buildString(CODE_LENGTH) {
            repeat(CODE_LENGTH) {
                append(ALPHABET[secureRandom.nextInt(ALPHABET.length)])
            }
        }
        return GeneratedResetCode(
            canonicalCode = raw,
            formattedCode = "${raw.substring(0, 4)}-${raw.substring(4, CODE_LENGTH)}",
            codeHash = computeCodeHash(userId, tokenId, raw)
        )
    }

    fun normalizeOrNull(rawInput: String?): String? {
        if (rawInput == null || rawInput.contains('\u0000')) {
            return null
        }
        val cleaned = rawInput.trim()
            .replace("-", "")
            .replace(" ", "")
            .uppercase(Locale.ROOT)
        if (cleaned.length != CODE_LENGTH) {
            return null
        }
        return cleaned.takeIf { code -> code.all { it in ALPHABET_SET } }
    }

    fun computeCodeHash(userId: UUID, tokenId: UUID, canonicalCode: String): String =
        CryptoHashing.hmacSha256Hex(
            keyBytes = hmacKeyBytes,
            message = "pwd-reset:$userId:$tokenId:$canonicalCode"
        )

    fun constantTimeEquals(expectedHash: String, actualHash: String): Boolean =
        CryptoHashing.constantTimeEquals(expectedHash, actualHash)

    data class GeneratedResetCode(
        val canonicalCode: String,
        val formattedCode: String,
        val codeHash: String
    ) {
        override fun toString(): String = "GeneratedResetCode(code=***)"
    }

    companion object {
        const val CODE_LENGTH = 8
        private const val HMAC_KEY_DOMAIN_CONTEXT = "justdoneit:password-reset:hmac:v1"
        private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
        private val ALPHABET_SET: Set<Char> = ALPHABET.toSet()
    }
}

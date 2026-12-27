package pl.justdoneit.auth

import org.springframework.stereotype.Component
import pl.justdoneit.shared.CryptoHashing
import java.security.SecureRandom
import java.util.UUID

@Component
class PasswordResetCodeGenerator(
    private val jwtProperties: JwtProperties
) {
    private val secureRandom = SecureRandom()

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
            .uppercase()
        if (cleaned.length != CODE_LENGTH) {
            return null
        }
        return cleaned.takeIf { code -> code.all { it in ALPHABET_SET } }
    }

    fun computeCodeHash(userId: UUID, tokenId: UUID, canonicalCode: String): String =
        CryptoHashing.hmacSha256Hex(
            secret = jwtProperties.secret,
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
        private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
        private val ALPHABET_SET: Set<Char> = ALPHABET.toSet()
    }
}

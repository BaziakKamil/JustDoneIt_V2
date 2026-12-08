package pl.justdoneit.auth

import org.springframework.stereotype.Component
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.HexFormat

@Component
class RefreshTokenGenerator {

    private val secureRandom = SecureRandom()
    private val hexFormat = HexFormat.of()

    fun generateRawToken(): String {
        val bytes = ByteArray(TOKEN_BYTE_LENGTH)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun sha256Hex(rawToken: String): String {
        val digest = MessageDigest.getInstance(HASH_ALGORITHM)
            .digest(rawToken.toByteArray(Charsets.UTF_8))
        return hexFormat.formatHex(digest)
    }

    companion object {
        private const val TOKEN_BYTE_LENGTH = 32
        private const val HASH_ALGORITHM = "SHA-256"
    }
}

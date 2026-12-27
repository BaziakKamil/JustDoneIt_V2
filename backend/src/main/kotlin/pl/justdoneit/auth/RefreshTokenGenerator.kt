package pl.justdoneit.auth

import org.springframework.stereotype.Component
import pl.justdoneit.shared.CryptoHashing
import java.security.SecureRandom
import java.util.Base64

@Component
class RefreshTokenGenerator {

    private val secureRandom = SecureRandom()

    fun generateRawToken(): String {
        val bytes = ByteArray(TOKEN_BYTE_LENGTH)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun sha256Hex(rawToken: String): String = CryptoHashing.sha256Hex(rawToken)

    companion object {
        private const val TOKEN_BYTE_LENGTH = 32
    }
}

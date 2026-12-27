package pl.justdoneit.shared

import java.security.MessageDigest
import java.util.HexFormat
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object CryptoHashing {
    private const val SHA_256 = "SHA-256"
    private const val HMAC_SHA_256 = "HmacSHA256"
    private val hexFormat: HexFormat = HexFormat.of()

    fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance(SHA_256)
            .digest(value.toByteArray(Charsets.UTF_8))
        return hexFormat.formatHex(digest)
    }

    fun hmacSha256Hex(secret: String, message: String): String {
        val mac = Mac.getInstance(HMAC_SHA_256)
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), HMAC_SHA_256))
        return hexFormat.formatHex(mac.doFinal(message.toByteArray(Charsets.UTF_8)))
    }

    fun constantTimeEquals(expected: String, actual: String): Boolean =
        MessageDigest.isEqual(
            expected.toByteArray(Charsets.UTF_8),
            actual.toByteArray(Charsets.UTF_8)
        )
}

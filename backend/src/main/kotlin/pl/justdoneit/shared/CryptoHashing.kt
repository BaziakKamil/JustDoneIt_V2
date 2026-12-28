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

    fun hmacSha256Hex(secret: String, message: String): String =
        hmacSha256Hex(secret.toByteArray(Charsets.UTF_8), message)

    fun hmacSha256Hex(keyBytes: ByteArray, message: String): String {
        val mac = Mac.getInstance(HMAC_SHA_256)
        mac.init(SecretKeySpec(keyBytes, HMAC_SHA_256))
        return hexFormat.formatHex(mac.doFinal(message.toByteArray(Charsets.UTF_8)))
    }

    /**
     * Derives a domain-separated 256-bit subkey via 2-step RFC 5869 HKDF-SHA256
     * (Extract with 32-byte zero salt + Expand T(1) with `domainContext || 0x01`) so
     * secondary subsystems never share raw key material with JWT signing.
     */
    fun deriveSubkey(masterSecret: String, domainContext: String): ByteArray {
        val prk = hmacSha256Bytes(ByteArray(32), masterSecret.toByteArray(Charsets.UTF_8))
        val infoBytes = domainContext.toByteArray(Charsets.UTF_8)
        val expandInput = ByteArray(infoBytes.size + 1)
        infoBytes.copyInto(expandInput)
        expandInput[infoBytes.size] = 0x01
        return hmacSha256Bytes(prk, expandInput)
    }

    private fun hmacSha256Bytes(keyBytes: ByteArray, messageBytes: ByteArray): ByteArray {
        val mac = Mac.getInstance(HMAC_SHA_256)
        mac.init(SecretKeySpec(keyBytes, HMAC_SHA_256))
        return mac.doFinal(messageBytes)
    }

    fun constantTimeEquals(expected: String, actual: String): Boolean =
        MessageDigest.isEqual(
            expected.toByteArray(Charsets.UTF_8),
            actual.toByteArray(Charsets.UTF_8)
        )
}

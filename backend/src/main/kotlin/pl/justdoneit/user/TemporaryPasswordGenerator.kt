package pl.justdoneit.user

import org.springframework.stereotype.Component
import pl.justdoneit.shared.PasswordPolicy
import java.security.SecureRandom

@Component
class TemporaryPasswordGenerator {

    private val secureRandom = SecureRandom()

    fun generate(length: Int = DEFAULT_LENGTH): String {
        require(length in PasswordPolicy.MIN_LENGTH..PasswordPolicy.BCRYPT_MAX_BYTES) {
            "Temporary password length must be between ${PasswordPolicy.MIN_LENGTH} and ${PasswordPolicy.BCRYPT_MAX_BYTES}"
        }

        val chars = CharArray(length)
        chars[0] = randomChar(UPPERCASE)
        chars[1] = randomChar(LOWERCASE)
        chars[2] = randomChar(DIGITS)
        chars[3] = randomChar(SYMBOLS)

        for (i in 4 until length) {
            chars[i] = randomChar(ALL_CHARS)
        }

        for (i in length - 1 downTo 1) {
            val j = secureRandom.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }

        return String(chars)
    }

    private fun randomChar(alphabet: String): Char =
        alphabet[secureRandom.nextInt(alphabet.length)]

    companion object {
        private const val DEFAULT_LENGTH = 16
        private const val UPPERCASE = "ABCDEFGHJKLMNPQRSTUVWXYZ"
        private const val LOWERCASE = "abcdefghijkmnopqrstuvwxyz"
        private const val DIGITS = "23456789"
        private const val SYMBOLS = "!@#\$%&*?-_"
        private const val ALL_CHARS = UPPERCASE + LOWERCASE + DIGITS + SYMBOLS
    }
}

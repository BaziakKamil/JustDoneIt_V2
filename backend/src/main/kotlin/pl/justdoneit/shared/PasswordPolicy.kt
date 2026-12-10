package pl.justdoneit.shared

object PasswordPolicy {
    const val MIN_LENGTH = 10
    const val BCRYPT_MAX_BYTES = 72
    const val LENGTH_MESSAGE = "Password must be between 10 and 72 characters"
    const val BYTE_LIMIT_MESSAGE = "Password must not exceed 72 UTF-8 bytes"

    fun exceedsBcryptByteLimit(rawPassword: String): Boolean =
        rawPassword.toByteArray(Charsets.UTF_8).size > BCRYPT_MAX_BYTES

    fun isValidNewPassword(rawPassword: String): Boolean =
        rawPassword.isNotBlank() &&
            rawPassword.length >= MIN_LENGTH &&
            !exceedsBcryptByteLimit(rawPassword)
}

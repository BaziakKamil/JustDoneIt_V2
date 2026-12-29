package pl.justdoneit.shared

import org.springframework.stereotype.Component
import java.util.Locale

@Component
class UsernameNormalizer {
    fun normalizeOrNull(rawUsername: String?): String? {
        if (rawUsername == null || rawUsername.contains('\u0000')) {
            return null
        }
        val normalized = rawUsername.trim().lowercase(Locale.ROOT)
        return normalized.takeIf { USERNAME_REGEX.matches(it) }
    }

    fun normalize(rawUsername: String): String =
        normalizeOrNull(rawUsername)
            ?: throw IllegalArgumentException(INVALID_MESSAGE)

    companion object {
        const val MIN_LENGTH = 3
        const val MAX_LENGTH = 64
        const val INVALID_MESSAGE =
            "Username must be 3-64 characters, start with a letter or digit, and contain only lowercase letters, digits, '.', '_' or '-'"
        private val USERNAME_REGEX = Regex("^[a-z0-9][a-z0-9._-]{2,63}$")
    }
}

@Component
class EmailNormalizer {
    fun normalizeOrNull(rawEmail: String?): String? {
        if (rawEmail == null || rawEmail.contains('\u0000')) {
            return null
        }
        val normalized = rawEmail.trim().lowercase(Locale.ROOT)
        if (normalized.length !in MIN_LENGTH..MAX_LENGTH) {
            return null
        }
        return normalized.takeIf { EMAIL_REGEX.matches(it) }
    }

    fun normalize(rawEmail: String): String =
        normalizeOrNull(rawEmail)
            ?: throw IllegalArgumentException(INVALID_MESSAGE)

    companion object {
        const val MIN_LENGTH = 3
        const val MAX_LENGTH = 255
        const val INVALID_MESSAGE = "Invalid email address format"
        private val EMAIL_REGEX =
            Regex("^[a-z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+$")
    }
}

@Component
class CompanySlugNormalizer {
    fun normalizeOrNull(rawSlug: String?): String? {
        if (rawSlug == null || rawSlug.contains('\u0000')) {
            return null
        }
        val normalized = rawSlug.trim().lowercase(Locale.ROOT)
        return normalized.takeIf { SLUG_REGEX.matches(it) }
    }

    fun isReserved(slug: String): Boolean = slug in RESERVED_SLUGS

    fun normalize(rawSlug: String): String =
        normalizeOrNull(rawSlug)
            ?: throw IllegalArgumentException(INVALID_MESSAGE)

    companion object {
        const val MIN_LENGTH = 3
        const val MAX_LENGTH = 63
        const val INVALID_MESSAGE =
            "Company slug must be 3-63 characters, start and end with a lowercase letter or digit, and contain only lowercase letters, digits, or '-'"
        const val RESERVED_MESSAGE = "This company slug is reserved and cannot be used"
        private val SLUG_REGEX = Regex("^[a-z0-9][a-z0-9-]{1,61}[a-z0-9]$")
        private val RESERVED_SLUGS = setOf(
            "admin",
            "api",
            "app",
            "auth",
            "billing",
            "health",
            "help",
            "internal",
            "login",
            "logout",
            "mail",
            "platform",
            "public",
            "root",
            "static",
            "status",
            "superadmin",
            "support",
            "system",
            "www"
        )
    }
}

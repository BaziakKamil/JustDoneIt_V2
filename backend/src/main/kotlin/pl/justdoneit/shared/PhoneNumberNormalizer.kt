package pl.justdoneit.shared

import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil
import org.springframework.stereotype.Component

class InvalidPhoneNumberException(message: String) : RuntimeException(message)

@Component
class PhoneNumberNormalizer {

    private val phoneNumberUtil: PhoneNumberUtil = PhoneNumberUtil.getInstance()

    fun normalize(rawPhone: String): String =
        normalizeOrNull(rawPhone) ?: throw InvalidPhoneNumberException("Invalid phone number format")

    fun normalizeOrNull(rawPhone: String): String? {
        val trimmed = rawPhone.trim()
        if (trimmed.isEmpty()) return null

        return try {
            val parsed = phoneNumberUtil.parse(trimmed, DEFAULT_REGION)
            if (!phoneNumberUtil.isValidNumber(parsed)) return null
            phoneNumberUtil.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164)
        } catch (_: NumberParseException) {
            null
        }
    }

    companion object {
        private const val DEFAULT_REGION = "PL"
    }
}

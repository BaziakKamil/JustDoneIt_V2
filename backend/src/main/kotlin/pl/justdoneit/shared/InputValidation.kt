package pl.justdoneit.shared

import java.time.Instant

object InputValidation {
    const val MAX_SEARCH_LENGTH = 100
    private val MIN_SYNC_TIMESTAMP: Instant = Instant.parse("1970-01-01T00:00:00Z")
    private val MAX_SYNC_TIMESTAMP: Instant = Instant.parse("9999-12-31T23:59:59Z")

    fun validateUpdatedSince(updatedSince: Instant?): Instant? {
        if (updatedSince == null) return null
        if (updatedSince.isBefore(MIN_SYNC_TIMESTAMP) || updatedSince.isAfter(MAX_SYNC_TIMESTAMP)) {
            throw ValidationException(
                mapOf("updatedSince" to "updatedSince must be between 1970-01-01T00:00:00Z and 9999-12-31T23:59:59Z")
            )
        }
        return updatedSince
    }

    fun validateRequiredText(
        fieldName: String,
        rawValue: String,
        label: String,
        errors: MutableMap<String, String>
    ): String? {
        if (rawValue.contains('\u0000')) {
            errors[fieldName] = "$label contains invalid characters"
            return null
        }
        val trimmed = rawValue.trim()
        if (trimmed.isEmpty()) {
            errors[fieldName] = "$label must not be blank"
            return null
        }
        return trimmed
    }

    fun validateOptionalText(
        fieldName: String,
        rawValue: String,
        label: String,
        errors: MutableMap<String, String>
    ): String? {
        if (rawValue.contains('\u0000')) {
            errors[fieldName] = "$label contains invalid characters"
            return null
        }
        return rawValue.trim().ifEmpty { null }
    }

    fun validateSearchQuery(rawSearch: String?): String {
        if (rawSearch == null) return ""
        if (rawSearch.contains('\u0000')) {
            throw ValidationException(mapOf("search" to "Search query contains invalid characters"))
        }
        val trimmed = rawSearch.trim()
        if (trimmed.length > MAX_SEARCH_LENGTH) {
            throw ValidationException(mapOf("search" to "Search query must not exceed $MAX_SEARCH_LENGTH characters"))
        }
        return trimmed
    }
}

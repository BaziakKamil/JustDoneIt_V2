package pl.justdoneit.shared

object InputValidation {
    const val MAX_SEARCH_LENGTH = 100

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

package pl.justdoneit.shared

import java.util.UUID

object HttpPreconditions {
    const val SERVER_TIME_HEADER = "X-Server-Time"
    const val PRIVATE_NO_CACHE = "private, no-cache"
    private const val MAX_HEADER_LENGTH = 1024

    fun projectEtag(version: Long): String = "\"p-$version\""

    fun stageEtag(version: Long): String = "\"s-$version\""

    fun attachmentEtag(id: UUID, contentSha256: String?): String =
        if (!contentSha256.isNullOrBlank()) "\"sha256-$contentSha256\"" else "\"att-$id\""

    /**
     * RFC 9110 Section 13.1.2 weak comparison for GET conditional requests (If-None-Match).
     */
    fun matchesIfNoneMatch(headerValue: String?, currentEtag: String): Boolean {
        if (headerValue.isNullOrBlank() || headerValue.length > MAX_HEADER_LENGTH) {
            return false
        }
        val normalizedCurrent = stripWeakPrefix(currentEtag.trim())
        val tokens = parseEntityTags(headerValue) ?: return false
        return tokens.any { token ->
            token == "*" || stripWeakPrefix(token) == normalizedCurrent
        }
    }

    /**
     * RFC 9110 Section 13.1.1 strong comparison for state-changing requests (If-Match).
     * Missing header (null) keeps backwards compatibility for clients that do not send preconditions.
     */
    fun assertIfMatch(headerValue: String?, vararg acceptedStrongEtags: String) {
        if (headerValue == null) {
            return
        }
        if (headerValue.isBlank() || headerValue.length > MAX_HEADER_LENGTH) {
            throw PreconditionFailedException()
        }
        val tokens = parseEntityTags(headerValue) ?: throw PreconditionFailedException()
        val matched = tokens.any { token ->
            when {
                token == "*" -> true
                token.startsWith("W/") -> false
                else -> acceptedStrongEtags.any { expected ->
                    !expected.startsWith("W/") && token == expected
                }
            }
        }
        if (!matched) {
            throw PreconditionFailedException()
        }
    }

    private fun stripWeakPrefix(etag: String): String =
        if (etag.startsWith("W/")) etag.substring(2) else etag

    private fun parseEntityTags(headerValue: String): List<String>? {
        val tokens = mutableListOf<String>()
        var index = 0
        val length = headerValue.length

        while (index < length) {
            while (index < length && (isOptionalWhitespace(headerValue[index]) || headerValue[index] == ',')) {
                index += 1
            }
            if (index >= length) break

            if (headerValue[index] == '*') {
                // RFC 9110: wildcard "*" is standalone and must not be combined in a comma-separated list.
                if (tokens.isNotEmpty()) return null
                index += 1
                while (index < length && isOptionalWhitespace(headerValue[index])) index += 1
                return if (index == length) listOf("*") else null
            }

            val start = index
            if (headerValue.startsWith("W/", startIndex = index)) {
                index += 2
            }
            if (index >= length || headerValue[index] != '"') {
                return null
            }
            index += 1
            while (index < length && headerValue[index] != '"') {
                val ch = headerValue[index]
                if (ch.isISOControl()) return null
                index += 1
            }
            if (index >= length || headerValue[index] != '"') {
                return null
            }
            index += 1
            val token = headerValue.substring(start, index)
            while (index < length && isOptionalWhitespace(headerValue[index])) index += 1
            if (index < length && headerValue[index] != ',') return null
            tokens.add(token)
        }

        return tokens.takeIf { it.isNotEmpty() }
    }

    private fun isOptionalWhitespace(ch: Char): Boolean = ch == ' ' || ch == '\t'
}

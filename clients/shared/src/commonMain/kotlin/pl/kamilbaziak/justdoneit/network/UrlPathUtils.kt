/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.network

import io.ktor.http.URLBuilder
import io.ktor.http.appendPathSegments

/**
 * Safely appends URL path segments with slash encoding while rejecting blank,
 * dot-segment (`.`, `..`), backslash, and ISO control character inputs.
 */
fun URLBuilder.appendValidatedSegments(vararg segments: String) {
    val validated = segments.map { segment ->
        val trimmed = segment.trim()
        require(trimmed.isNotEmpty()) { "URL path segment must not be blank" }
        require(trimmed != "." && trimmed != "..") {
            "URL path segment must not be a dot-segment"
        }
        require(trimmed.none { it == '\\' || it.isISOControl() }) {
            "URL path segment contains forbidden characters"
        }
        trimmed
    }
    appendPathSegments(validated, encodeSlash = true)
}

/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.common

private const val BYTES_PER_KILOBYTE = 1024L
private const val BYTES_PER_MEGABYTE = 1024L * 1024L

/**
 * Pure KMP byte size formatter avoiding JVM-only `String.format`.
 */
fun formatFileSizeBytes(bytes: Long): String {
    val safeBytes = bytes.coerceAtLeast(0L)
    return when {
        safeBytes < BYTES_PER_KILOBYTE -> "$safeBytes B"
        safeBytes < BYTES_PER_MEGABYTE -> "${formatOneDecimal(safeBytes, BYTES_PER_KILOBYTE)} KB"
        else -> "${formatOneDecimal(safeBytes, BYTES_PER_MEGABYTE)} MB"
    }
}

private fun formatOneDecimal(value: Long, unit: Long): String {
    val tenths = (value * 10L + unit / 2L) / unit
    val wholePart = tenths / 10L
    val fractionalPart = tenths % 10L
    return "$wholePart.$fractionalPart"
}

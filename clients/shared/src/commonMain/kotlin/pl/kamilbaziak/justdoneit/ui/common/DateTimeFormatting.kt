/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.common

import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime

fun formatIsoDateToPolish(isoDate: String?): String? {
    val raw = isoDate?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val date = runCatching { LocalDate.parse(raw) }.getOrNull() ?: return raw
    return "${date.day.twoDigits()}.${date.month.number.twoDigits()}.${date.year}"
}

@OptIn(ExperimentalTime::class)
fun formatIsoTimestampToPolish(
    isoInstant: String?,
    timeZone: TimeZone = TimeZoneContext.System.currentTimeZone()
): String {
    val raw = isoInstant?.trim()?.takeIf { it.isNotEmpty() } ?: return ""
    val instant = runCatching { Instant.parse(raw) }.getOrNull() ?: return raw
    val local = instant.toLocalDateTime(timeZone)
    return "${local.day.twoDigits()}.${local.month.number.twoDigits()}.${local.year}, " +
        "${local.hour.twoDigits()}:${local.minute.twoDigits()}"
}

fun isValidIsoDate(input: String): Boolean {
    val raw = input.trim()
    if (raw.isEmpty()) return false
    return runCatching { LocalDate.parse(raw) }.isSuccess
}

fun compareIsoDates(start: String, end: String): Int? {
    val startDate = runCatching { LocalDate.parse(start.trim()) }.getOrNull() ?: return null
    val endDate = runCatching { LocalDate.parse(end.trim()) }.getOrNull() ?: return null
    return startDate.compareTo(endDate)
}

private fun Int.twoDigits(): String = toString().padStart(2, '0')

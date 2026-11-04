package com.dacif.pendientes

import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

fun parseDateOrNull(s: String?): LocalDate? =
    s?.trim()?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

/** Acepta "2026-11-09T09:00:00-05:00", "2026-11-09T14:00:00Z" o una hora local "2026-11-09T09:00". */
fun parseMomentOrNull(s: String?, tz: TimeZone = TimeZone.currentSystemDefault()): Instant? {
    val t = s?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    runCatching { return Instant.parse(t) }
    runCatching { return LocalDateTime.parse(t).toInstant(tz) }
    return null
}

fun today(tz: TimeZone = TimeZone.currentSystemDefault()): LocalDate =
    Clock.System.now().toLocalDateTime(tz).date

fun LocalDate.fmt(): String =
    "${dayOfMonth.toString().padStart(2, '0')}/${monthNumber.toString().padStart(2, '0')}/$year"

fun Instant.fmtLocal(tz: TimeZone = TimeZone.currentSystemDefault()): String {
    val l = toLocalDateTime(tz)
    return "${l.date.fmt()} ${l.hour.toString().padStart(2, '0')}:${l.minute.toString().padStart(2, '0')}"
}

fun nowIso(): String = Clock.System.now().toString()

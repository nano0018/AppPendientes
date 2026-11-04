package com.dacif.pendientes

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant

/** Implementado por cada plataforma (AlarmManager en Android, bandeja del sistema en Windows). */
interface ReminderScheduler {
    /** Reemplaza los recordatorios del pendiente [id] por [times]. */
    fun schedule(id: String, title: String, body: String, times: List<Instant>)
    fun cancel(id: String)
}

/** Almacén de la clave privada, protegido por la plataforma (Android Keystore / DPAPI). */
interface SecretStore {
    fun save(privateKeyPem: String)
    fun load(): String?
    fun clear()
}

const val MAX_RECORDATORIOS = 2

/**
 * - Si hay `remindAt`, solo esa hora.
 * - Si no, a la [hora] por defecto del día anterior y del día de vencimiento.
 * Solo se devuelven momentos futuros; nada para lo que ya está hecho.
 */
fun reminderTimes(
    p: Pendiente,
    hora: Int,
    now: Instant,
    tz: TimeZone = TimeZone.currentSystemDefault(),
): List<Instant> {
    if (p.hecho) return emptyList()
    parseMomentOrNull(p.remindAt, tz)?.let { at -> return listOf(at).filter { it > now } }
    val due = parseDateOrNull(p.due) ?: return emptyList()
    val t = LocalTime(hora.coerceIn(0, 23), 0)
    return listOf(due.minus(DatePeriod(days = 1)), due)
        .map { LocalDateTime(it, t).toInstant(tz) }
        .filter { it > now }
        .take(MAX_RECORDATORIOS)
}

fun reminderBody(p: Pendiente): String {
    val fecha = parseDateOrNull(p.due)?.let { "Vence ${it.fmt()}" }
    return listOfNotNull(fecha, p.categoria).joinToString(" · ")
}

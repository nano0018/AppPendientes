package com.dacif.pendientes

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/** Implementado por cada plataforma (AlarmManager en Android, bandeja del sistema en Windows). */
interface ReminderScheduler {
    /** Reemplaza los recordatorios del pendiente [id] por [times]. */
    fun schedule(id: String, title: String, body: String, times: List<Instant>)
    fun cancel(id: String)

    /** Muestra una notificación ya mismo. false si la plataforma no lo permite (p. ej. permiso denegado). */
    fun notifyNow(title: String, body: String): Boolean

    /** Resumen diario: solo lo implementa Android. */
    val soportaResumen: Boolean get() = false

    /** Programa el próximo resumen diario en [at]; null lo cancela. */
    fun scheduleDigest(at: Instant?) {}

    fun showDigest(resumen: Resumen): Boolean = false
}

data class Resumen(val titulo: String, val texto: String, val lineas: List<String>)

/**
 * Resumen del día: cuántos pendientes vencieron, vencen hoy o esta semana, y los más urgentes
 * (misma lógica que la franja "Necesita tu atención hoy"). null si no hay nada que avisar.
 */
fun resumenDelDia(items: List<Pendiente>, hoy: LocalDate): Resumen? {
    val urgentes = atencionHoy(items, hoy, max = 8)
    if (urgentes.isEmpty()) return null
    val abiertos = items.filter { !it.hecho }
    val dias = abiertos.map { it.diasHastaVencer(hoy) }
    val vencidos = dias.count { it != null && it < 0 }
    val paraHoy = dias.count { it == 0 }
    val semana = dias.count { it != null && it in 1..7 }
    val partes = buildList {
        if (vencidos > 0) add("$vencidos vencido${if (vencidos == 1) "" else "s"}")
        if (paraHoy > 0) add("$paraHoy para hoy")
        if (semana > 0) add("$semana esta semana")
    }
    val texto = partes.joinToString(" · ").ifEmpty {
        "${urgentes.size} de prioridad alta"
    }
    return Resumen(
        titulo = "Pendientes de hoy (${abiertos.size} abiertos)",
        texto = texto,
        lineas = urgentes.map { "${it.etiqueta}: ${it.pendiente.title}" },
    )
}

/** Próxima ocurrencia de [hora]:00 a partir de [now]. */
fun proximoResumen(now: Instant, hora: Int, tz: TimeZone = TimeZone.currentSystemDefault()): Instant {
    val hoy = now.toLocalDateTime(tz).date
    val t = LocalTime(hora.coerceIn(0, 23), 0)
    val hoyA = LocalDateTime(hoy, t).toInstant(tz)
    return if (hoyA > now) hoyA else LocalDateTime(hoy.plus(DatePeriod(days = 1)), t).toInstant(tz)
}

const val ID_PRUEBA = "prueba-notificacion"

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

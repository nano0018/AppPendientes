package com.dacif.pendientes

import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

enum class Nivel { CRITICO, AVISO, NORMAL }

data class Atencion(val pendiente: Pendiente, val dias: Int?, val nivel: Nivel, val etiqueta: String)

fun Pendiente.diasHastaVencer(hoy: LocalDate): Int? = parseDateOrNull(due)?.let { hoy.daysUntil(it) }

private val PRI_RANK = mapOf("alta" to 0, "media" to 1, "baja" to 2)

/** Franja "Necesita tu atención hoy": vencidos, vencen en ≤ 7 días o prioridad alta. Máximo 6. */
fun atencionHoy(items: List<Pendiente>, hoy: LocalDate, max: Int = 6): List<Atencion> =
    items.asSequence()
        .filter { !it.hecho }
        .mapNotNull { p ->
            val d = p.diasHastaVencer(hoy)
            val urgencia = when {
                d != null && d < 0 -> -1000 + d
                d != null && d <= 7 -> d
                p.priority == "alta" -> 50
                else -> return@mapNotNull null
            }
            urgencia to p
        }
        .sortedBy { it.first }
        .take(max)
        .map { (_, p) ->
            val d = p.diasHastaVencer(hoy)
            when {
                d == null -> Atencion(p, null, Nivel.NORMAL, "Prioridad alta, sin fecha fija")
                d < 0 -> Atencion(p, d, Nivel.CRITICO, "Venció hace ${-d} día${if (d == -1) "" else "s"}")
                d == 0 -> Atencion(p, d, Nivel.CRITICO, "Vence hoy")
                d == 1 -> Atencion(p, d, Nivel.AVISO, "Vence mañana")
                d <= 7 -> Atencion(p, d, Nivel.AVISO, "Vence en $d días (${parseDateOrNull(p.due)!!.fmt()})")
                else -> Atencion(p, d, Nivel.NORMAL, "Prioridad alta")
            }
        }
        .toList()

/** Orden dentro de una categoría: pendientes primero, luego prioridad, luego fecha. */
fun ordenarCategoria(items: List<Pendiente>, hoy: LocalDate): List<Pendiente> =
    items.sortedWith(
        compareBy<Pendiente> { it.hecho }
            .thenBy { PRI_RANK[it.priority] ?: 1 }
            .thenBy { it.diasHastaVencer(hoy) ?: Int.MAX_VALUE },
    )

fun categoriasVisibles(items: List<Pendiente>): List<String> {
    val extra = items.map { it.categoria }.distinct().filter { it !in CATEGORIAS_BASE }.sorted()
    return CATEGORIAS_BASE + extra
}

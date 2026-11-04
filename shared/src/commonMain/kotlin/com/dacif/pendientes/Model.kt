package com.dacif.pendientes

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

const val STATUS_PENDIENTE = "pendiente"
const val STATUS_HECHO = "hecho"
val PRIORIDADES = listOf("alta", "media", "baja")

/** Categorías que siempre se muestran (con su formulario), en este orden. Las demás van después. */
val CATEGORIAS_BASE = listOf("Lote 13", "Lote 12", "Otros FENOGE")
val SUBTITULOS_CATEGORIA = mapOf(
    "Lote 13" to "Contrato de Obra 116231-053-2025",
    "Lote 12" to "Contrato de Obra 116231-155-2025",
    "Otros FENOGE" to "Transversal / otros convenios",
)

/** Archivo que genera la sesión de Claude (ver docs/FORMATO_JSON.md). */
@Serializable
data class ExportFile(
    val version: Int = 1,
    val generadoEn: String? = null,
    val pendientes: List<PendienteDto> = emptyList(),
)

@Serializable
data class PendienteDto(
    val id: String,
    val categoria: String = "Otros FENOGE",
    val title: String,
    val detail: String = "",
    val priority: String = "media",
    val due: String? = null,
    val remindAt: String? = null,
    val status: String = STATUS_PENDIENTE,
    val fuente: String = "",
    val updatedAt: String? = null,
)

/** Pendiente tal como se guarda en el dispositivo. */
@Serializable
data class Pendiente(
    val id: String,
    val categoria: String,
    val title: String,
    val detail: String = "",
    val priority: String = "media",
    val due: String? = null,
    val remindAt: String? = null,
    val status: String = STATUS_PENDIENTE,
    val fuente: String = "",
    /** Último estado que trajo el JSON remoto; sirve para saber si Claude cambió de opinión. */
    val remoteStatus: String? = null,
    val remoteUpdatedAt: String? = null,
    val manual: Boolean = false,
) {
    val hecho: Boolean get() = status == STATUS_HECHO
}

/** Sobre cifrado que produce scripts/Protect-Pendientes.ps1. */
@Serializable
data class Envelope(val v: Int, val alg: String, val ek: String, val iv: String, val ct: String)

const val ENVELOPE_ALG = "RSA-OAEP-256+A256GCM"

val AppJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    explicitNulls = false
    prettyPrint = false
}

fun normPriority(p: String?): String = p?.lowercase()?.trim()?.takeIf { it in PRIORIDADES } ?: "media"
fun normStatus(s: String?): String =
    if (s?.lowercase()?.trim() in setOf("hecho", "done", "cerrado", "resuelto")) STATUS_HECHO else STATUS_PENDIENTE

fun PendienteDto.toLocal() = Pendiente(
    id = id,
    categoria = categoria.ifBlank { "Otros FENOGE" },
    title = title,
    detail = detail,
    priority = normPriority(priority),
    due = due?.takeIf { it.isNotBlank() },
    remindAt = remindAt?.takeIf { it.isNotBlank() },
    status = normStatus(status),
    fuente = fuente,
    remoteStatus = normStatus(status),
    remoteUpdatedAt = updatedAt,
)

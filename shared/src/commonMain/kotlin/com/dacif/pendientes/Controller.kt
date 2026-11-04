package com.dacif.pendientes

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlin.random.Random

data class Resultado(val ok: Boolean, val mensaje: String)

class PendientesController(
    val store: PendientesStore,
    private val scheduler: ReminderScheduler,
    private val secrets: SecretStore,
) {
    val estado: StateFlow<Estado> get() = store.state

    private val _sincronizando = MutableStateFlow(false)
    val sincronizando: StateFlow<Boolean> = _sincronizando.asStateFlow()

    private val _tieneClave = MutableStateFlow(runCatching { secrets.load() != null }.getOrDefault(false))
    val tieneClave: StateFlow<Boolean> = _tieneClave.asStateFlow()

    // ---------- Pendientes ----------

    fun alternar(id: String) {
        val e = store.update { e ->
            e.copy(pendientes = e.pendientes.map {
                if (it.id == id) it.copy(status = if (it.hecho) STATUS_PENDIENTE else STATUS_HECHO) else it
            })
        }
        e.pendientes.find { it.id == id }?.let { reprogramar(it, e.ajustes.horaRecordatorio) }
    }

    fun agregar(categoria: String, titulo: String, prioridad: String, vence: LocalDate?) {
        val t = titulo.trim().take(140)
        if (t.isEmpty()) return
        val p = Pendiente(
            id = "manual-${Clock.System.now().toEpochMilliseconds()}-${Random.nextInt(1000, 9999)}",
            categoria = categoria,
            title = t,
            priority = normPriority(prioridad),
            due = vence?.toString(),
            fuente = "Agregado manualmente",
            manual = true,
        )
        val e = store.update { it.copy(pendientes = it.pendientes + p) }
        reprogramar(p, e.ajustes.horaRecordatorio)
    }

    /** Solo se borran las tareas manuales; las de Claude volverían en la siguiente sincronización. */
    fun borrar(id: String) {
        store.update { e -> e.copy(pendientes = e.pendientes.filterNot { it.id == id && it.manual }) }
        scheduler.cancel(id)
    }

    // ---------- Ajustes ----------

    fun guardarUrl(url: String) {
        store.update { it.copy(ajustes = it.ajustes.copy(url = url.trim())) }
    }

    fun cambiarHora(hora: Int) {
        store.update { it.copy(ajustes = it.ajustes.copy(horaRecordatorio = hora.coerceIn(0, 23))) }
        reprogramarTodo()
    }

    fun guardarClave(pem: String): Resultado {
        val limpio = pem.trim()
        if (!isValidPrivateKey(limpio)) {
            return Resultado(false, "No es una clave privada válida (se espera privada.pem en formato PKCS#8).")
        }
        secrets.save(limpio)
        _tieneClave.value = true
        return Resultado(true, "Clave privada guardada.")
    }

    fun quitarClave() {
        secrets.clear()
        _tieneClave.value = false
    }

    // ---------- Sincronización e importación ----------

    suspend fun sincronizar(): Resultado {
        val url = store.state.value.ajustes.url
        if (url.isBlank()) return Resultado(false, "Configura primero el enlace de OneDrive en Ajustes.")
        if (_sincronizando.value) return Resultado(false, "Ya hay una sincronización en curso.")
        _sincronizando.value = true
        return try {
            val texto = withContext(Dispatchers.IO) { httpGetText(OneDriveLink.toDirectDownload(url)) }
            procesar(texto, exigirCifrado = true)
        } catch (t: Throwable) {
            fallo("No se pudo descargar el archivo: ${t.message ?: t::class.simpleName}")
        } finally {
            _sincronizando.value = false
        }
    }

    /** Importación manual: acepta el sobre cifrado o el JSON plano. */
    fun importarTexto(texto: String): Resultado = procesar(texto, exigirCifrado = false)

    private fun procesar(texto: String, exigirCifrado: Boolean): Resultado {
        val limpio = texto.trimStart('﻿').trim()
        val raiz = runCatching { AppJson.parseToJsonElement(limpio) }.getOrElse {
            return fallo(
                if (limpio.startsWith("<")) "Se recibió una página web en vez del archivo. Revisa que el enlace de OneDrive sea público y de descarga."
                else "El archivo no es JSON válido."
            )
        }
        val esSobre = raiz is JsonObject && "ct" in raiz && "ek" in raiz
        val plano = if (esSobre) {
            val pem = secrets.load() ?: return fallo("Falta la clave privada. Impórtala en Ajustes.")
            runCatching { decryptEnvelope(limpio, pem) }.getOrElse {
                return fallo("No se pudo descifrar: la clave no corresponde o el archivo fue alterado.")
            }
        } else {
            if (exigirCifrado) {
                return fallo("El archivo publicado no está cifrado. Cífralo con scripts/Protect-Pendientes.ps1 antes de subirlo.")
            }
            limpio
        }
        val export = runCatching { parseExport(plano) }.getOrElse {
            return fallo("Formato de pendientes inválido: ${it.message?.lineSequence()?.firstOrNull()?.take(160)}")
        }
        val antes = store.state.value.pendientes.map { it.id }.toSet()
        val nuevos = export.pendientes.count { it.id !in antes }
        store.update {
            it.copy(
                pendientes = Merger.merge(it.pendientes, export.pendientes),
                ajustes = it.ajustes.copy(ultimaSync = nowIso(), ultimoError = null, generadoEn = export.generadoEn),
            )
        }
        reprogramarTodo()
        return Resultado(true, "${export.pendientes.size} pendientes recibidos, $nuevos nuevos.")
    }

    private fun fallo(msg: String): Resultado {
        store.update { it.copy(ajustes = it.ajustes.copy(ultimoError = msg)) }
        return Resultado(false, msg)
    }

    // ---------- Recordatorios ----------

    fun probarNotificacion(): Resultado =
        if (scheduler.notifyNow("Prueba de Pendientes", "Así se verán los recordatorios.")) {
            Resultado(true, "Notificación enviada.")
        } else {
            Resultado(false, "No se pudo mostrar: revisa que las notificaciones estén permitidas para Pendientes.")
        }

    /** Programa una notificación por el mismo camino que los recordatorios reales. */
    fun probarRecordatorioEnUnMinuto(): Resultado {
        val en = Clock.System.now() + kotlin.time.Duration.parse("60s")
        scheduler.cancel(ID_PRUEBA)
        scheduler.schedule(ID_PRUEBA, "Prueba de recordatorio", "Programado hace un minuto.", listOf(en))
        return Resultado(true, "Recordatorio de prueba programado para ${en.fmtLocal()}. Puedes cerrar la app.")
    }

    fun reprogramarTodo() {
        val e = store.state.value
        e.pendientes.forEach { reprogramar(it, e.ajustes.horaRecordatorio) }
        programarResumen()
    }

    // ---------- Resumen diario (Android) ----------

    val soportaResumen: Boolean get() = scheduler.soportaResumen

    fun programarResumen() {
        if (!scheduler.soportaResumen) return
        val a = store.state.value.ajustes
        scheduler.scheduleDigest(if (a.resumenDiario) proximoResumen(Clock.System.now(), a.horaResumen) else null)
    }

    fun cambiarResumen(activo: Boolean) {
        store.update { it.copy(ajustes = it.ajustes.copy(resumenDiario = activo)) }
        programarResumen()
    }

    fun cambiarHoraResumen(hora: Int) {
        store.update { it.copy(ajustes = it.ajustes.copy(horaResumen = hora.coerceIn(0, 23))) }
        programarResumen()
    }

    fun resumenActual(): Resumen? = resumenDelDia(store.state.value.pendientes, today())

    fun probarResumen(): Resultado {
        val r = resumenActual() ?: Resumen("Pendientes de hoy", "Nada vencido ni urgente por ahora.", emptyList())
        return if (scheduler.showDigest(r)) Resultado(true, "Resumen enviado.")
        else Resultado(false, "No se pudo mostrar: revisa que las notificaciones estén permitidas para Pendientes.")
    }

    private fun reprogramar(p: Pendiente, hora: Int) {
        scheduler.cancel(p.id)
        val times = reminderTimes(p, hora, Clock.System.now())
        if (times.isNotEmpty()) scheduler.schedule(p.id, p.title, reminderBody(p), times)
    }
}

/** Acepta el formato completo {version, pendientes:[...]} o directamente una lista [...]. */
fun parseExport(json: String): ExportFile =
    when (val el = AppJson.parseToJsonElement(json)) {
        is JsonArray -> ExportFile(pendientes = AppJson.decodeFromJsonElement(ListSerializer(PendienteDto.serializer()), el))
        else -> AppJson.decodeFromJsonElement(ExportFile.serializer(), el)
    }

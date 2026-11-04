package com.dacif.pendientes.desktop

import com.dacif.pendientes.ReminderScheduler
import com.dacif.pendientes.SecretStore
import com.sun.jna.platform.win32.Crypt32Util
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Recordatorios en Windows: revisa cada 20 s y avisa con una notificación de la bandeja del sistema
 * de los recordatorios cuya hora llegó desde la revisión anterior. Solo funciona con la app abierta
 * (en la bandeja); al abrirla no se repiten los avisos que pasaron mientras estaba cerrada.
 */
class DesktopReminderScheduler(
    scope: CoroutineScope,
    private val notificar: (titulo: String, cuerpo: String) -> Unit,
) : ReminderScheduler {
    private data class Entrada(val titulo: String, val cuerpo: String, val momentos: List<Instant>)

    private val programados = ConcurrentHashMap<String, Entrada>()
    @Volatile private var ultimaRevision: Instant = Clock.System.now()

    init {
        scope.launch {
            while (isActive) {
                delay(20_000)
                revisar()
            }
        }
    }

    private fun revisar() {
        val ahora = Clock.System.now()
        val desde = ultimaRevision
        programados.values.forEach { e ->
            if (e.momentos.any { it > desde && it <= ahora }) notificar(e.titulo, e.cuerpo)
        }
        ultimaRevision = ahora
    }

    override fun schedule(id: String, title: String, body: String, times: List<Instant>) {
        programados[id] = Entrada(title, body, times)
    }

    override fun cancel(id: String) {
        programados.remove(id)
    }

    override fun notifyNow(title: String, body: String): Boolean {
        notificar(title, body)
        return true
    }
}

/** Guarda la clave privada cifrada con DPAPI (solo el usuario de Windows actual puede leerla). */
class DpapiSecretStore(private val file: File) : SecretStore {
    override fun save(privateKeyPem: String) {
        val protegido = Crypt32Util.cryptProtectData(privateKeyPem.toByteArray(Charsets.UTF_8))
        file.parentFile?.mkdirs()
        file.writeBytes(protegido)
    }

    override fun load(): String? {
        if (!file.isFile) return null
        return runCatching { Crypt32Util.cryptUnprotectData(file.readBytes()).toString(Charsets.UTF_8) }.getOrNull()
    }

    override fun clear() {
        file.delete()
    }
}

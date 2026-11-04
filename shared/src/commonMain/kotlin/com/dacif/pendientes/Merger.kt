package com.dacif.pendientes

/**
 * Fusiona lo que llega del JSON de Claude con lo guardado en el dispositivo.
 *
 * - id nuevo → se agrega.
 * - id existente → se actualizan título, detalle, fecha, prioridad, etc. con lo remoto.
 *   El estado (hecho/pendiente) local se respeta salvo que el JSON cambie el estado
 *   respecto a la última vez que se importó (es decir, Claude "cambió de opinión").
 *   Así, marcar algo como hecho en la app no se pierde aunque el siguiente JSON
 *   todavía lo traiga como pendiente.
 * - id local que ya no viene en el JSON → se conserva.
 * - tareas manuales → nunca se tocan.
 */
object Merger {
    fun merge(local: List<Pendiente>, remote: List<PendienteDto>): List<Pendiente> {
        val byId = LinkedHashMap<String, Pendiente>()
        local.forEach { byId[it.id] = it }
        for (r in remote.filter { it.id.isNotBlank() && it.title.isNotBlank() }.distinctBy { it.id }) {
            val incoming = r.toLocal()
            val existing = byId[r.id]
            if (existing == null) {
                byId[r.id] = incoming
                continue
            }
            if (existing.manual) continue
            val remoteChangedStatus = incoming.remoteStatus != existing.remoteStatus
            byId[r.id] = incoming.copy(
                status = if (remoteChangedStatus) incoming.status else existing.status,
            )
        }
        return byId.values.toList()
    }
}

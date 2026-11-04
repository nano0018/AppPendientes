package com.dacif.pendientes

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.serialization.Serializable

@Serializable
data class Ajustes(
    val url: String = "",
    val horaRecordatorio: Int = 8,
    val resumenDiario: Boolean = true,
    val horaResumen: Int = 8,
    val ultimaSync: String? = null,
    val ultimoError: String? = null,
    val generadoEn: String? = null,
)

@Serializable
data class Estado(
    val pendientes: List<Pendiente> = emptyList(),
    val ajustes: Ajustes = Ajustes(),
)

/** Estado de la app guardado como un JSON local en el dispositivo (pocos cientos de registros). */
class PendientesStore(private val path: String) {
    private val _state = MutableStateFlow(load())
    val state: StateFlow<Estado> = _state.asStateFlow()

    private fun load(): Estado {
        val text = readFileOrNull(path) ?: return Estado()
        return runCatching { AppJson.decodeFromString<Estado>(text) }.getOrElse {
            // No perder datos si el archivo está dañado: se guarda una copia aparte.
            writeFileAtomic("$path.corrupto") { text }
            Estado()
        }
    }

    fun update(f: (Estado) -> Estado): Estado {
        val nuevo = _state.updateAndGet(f)
        writeFileAtomic(path) { AppJson.encodeToString(Estado.serializer(), _state.value) }
        return nuevo
    }
}

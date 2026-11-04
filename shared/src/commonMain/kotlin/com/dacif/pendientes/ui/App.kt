@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.dacif.pendientes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dacif.pendientes.Atencion
import com.dacif.pendientes.Estado
import com.dacif.pendientes.Nivel
import com.dacif.pendientes.Pendiente
import com.dacif.pendientes.PendientesController
import com.dacif.pendientes.SUBTITULOS_CATEGORIA
import com.dacif.pendientes.atencionHoy
import com.dacif.pendientes.categoriasVisibles
import com.dacif.pendientes.fmt
import com.dacif.pendientes.fmtLocal
import com.dacif.pendientes.ordenarCategoria
import com.dacif.pendientes.parseDateOrNull
import com.dacif.pendientes.parseMomentOrNull
import com.dacif.pendientes.today
import kotlinx.coroutines.launch
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Pantalla principal, igual en Android y escritorio.
 * [elegirArchivo] abre el selector de archivos de la plataforma y entrega el texto del archivo elegido.
 */
@Composable
fun PendientesApp(controller: PendientesController, elegirArchivo: (onTexto: (String) -> Unit) -> Unit) {
    PendientesTheme {
        val estado by controller.estado.collectAsState()
        val sincronizando by controller.sincronizando.collectAsState()
        val tieneClave by controller.tieneClave.collectAsState()
        val snackbar = remember { SnackbarHostState() }
        val scope = rememberCoroutineScope()
        var tab by rememberSaveable { mutableIntStateOf(0) }
        val avisar: (String) -> Unit = { msg -> scope.launch { snackbar.showSnackbar(msg) } }
        val sincronizar: () -> Unit = { scope.launch { avisar(controller.sincronizar().mensaje) } }

        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            containerColor = MaterialTheme.colorScheme.background,
        ) { pad ->
            Column(Modifier.fillMaxSize().padding(pad)) {
                Encabezado(estado, sincronizando, sincronizar)
                PrimaryTabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.surface) {
                    Tab(tab == 0, { tab = 0 }, text = { Text("Pendientes") })
                    Tab(tab == 1, { tab = 1 }, text = { Text("Ajustes") })
                }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    val mod = Modifier.widthIn(max = 920.dp).fillMaxWidth()
                    when (tab) {
                        0 -> Lista(controller, estado, mod)
                        else -> AjustesPantalla(controller, estado, sincronizando, tieneClave, sincronizar, elegirArchivo, avisar, mod)
                    }
                }
            }
        }
    }
}

@Composable
private fun Encabezado(estado: Estado, sincronizando: Boolean, sincronizar: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "FENOGE · SUPERVISIÓN DE CONTRATOS",
                    fontFamily = FontFamily.Monospace, fontSize = 11.sp, letterSpacing = 0.8.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("Pendientes", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                val ult = parseMomentOrNull(estado.ajustes.ultimaSync)?.let { "Actualizado ${it.fmtLocal()}" } ?: "Sin sincronizar"
                Text(ult, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                estado.ajustes.ultimoError?.let {
                    Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                }
            }
            if (sincronizando) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            } else if (estado.ajustes.url.isNotBlank()) {
                TextButton(onClick = sincronizar) { Text("Sincronizar") }
            }
        }
    }
}

// ---------------------------------------------------------------- Lista

@Composable
private fun Lista(controller: PendientesController, estado: Estado, modifier: Modifier) {
    val hoy = today()
    val atencion = atencionHoy(estado.pendientes, hoy)
    LazyColumn(
        modifier = modifier.fillMaxHeight(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "titulo-atencion") { Seccion("Necesita tu atención hoy") }
        if (atencion.isEmpty()) {
            item(key = "atencion-vacia") {
                Vacio("Sin vencimientos próximos ni pendientes de prioridad alta. Revisa las listas por categoría.")
            }
        }
        items(atencion, key = { "a-" + it.pendiente.id }) { FilaAtencion(it) }

        categoriasVisibles(estado.pendientes).forEach { cat ->
            item(key = "h-$cat") {
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.Bottom) {
                    Text(cat, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    SUBTITULOS_CATEGORIA[cat]?.let {
                        Text(it, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            val lista = ordenarCategoria(estado.pendientes.filter { it.categoria == cat }, hoy)
            if (lista.isEmpty()) item(key = "e-$cat") { Vacio("Sin pendientes registrados todavía.") }
            items(lista, key = { "i-" + it.id }) { p ->
                FilaPendiente(p, onAlternar = { controller.alternar(p.id) }, onBorrar = { controller.borrar(p.id) })
            }
            item(key = "f-$cat") {
                FormularioAgregar(cat) { titulo, prioridad, vence -> controller.agregar(cat, titulo, prioridad, vence) }
            }
        }
    }
}

@Composable
private fun Seccion(texto: String) {
    Text(texto, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 2.dp))
}

@Composable
private fun Vacio(texto: String) {
    Text(texto, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp))
}

@Composable
private fun FilaAtencion(a: Atencion) {
    val s = LocalSemaforo.current
    val color = when (a.nivel) {
        Nivel.CRITICO -> s.critico
        Nivel.AVISO -> s.aviso
        Nivel.NORMAL -> s.normal
    }
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, shape)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape),
    ) {
        Box(Modifier.width(4.dp).height(56.dp).background(color, RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp)))
        Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Etiqueta(a.pendiente.categoria, MaterialTheme.colorScheme.onSurfaceVariant, Color.Transparent, borde = true)
            Column {
                Text(a.pendiente.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(
                    a.etiqueta, fontSize = 12.sp,
                    color = if (a.nivel == Nivel.NORMAL) MaterialTheme.colorScheme.onSurfaceVariant else color,
                )
            }
        }
    }
}

@Composable
private fun FilaPendiente(p: Pendiente, onAlternar: () -> Unit, onBorrar: () -> Unit) {
    val s = LocalSemaforo.current
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, shape)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .padding(end = 8.dp, top = 2.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Checkbox(checked = p.hecho, onCheckedChange = { onAlternar() })
        Column(Modifier.weight(1f).padding(top = 12.dp)) {
            val alfa = if (p.hecho) 0.55f else 1f
            Text(
                p.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                textDecoration = if (p.hecho) TextDecoration.LineThrough else null,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = alfa),
            )
            if (p.detail.isNotBlank()) {
                Text(p.detail, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alfa))
            }
            FlowRow(
                Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                when (p.priority) {
                    "alta" -> Etiqueta("alta", s.critico, s.criticoSuave)
                    "baja" -> Etiqueta("baja", s.normal, s.normalSuave)
                    else -> Etiqueta("media", s.aviso, s.avisoSuave)
                }
                parseDateOrNull(p.due)?.let {
                    Etiqueta(it.fmt(), MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surface, borde = true)
                }
                parseMomentOrNull(p.remindAt)?.let {
                    Etiqueta("aviso ${it.fmtLocal()}", MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surface, borde = true)
                }
                if (p.fuente.isNotBlank()) {
                    Etiqueta(p.fuente, MaterialTheme.colorScheme.onSurfaceVariant, Color.Transparent, borde = true)
                }
            }
        }
        if (p.manual) {
            TextButton(onClick = onBorrar, modifier = Modifier.padding(top = 4.dp)) { Text("Borrar", fontSize = 12.sp) }
        }
    }
}

@Composable
private fun Etiqueta(texto: String, color: Color, fondo: Color, borde: Boolean = false) {
    val shape = RoundedCornerShape(99.dp)
    var m = Modifier.background(fondo, shape)
    if (borde) m = m.border(1.dp, MaterialTheme.colorScheme.outline, shape)
    Text(
        texto,
        modifier = m.padding(horizontal = 8.dp, vertical = 2.dp),
        fontFamily = FontFamily.Monospace, fontSize = 10.5.sp, color = color, maxLines = 1,
    )
}

@Composable
private fun FormularioAgregar(categoria: String, onAgregar: (String, String, LocalDate?) -> Unit) {
    var titulo by remember { mutableStateOf("") }
    var prioridad by remember { mutableStateOf("media") }
    var vence by remember { mutableStateOf<LocalDate?>(null) }
    var mostrarFecha by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp)) {
        OutlinedTextField(
            value = titulo, onValueChange = { titulo = it.take(140) },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text("Nuevo pendiente para $categoria…") },
        )
        FlowRow(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            listOf("alta", "media", "baja").forEach { pr ->
                FilterChip(selected = prioridad == pr, onClick = { prioridad = pr }, label = { Text(pr.replaceFirstChar { it.uppercase() }) })
            }
            OutlinedButton(onClick = { mostrarFecha = true }) { Text(vence?.fmt() ?: "Fecha…") }
            Button(
                onClick = {
                    onAgregar(titulo, prioridad, vence)
                    titulo = ""; vence = null; prioridad = "media"
                },
                enabled = titulo.isNotBlank(),
            ) { Text("Agregar") }
        }
    }

    if (mostrarFecha) {
        val state = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { mostrarFecha = false },
            confirmButton = {
                TextButton(onClick = {
                    vence = state.selectedDateMillis?.let {
                        Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.UTC).date
                    }
                    mostrarFecha = false
                }) { Text("Aceptar") }
            },
            dismissButton = {
                TextButton(onClick = { vence = null; mostrarFecha = false }) { Text("Sin fecha") }
            },
        ) { DatePicker(state = state) }
    }
}

// ---------------------------------------------------------------- Ajustes

@Composable
private fun AjustesPantalla(
    controller: PendientesController,
    estado: Estado,
    sincronizando: Boolean,
    tieneClave: Boolean,
    sincronizar: () -> Unit,
    elegirArchivo: (onTexto: (String) -> Unit) -> Unit,
    avisar: (String) -> Unit,
    modifier: Modifier,
) {
    var url by remember(estado.ajustes.url) { mutableStateOf(estado.ajustes.url) }
    var pem by remember { mutableStateOf("") }

    Column(
        modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Seccion("Enlace de OneDrive")
        Text(
            "Pega el enlace público del archivo cifrado (pendientes.enc.json). Se guarda solo en este dispositivo.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("https://1drv.ms/…") })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { controller.guardarUrl(url); avisar("Enlace guardado.") }, enabled = url != estado.ajustes.url) { Text("Guardar") }
            OutlinedButton(onClick = sincronizar, enabled = !sincronizando && estado.ajustes.url.isNotBlank()) {
                Text(if (sincronizando) "Sincronizando…" else "Sincronizar ahora")
            }
        }
        Text(
            buildString {
                append("Última sincronización: ")
                append(parseMomentOrNull(estado.ajustes.ultimaSync)?.fmtLocal() ?: "nunca")
                parseMomentOrNull(estado.ajustes.generadoEn)?.let { append(" · archivo generado ${it.fmtLocal()}") }
            },
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Seccion("Clave privada")
        Text(
            if (tieneClave) "Configurada. Se guarda protegida por el sistema (Android Keystore / Windows DPAPI)."
            else "No configurada. Sin ella no se puede descifrar el archivo publicado.",
            fontSize = 13.sp,
            color = if (tieneClave) LocalSemaforo.current.bien else MaterialTheme.colorScheme.error,
        )
        OutlinedTextField(
            pem, { pem = it }, Modifier.fillMaxWidth(), minLines = 3, maxLines = 6,
            placeholder = { Text("-----BEGIN PRIVATE KEY-----\n…") },
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Button(onClick = {
                val r = controller.guardarClave(pem)
                if (r.ok) pem = ""
                avisar(r.mensaje)
            }, enabled = pem.isNotBlank()) { Text("Guardar clave") }
            OutlinedButton(onClick = { elegirArchivo { avisar(controller.guardarClave(it).mensaje) } }) { Text("Cargar privada.pem…") }
            if (tieneClave) TextButton(onClick = { controller.quitarClave(); avisar("Clave eliminada.") }) { Text("Quitar clave") }
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Seccion("Importar archivo")
        Text(
            "Alternativa al enlace: abre un pendientes.enc.json (cifrado) o un pendientes.json (sin cifrar) guardado en el dispositivo.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(onClick = { elegirArchivo { avisar(controller.importarTexto(it).mensaje) } }) { Text("Importar archivo…") }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Seccion("Recordatorios")
        Text(
            "Si un pendiente no trae hora de aviso (remindAt), se avisa el día anterior y el día del vencimiento a esta hora.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val hora = estado.ajustes.horaRecordatorio
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { controller.cambiarHora(hora - 1) }, enabled = hora > 0) { Text("−") }
            Text("${hora.toString().padStart(2, '0')}:00", fontFamily = FontFamily.Monospace, fontSize = 18.sp)
            OutlinedButton(onClick = { controller.cambiarHora(hora + 1) }, enabled = hora < 23) { Text("+") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedButton(onClick = { avisar(controller.probarNotificacion().mensaje) }) { Text("Probar notificación") }
            OutlinedButton(onClick = { avisar(controller.probarRecordatorioEnUnMinuto().mensaje) }) { Text("Probar en 1 minuto") }
        }

        if (controller.soportaResumen) {
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Seccion("Resumen diario")
            Text(
                "Una notificación cada mañana con lo vencido, lo de hoy, lo de esta semana y lo de prioridad alta. " +
                    "Si no hay nada urgente, no se envía.",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Switch(checked = estado.ajustes.resumenDiario, onCheckedChange = { controller.cambiarResumen(it) })
                Text(if (estado.ajustes.resumenDiario) "Activado" else "Desactivado")
            }
            val hr = estado.ajustes.horaResumen
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { controller.cambiarHoraResumen(hr - 1) }, enabled = estado.ajustes.resumenDiario && hr > 0) { Text("−") }
                Text("${hr.toString().padStart(2, '0')}:00", fontFamily = FontFamily.Monospace, fontSize = 18.sp)
                OutlinedButton(onClick = { controller.cambiarHoraResumen(hr + 1) }, enabled = estado.ajustes.resumenDiario && hr < 23) { Text("+") }
            }
            OutlinedButton(onClick = { avisar(controller.probarResumen().mensaje) }) { Text("Probar resumen") }
        }
        Spacer(Modifier.height(24.dp))
    }
}

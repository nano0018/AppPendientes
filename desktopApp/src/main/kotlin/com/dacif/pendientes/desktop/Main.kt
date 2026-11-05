package com.dacif.pendientes.desktop

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.TrayState
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dacif.pendientes.PendientesController
import com.dacif.pendientes.PendientesStore
import com.dacif.pendientes.ui.PendientesApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import kotlin.time.Duration.Companion.hours

private val dataDir = File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "Pendientes").apply { mkdirs() }

fun main() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val trayState = TrayState()
    val scheduler = DesktopReminderScheduler(scope) { titulo, cuerpo ->
        trayState.sendNotification(Notification(titulo, cuerpo, Notification.Type.Info))
    }
    val controller = PendientesController(
        store = PendientesStore(File(dataDir, "pendientes.json").path),
        scheduler = scheduler,
        secrets = DpapiSecretStore(File(dataDir, "clave.bin")),
    )
    controller.reprogramarTodo()

    // Sincroniza al abrir y cada 2 horas mientras la app esté en la bandeja.
    scope.launch {
        while (true) {
            if (controller.estado.value.ajustes.url.isNotBlank()) {
                val r = controller.sincronizar()
                if (!r.ok) trayState.sendNotification(Notification("Pendientes", r.mensaje, Notification.Type.Warning))
            }
            delay(2.hours)
        }
    }

    application {
        var visible by remember { mutableStateOf(true) }
        val windowState = rememberWindowState(width = 980.dp, height = 820.dp, position = WindowPosition.PlatformDefault)

        Tray(
            icon = IconoPendientes,
            state = trayState,
            tooltip = "Pendientes",
            onAction = { visible = true },
            menu = {
                Item("Abrir Pendientes", onClick = { visible = true })
                Item("Sincronizar ahora", onClick = {
                    scope.launch {
                        val r = controller.sincronizar()
                        trayState.sendNotification(Notification("Pendientes", r.mensaje))
                    }
                })
                Separator()
                Item("Salir", onClick = ::exitApplication)
            },
        )

        // Cerrar la ventana la destruye (no solo la oculta) para liberar Skia/Direct3D y el árbol de UI;
        // la app sigue en la bandeja para poder avisar. windowState vive fuera, así que conserva tamaño y posición.
        if (visible) {
            Window(
                onCloseRequest = {
                    visible = false
                    liberarMemoriaAlOcultar(scope)
                },
                title = "Pendientes",
                icon = IconoPendientes,
                state = windowState,
            ) {
                PendientesApp(controller) { onTexto ->
                    elegirArchivo(window)?.let { onTexto(it.readText(Charsets.UTF_8)) }
                }
            }
        }
    }
}

/**
 * Tras destruir la ventana, sus recursos nativos (Skia) se sueltan cuando el GC recoge los objetos Java
 * que los envuelven. Un GC completo hace que eso pase ya y, con SerialGC y MaxHeapFreeRatio, que el heap
 * sobrante se devuelva a Windows.
 */
private fun liberarMemoriaAlOcultar(scope: CoroutineScope) {
    scope.launch {
        delay(2_000) // deja que Compose termine de desmontar la ventana
        System.gc()
    }
}

private fun elegirArchivo(owner: Frame): File? {
    val dialog = FileDialog(owner, "Elegir archivo", FileDialog.LOAD).apply {
        setFilenameFilter { _, name -> name.endsWith(".json", true) || name.endsWith(".pem", true) }
        isVisible = true
    }
    val nombre = dialog.file ?: return null
    return File(dialog.directory, nombre)
}

/** Icono simple (una casilla marcada) dibujado en código, sin recursos binarios. */
private object IconoPendientes : Painter() {
    override val intrinsicSize = Size(32f, 32f)
    override fun DrawScope.onDraw() {
        val s = size.minDimension
        drawRoundRect(
            color = Color(0xFF2B5FA8),
            size = Size(s, s),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(s * 0.22f),
        )
        val w = s * 0.11f
        drawLine(Color.White, Offset(s * 0.25f, s * 0.52f), Offset(s * 0.43f, s * 0.70f), strokeWidth = w)
        drawLine(Color.White, Offset(s * 0.43f, s * 0.70f), Offset(s * 0.76f, s * 0.32f), strokeWidth = w)
        drawCircle(Color.White.copy(alpha = 0.25f), radius = s * 0.46f, style = Stroke(width = s * 0.03f))
    }
}

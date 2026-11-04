package com.dacif.pendientes.android

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.dacif.pendientes.ui.PendientesApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var alElegir: ((String) -> Unit)? = null

    private val selector = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val callback = alElegir
        alElegir = null
        if (uri == null || callback == null) return@registerForActivityResult
        lifecycleScope.launch {
            val texto = withContext(Dispatchers.IO) {
                contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            }
            texto?.let(callback)
        }
    }

    private val permisoNotificaciones = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        crearCanal(this)
        if (Build.VERSION.SDK_INT >= 33) permisoNotificaciones.launch(Manifest.permission.POST_NOTIFICATIONS)

        val c = controller
        c.reprogramarTodo()
        if (savedInstanceState == null && c.estado.value.ajustes.url.isNotBlank()) {
            lifecycleScope.launch { c.sincronizar() }
        }

        setContent {
            PendientesApp(c) { onTexto ->
                alElegir = onTexto
                // .json y .pem no tienen un MIME fiable en Android: se permite cualquier archivo.
                selector.launch(arrayOf("*/*"))
            }
        }
    }
}

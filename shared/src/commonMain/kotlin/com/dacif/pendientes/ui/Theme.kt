package com.dacif.pendientes.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Paleta tomada del panel "Pendientes FENOGE". */
@Immutable
data class Semaforo(
    val critico: Color, val criticoSuave: Color,
    val aviso: Color, val avisoSuave: Color,
    val normal: Color, val normalSuave: Color,
    val bien: Color,
)

private val SemaforoClaro = Semaforo(
    Color(0xFFB3402F), Color(0xFFF7E3DF),
    Color(0xFFAD7717), Color(0xFFF6EBD6),
    Color(0xFF2B5FA8), Color(0xFFE4ECF7),
    Color(0xFF2F7D52),
)
private val SemaforoOscuro = Semaforo(
    Color(0xFFE38A79), Color(0xFF3A2420),
    Color(0xFFE3B463), Color(0xFF3A2E14),
    Color(0xFF7FA8E0), Color(0xFF25324A),
    Color(0xFF79C79A),
)

val LocalSemaforo = staticCompositionLocalOf { SemaforoClaro }

private val Claro = lightColorScheme(
    primary = Color(0xFF2B5FA8), onPrimary = Color.White,
    primaryContainer = Color(0xFFE4ECF7), onPrimaryContainer = Color(0xFF1B2433),
    background = Color(0xFFEDF0F4), onBackground = Color(0xFF1B2433),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF1B2433),
    surfaceVariant = Color(0xFFF5F7FA), onSurfaceVariant = Color(0xFF5B6472),
    outline = Color(0xFFD7DEE6), outlineVariant = Color(0xFFD7DEE6),
    error = Color(0xFFB3402F),
)
private val Oscuro = darkColorScheme(
    primary = Color(0xFF7FA8E0), onPrimary = Color(0xFF12161D),
    primaryContainer = Color(0xFF25324A), onPrimaryContainer = Color(0xFFE7EAEF),
    background = Color(0xFF12161D), onBackground = Color(0xFFE7EAEF),
    surface = Color(0xFF1A202B), onSurface = Color(0xFFE7EAEF),
    surfaceVariant = Color(0xFF212836), onSurfaceVariant = Color(0xFF9AA4B4),
    outline = Color(0xFF2C3444), outlineVariant = Color(0xFF2C3444),
    error = Color(0xFFE38A79),
)

@Composable
fun PendientesTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    androidx.compose.runtime.CompositionLocalProvider(LocalSemaforo provides if (dark) SemaforoOscuro else SemaforoClaro) {
        MaterialTheme(colorScheme = if (dark) Oscuro else Claro, content = content)
    }
}

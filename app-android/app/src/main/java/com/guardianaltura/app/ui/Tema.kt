// Fuentes variables (Font con variationSettings): estable en la práctica desde API 26, pero marcada experimental.
@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.guardianaltura.app.ui

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.guardianaltura.app.R

/**
 * Identidad de KumandAI, la misma de la web de descargas (web-descargas/src/estilos/tokens.css):
 * negro #050606, dorado #B49B62 y blanco; títulos en Fraunces 700 y texto en Montserrat.
 * Los colores del triaje (verde / amarillo / rojo) NO salen de aquí: deben seguir siendo inconfundibles.
 */
object Kumand {
    val negro = Color(0xFF050606)
    val panel = Color(0xFF121615)
    val panel2 = Color(0xFF1B201F)
    val borde = Color(0xFF2A302E)
    val dorado = Color(0xFFB49B62)
    val frio = Color(0xFF718D9A)
    val naturaleza = Color(0xFF78806A)
    val texto = Color(0xFFE3E2DC)
    val texto2 = Color(0xFFAEB5B4)
    val blanco = Color.White
    /** Rojo legible sobre fondo negro (hora de regreso pasada, ascenso rápido). */
    val alerta = Color(0xFFF28B82)
}

val Montserrat = FontFamily(
    listOf(400, 500, 600, 700).map { w ->
        Font(R.font.montserrat, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
    },
)

/** Fraunces con las curvas suaves (SOFT 100) y tamaño óptico grande, como el título de la web. */
val Fraunces = FontFamily(
    Font(
        R.font.fraunces,
        FontWeight.Bold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(700),
            FontVariation.Setting("opsz", 72f),
            FontVariation.Setting("SOFT", 100f),
        ),
    ),
)

private val colores = darkColorScheme(
    primary = Kumand.dorado,
    onPrimary = Kumand.negro,
    primaryContainer = Color(0xFF3A3220),
    onPrimaryContainer = Color(0xFFEBDDB8),
    secondary = Kumand.frio,
    onSecondary = Kumand.negro,
    secondaryContainer = Color(0xFF233038),
    onSecondaryContainer = Color(0xFFD3E3EA),
    tertiary = Kumand.naturaleza,
    onTertiary = Kumand.negro,
    background = Kumand.negro,
    onBackground = Kumand.texto,
    surface = Kumand.panel,
    onSurface = Kumand.texto,
    surfaceVariant = Kumand.panel2,
    onSurfaceVariant = Kumand.texto2,
    surfaceContainerLowest = Kumand.negro,
    surfaceContainerLow = Kumand.panel,
    surfaceContainer = Kumand.panel,
    surfaceContainerHigh = Kumand.panel2,
    surfaceContainerHighest = Color(0xFF242A28),
    outline = Color(0xFF4A524F),
    outlineVariant = Kumand.borde,
    error = Kumand.alerta,
)

private val tipografia = Typography().let { t ->
    fun TextStyle.m() = copy(fontFamily = Montserrat)
    fun TextStyle.f() = copy(fontFamily = Fraunces, fontWeight = FontWeight.Bold)
    Typography(
        displayLarge = t.displayLarge.f(), displayMedium = t.displayMedium.f(), displaySmall = t.displaySmall.f(),
        headlineLarge = t.headlineLarge.f(), headlineMedium = t.headlineMedium.f(), headlineSmall = t.headlineSmall.f(),
        titleLarge = t.titleLarge.f(), titleMedium = t.titleMedium.m(), titleSmall = t.titleSmall.m(),
        bodyLarge = t.bodyLarge.m(), bodyMedium = t.bodyMedium.m(), bodySmall = t.bodySmall.m(),
        labelLarge = t.labelLarge.m().copy(fontWeight = FontWeight.SemiBold),
        labelMedium = t.labelMedium.m(), labelSmall = t.labelSmall.m(),
    )
}

@Composable
fun TemaKumandAI(contenido: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colores, typography = tipografia, content = contenido)
}


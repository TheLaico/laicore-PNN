package com.guardianaltura.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/*
 * Burbuja de cómic junto al frailejón: cada cierto tiempo KumandAI cuenta un dato curioso del parque.
 * Los datos son frases cortas sacadas de ../../conocimiento/documentos (no los genera el modelo: así no gasta
 * GPU ni puede inventar). Si cambias un documento, revisa que el dato siga diciendo lo mismo.
 */

val DATOS_CURIOSOS = listOf(
    "Los frailejones crecen muy despacio: uno alto puede tener muchísimos años.",
    "Las hojas peludas del frailejón son su abrigo contra el frío y el sol fuerte de la altura.",
    "El páramo guarda el agua de la lluvia y la niebla como una esponja y la suelta poco a poco.",
    "Una sola pisada fuera del sendero puede dejar huella en el páramo por años.",
    "De la Laguna del Otún nace el río que lleva agua a Pereira y Dosquebradas.",
    "El cóndor andino puede medir más de tres metros con las alas abiertas.",
    "El chivito de los nevados es un colibrí de pico corto que vive en lo más alto del páramo.",
    "Para aguantar el frío de la noche, muchos colibríes bajan su temperatura y «se apagan» hasta que sale el sol.",
    "Los bosques de árbol de papel (Polylepis) crecen más alto que casi cualquier otro bosque del mundo.",
    "Mi nombre viene de Kumanday, el nombre indígena del Nevado del Ruiz.",
    "El parque se creó en 1974 para proteger los nevados, los páramos y el agua que nace en ellos.",
    "Solo tres nevados del parque conservan glaciar: el Ruiz, Santa Isabel y el Tolima.",
    "Los musgos pueden guardar muchas veces su propio peso en agua.",
    "La turba es un suelo hecho de musgo viejo: guarda agua y mucho carbono.",
    "Hay murciélagos que toman néctar y polinizan flores de noche, como los colibríes de día.",
    "Los líquenes crecen muy despacio y solo viven donde el aire es limpio.",
    "En la altura el cuerpo pierde más agua al respirar: toma sorbos aunque no sientas sed.",
    "La palma de cera, el árbol nacional, crece en el bosque de niebla de la parte baja del parque.",
    "Los bosques de niebla también producen agua: la niebla se condensa en las plantas y gotea al suelo.",
    "Toca el nombre de un nevado y te lo muestro de cerca, con fotos reales.",
)

/** Espera antes del primer dato, cuánto se queda cada uno y cuánto descansa entre uno y otro. */
private const val PRIMER_DATO_MS = 9_000L
private const val DATO_VISIBLE_MS = 9_000L
private const val ENTRE_DATOS_MS = 22_000L

/** Hacia dónde sale el piquito de la burbuja (hacia la cara de la mascota). */
enum class Piquito { IZQUIERDA, ABAJO }

/**
 * Muestra un dato curioso cada cierto tiempo mientras [activo] (sin charla, ficha ni pantallas encima). Los datos
 * salen barajados y no se repiten hasta haber pasado por todos. Tocar la burbuja la cierra.
 */
@Composable
fun DatoCuriosoPeriodico(activo: Boolean, piquito: Piquito, modifier: Modifier = Modifier) {
    var dato by remember { mutableStateOf<String?>(null) }
    val mazo = remember { ArrayDeque<String>() }
    var primero by remember { mutableStateOf(true) }
    LaunchedEffect(activo) {
        if (!activo) {
            dato = null
            return@LaunchedEffect
        }
        delay(if (primero) PRIMER_DATO_MS else ENTRE_DATOS_MS / 2)
        primero = false
        while (true) {
            if (mazo.isEmpty()) mazo.addAll(DATOS_CURIOSOS.shuffled())
            dato = mazo.removeFirst()
            delay(DATO_VISIBLE_MS)
            dato = null
            delay(ENTRE_DATOS_MS)
        }
    }
    var ultimo by remember { mutableStateOf("") }
    dato?.let { ultimo = it }
    val origen = if (piquito == Piquito.IZQUIERDA) TransformOrigin(0f, 0.6f) else TransformOrigin(0.15f, 1f)
    AnimatedVisibility(
        visible = dato != null,
        modifier = modifier,
        enter = scaleIn(tween(320, easing = FastOutSlowInEasing), initialScale = 0.6f, transformOrigin = origen) +
            fadeIn(tween(200)),
        exit = scaleOut(tween(220), targetScale = 0.8f, transformOrigin = origen) + fadeOut(tween(200)),
    ) {
        BurbujaComic(ultimo, piquito, onTocar = { dato = null })
    }
}

/** Globo de cómic: papel con borde de tinta y un piquito que apunta a quien habla. */
@Composable
fun BurbujaComic(texto: String, piquito: Piquito, onTocar: () -> Unit, modifier: Modifier = Modifier) {
    val pico = 14.dp
    Box(
        modifier
            .semantics { contentDescription = "Dato curioso: $texto" }
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onTocar)
            .drawBehind {
                val p = pico.toPx()
                val izq = if (piquito == Piquito.IZQUIERDA) p else 0f
                val abajo = if (piquito == Piquito.ABAJO) p else 0f
                val r = 18.dp.toPx()
                val globo = Path().apply {
                    addRoundRect(RoundRect(izq, 0f, size.width, size.height - abajo, CornerRadius(r)))
                }
                val punta = Path().apply {
                    if (piquito == Piquito.IZQUIERDA) {
                        val y = size.height * 0.62f
                        moveTo(izq + 1f, y - p * 0.7f)
                        lineTo(0f, y + p * 0.6f)
                        lineTo(izq + 1f, y + p * 0.2f)
                    } else {
                        val x = size.width * 0.2f
                        moveTo(x - p * 0.6f, size.height - abajo - 1f)
                        lineTo(x - p * 0.9f, size.height)
                        lineTo(x + p * 0.4f, size.height - abajo - 1f)
                    }
                    close()
                }
                val forma = Path.combine(androidx.compose.ui.graphics.PathOperation.Union, globo, punta)
                // Sombra corrida, como en las viñetas.
                translate(3.dp.toPx(), 3.dp.toPx()) { drawPath(forma, TINTA.copy(alpha = 0.18f)) }
                drawPath(forma, PAPEL)
                drawPath(forma, TINTA, style = Stroke(2.dp.toPx()))
            }
            .padding(
                start = (if (piquito == Piquito.IZQUIERDA) pico else 0.dp) + 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = (if (piquito == Piquito.ABAJO) pico else 0.dp) + 12.dp,
            ),
    ) {
        Column {
            Text(
                "¿SABÍAS QUE…?",
                fontFamily = Montserrat,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                letterSpacing = 1.4.sp,
                color = SALVIA_OSCURA,
            )
            TextoQueSeEscribe(
                texto,
                animar = true,
                color = TINTA,
                fontSize = 15.sp,
                lineHeight = 21.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

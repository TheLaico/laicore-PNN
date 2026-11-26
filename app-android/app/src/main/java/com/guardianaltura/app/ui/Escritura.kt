package com.guardianaltura.app.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/*
 * Texto que se escribe solo, a ritmo parejo.
 *
 * El modelo entrega el texto a ráfagas (varias palabras de golpe y luego una pausa), y mostrarlo tal cual se ve
 * a saltos y da sensación de lentitud. Aquí el texto que llega se guarda y se va mostrando letra a letra con
 * una velocidad que sube si se acumula atraso, así nunca se queda muy detrás del modelo.
 *
 * - Lo que aún no se muestra se dibuja transparente: el texto ya ocupa su lugar y los renglones no saltan
 *   cuando una palabra no cabe y pasa a la línea siguiente.
 * - Las últimas letras aparecen con un desvanecido corto.
 * - Se actualiza unas 30 veces por segundo (no 120): basta para verse fluido y le deja la GPU al modelo.
 */

private const val PASO_MS = 33L
private const val LETRAS_POR_SEGUNDO = 55f
/** Cuántas letras de atraso se ponen al día por segundo, además del ritmo base. */
private const val PONERSE_AL_DIA = 2.2f
private const val DESVANECIDO = 8

@Composable
fun TextoQueSeEscribe(
    texto: String,
    /** false: se muestra completo de una vez (p. ej. al volver a abrir una charla vieja). */
    animar: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 16.sp,
    lineHeight: TextUnit = 24.sp,
    fontWeight: FontWeight = FontWeight.Medium,
    /** Avisa si ya se muestra todo el texto que ha llegado (true) o si va atrasado (false). */
    alDia: (Boolean) -> Unit = {},
) {
    val objetivo by rememberUpdatedState(texto)
    var mostrado by remember { mutableFloatStateOf(if (animar) 0f else texto.length.toFloat()) }
    LaunchedEffect(animar) {
        if (!animar) return@LaunchedEffect
        while (true) {
            delay(PASO_MS)
            val falta = objetivo.length - mostrado
            if (falta <= 0f) {
                mostrado = objetivo.length.toFloat()
                continue
            }
            val ritmo = LETRAS_POR_SEGUNDO + falta * PONERSE_AL_DIA
            mostrado = minOf(objetivo.length.toFloat(), mostrado + ritmo * PASO_MS / 1000f)
        }
    }
    val fin = mostrado.toInt().coerceAtMost(texto.length)
    val completo = fin == texto.length
    LaunchedEffect(completo) { alDia(completo) }
    val anotado = remember(texto, fin, color) {
        buildAnnotatedString {
            val desde = (fin - DESVANECIDO).coerceAtLeast(0)
            append(texto.substring(0, desde))
            for (i in desde until fin) {
                val a = (fin - i).toFloat() / (DESVANECIDO + 1)
                withStyle(SpanStyle(color = color.copy(alpha = color.alpha * (1f - a).coerceIn(0.15f, 1f)))) { append(texto[i]) }
            }
            if (fin < texto.length) withStyle(SpanStyle(color = Color.Transparent)) { append(texto.substring(fin)) }
        }
    }
    Text(anotado, color = color, fontSize = fontSize, fontWeight = fontWeight, lineHeight = lineHeight, modifier = modifier)
}

package com.guardianaltura.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guardianaltura.app.R
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Opacidad del logo al empezar: se ve, pero apagado. */
private const val OPACIDAD_INICIAL = 0.12f
/** Avance que se muestra mientras se cargan reglas, documentos y GPS (lo rápido). */
private const val AVANCE_PREVIO = 0.8f
/** Lo máximo que se espera al modelo: en la tablet tarda ~22 s y la app ya funciona sin él. */
private const val ESPERA_MAX_MODELO_MS = 2_500L

/**
 * Pantalla de carga de KumandAI: el nevado y el nombre empiezan opacos y se van encendiendo
 * a medida que la app carga. Cubre la pantalla principal y llama a [alTerminar] cuando acaba
 * de desvanecerse.
 *
 * [listo]: el intento de cargar el modelo terminó. Si tarda más de [ESPERA_MAX_MODELO_MS],
 * la pantalla se cierra igual y el modelo sigue cargando por detrás (la cabecera dice su estado).
 */
@Composable
fun PantallaCarga(listo: Boolean, alTerminar: () -> Unit) {
    val progreso = remember { Animatable(0f) }
    val salida = remember { Animatable(1f) }
    val listoActual = rememberUpdatedState(listo)

    LaunchedEffect(Unit) {
        progreso.animateTo(AVANCE_PREVIO, tween(1_800, easing = LinearOutSlowInEasing))
        withTimeoutOrNull(ESPERA_MAX_MODELO_MS) { snapshotFlow { listoActual.value }.first { it } }
        progreso.animateTo(1f, tween(500, easing = FastOutSlowInEasing))
        kotlinx.coroutines.delay(350)
        salida.animateTo(0f, tween(450, easing = FastOutSlowInEasing))
        alTerminar()
    }

    val p = progreso.value
    // El nombre va un poco detrás del nevado: primero se enciende la montaña y luego la palabra.
    val brilloLogo = OPACIDAD_INICIAL + (1f - OPACIDAD_INICIAL) * p
    val brilloNombre = OPACIDAD_INICIAL + (1f - OPACIDAD_INICIAL) * ((p - 0.15f) / 0.85f).coerceIn(0f, 1f)

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = salida.value }
            .background(Kumand.negro)
            // Bloquea los toques a la pantalla de abajo mientras carga.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .semantics { contentDescription = "KumandAI, cargando" },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.kumandai_emblema),
                contentDescription = null,
                modifier = Modifier
                    .width(300.dp)
                    .graphicsLayer {
                        alpha = brilloLogo
                        val escala = 0.94f + 0.06f * p
                        scaleX = escala
                        scaleY = escala
                    },
            )
            Text(
                buildAnnotatedString {
                    append("Kumand")
                    withStyle(SpanStyle(color = Kumand.blanco, fontWeight = FontWeight.Bold)) { append("AI") }
                },
                fontFamily = Montserrat,
                fontWeight = FontWeight.SemiBold,
                fontSize = 52.sp,
                letterSpacing = (-0.5).sp,
                color = Kumand.texto,
                modifier = Modifier.padding(top = 10.dp).graphicsLayer { alpha = brilloNombre },
            )
            Text(
                "GUÍA DE MONTAÑA · PNN LOS NEVADOS",
                fontFamily = Montserrat,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                letterSpacing = 1.8.sp,
                color = Kumand.dorado,
                modifier = Modifier.padding(top = 6.dp).graphicsLayer { alpha = brilloNombre },
            )
            Spacer(Modifier.height(40.dp))
            // Línea fina dorada que se llena con la carga.
            Box(
                Modifier
                    .width(140.dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(Kumand.borde),
            ) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(p).background(Kumand.dorado))
            }
        }
    }
}

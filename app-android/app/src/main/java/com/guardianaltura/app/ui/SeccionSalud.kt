package com.guardianaltura.app.ui

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.draw.shadow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.guardianaltura.app.triage.Nivel
import com.guardianaltura.app.triage.Resultado

/**
 * Salud en la altura, a pantalla completa sobre papel: la altitud en grande, un micrófono dorado como acción
 * principal, una barra para escribirlo y los síntomas como pastillas. Todo lo demás (simular la subida, poner la
 * altitud a mano) queda en toques discretos sobre la propia cifra.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SeccionSalud(vm: GuardianViewModel, onCerrar: () -> Unit) {
    BackHandler(onBack = onCerrar)
    IconosOscuros()

    // Dictado con el reconocedor del teléfono, pidiendo que funcione sin conexión.
    val dictado = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let {
            vm.texto = it
            vm.analizarTexto()
        }
    }
    val intentoDictado = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-CO")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "¿Qué sientes?")
        }
    }

    // Al llegar un resultado, volver arriba para verlo junto a la altitud.
    val desliz = rememberScrollState()
    // Lo que ya se evaluó: el botón flotante solo vuelve si cambian las marcas.
    var evaluados by remember { mutableStateOf<Set<String>?>(null) }
    val porEvaluar = vm.marcados.isNotEmpty() && vm.marcados != evaluados
    LaunchedEffect(vm.resultado) { if (vm.resultado != null) desliz.animateScrollTo(0) }

    Box(
        Modifier
            .fillMaxSize()
            .background(PAPEL)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .drawBehind { bordeParamo() },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .imePadding()
                // El contenido se desliza por dentro de la guirnalda, sin taparla.
                .padding(18.dp)
                .clip(RoundedCornerShape(6.dp))
                .verticalScroll(desliz)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BotonPapel("Volver", onClick = onCerrar) { Chevron() }
                Spacer(Modifier.weight(1f))
                BotonPapel(
                    if (vm.simulando) "Usar GPS real" else "Simular subida",
                    encendido = vm.simulando,
                    onClick = vm::alternarSimulacion,
                ) { Montana(if (vm.simulando) Kumand.negro else TINTA.copy(alpha = 0.7f)) }
            }

            Altitud(vm)

            AnimatedVisibility(
                visible = vm.resultado != null,
                enter = fadeIn(tween(250)) + expandVertically(tween(300)),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(200)),
            ) {
                vm.resultado?.let { r ->
                    TarjetaTriaje(r, vm.detalle, Modifier.padding(top = 22.dp)) { vm.hablar(r.partesVoz()) }
                }
            }

            Spacer(Modifier.height(30.dp))
            Text(
                "¿Cómo te sientes?",
                fontFamily = Fraunces,
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp,
                color = TINTA,
            )
            Spacer(Modifier.height(20.dp))
            Microfono(ocupado = vm.ocupado) { runCatching { dictado.launch(intentoDictado) } }
            Spacer(Modifier.height(24.dp))

            BarraPregunta(
                vm,
                onEnviar = vm::analizarTexto,
                claro = true,
                sugerencia = "O escríbelo aquí…",
                valor = vm.texto,
                onValor = { vm.texto = it },
                ocupado = vm.ocupado,
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
            )

            // El cuestionario sin modelo: cada síntoma es una pastilla que se marca con un toque.
            Spacer(Modifier.height(26.dp))
            Text(
                "o marca lo que sientes",
                fontSize = 12.sp,
                fontFamily = Montserrat,
                color = TINTA.copy(alpha = 0.5f),
            )
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.widthIn(max = 900.dp).fillMaxWidth(),
            ) {
                vm.motor.sintomas.forEach { s ->
                    Sintoma(s.nombre, marcado = s.id in vm.marcados) { vm.alternar(s.id) }
                }
            }
            // Espacio para que el botón flotante de evaluar no tape las últimas pastillas.
            Spacer(Modifier.height(if (porEvaluar) 72.dp else 8.dp))
        }

        // Evaluar flota abajo en cuanto hay algo marcado, para no tener que buscarlo.
        AnimatedVisibility(
            porEvaluar,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp),
        ) {
            Text(
                "Evaluar · ${vm.marcados.size}",
                fontSize = 15.sp,
                fontFamily = Montserrat,
                fontWeight = FontWeight.SemiBold,
                color = Kumand.negro,
                modifier = Modifier
                    .shadow(10.dp, RoundedCornerShape(50), ambientColor = Kumand.dorado, spotColor = Kumand.dorado)
                    .clip(RoundedCornerShape(50))
                    .background(Kumand.dorado)
                    .clickable { evaluados = vm.marcados; vm.analizarCuestionario() }
                    .padding(horizontal = 30.dp, vertical = 13.dp),
            )
        }
    }
}

/** La pantalla es clara: mientras está abierta, los iconos de la barra de estado van oscuros. */
@Composable
internal fun IconosOscuros() {
    val view = LocalView.current
    DisposableEffect(view) {
        val ventana = (view.context as? Activity)?.window
        val control = ventana?.let { WindowCompat.getInsetsController(it, view) }
        val antes = control?.isAppearanceLightStatusBars
        control?.isAppearanceLightStatusBars = true
        control?.isAppearanceLightNavigationBars = true
        onDispose {
            control?.isAppearanceLightStatusBars = antes ?: false
            control?.isAppearanceLightNavigationBars = false
        }
    }
}

/**
 * La altitud en grande y, debajo, el ritmo de ascenso en una línea. Tocar la cifra deja escribir la altitud a
 * mano (reemplaza al GPS); borrarla vuelve al GPS.
 */
@Composable
private fun Altitud(vm: GuardianViewModel) {
    var editando by remember { mutableStateOf(false) }
    val manual = vm.altitud.replace(',', '.').toDoubleOrNull()
    val metros = manual ?: vm.altitudGps
    val ritmo = vm.ritmo
    val rapido = ritmo != null && ritmo >= 500

    Column(Modifier.padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            if (manual != null) "ALTITUD · MANUAL" else "ALTITUD",
            fontSize = 11.sp,
            fontFamily = Montserrat,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.6.sp,
            color = Kumand.dorado,
        )
        if (editando) {
            val foco = remember { FocusRequester() }
            Row(verticalAlignment = Alignment.Bottom) {
                BasicTextField(
                    value = vm.altitud,
                    onValueChange = { t -> vm.altitud = t.filter { it.isDigit() }.take(4) },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = Fraunces,
                        fontWeight = FontWeight.Bold,
                        fontSize = 54.sp,
                        color = TINTA,
                    ),
                    cursorBrush = SolidColor(Kumand.dorado),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { editando = false }),
                    modifier = Modifier.width(IntrinsicSize.Min).widthIn(min = 60.dp).focusRequester(foco),
                )
                Text(" m", fontFamily = Fraunces, fontSize = 26.sp, color = TINTA.copy(alpha = 0.5f), modifier = Modifier.padding(bottom = 10.dp))
            }
            LaunchedEffect(Unit) { foco.requestFocus() }
        } else {
            Row(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { editando = true }
                    .semantics { contentDescription = "Cambiar la altitud a mano" }
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                if (metros != null) {
                    Text(
                        "%,d".format(metros.toInt()).replace(',', '.'),
                        fontFamily = Fraunces,
                        fontWeight = FontWeight.Bold,
                        fontSize = 54.sp,
                        color = TINTA,
                    )
                    Text(" m", fontFamily = Fraunces, fontSize = 26.sp, color = TINTA.copy(alpha = 0.5f), modifier = Modifier.padding(bottom = 10.dp))
                } else {
                    // Sin GPS todavía: en vez de una raya, decir qué pasa y que se puede escribir a mano.
                    Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Buscando señal…", fontFamily = Fraunces, fontWeight = FontWeight.Bold, fontSize = 30.sp, color = TINTA.copy(alpha = 0.6f))
                        Text("Toca aquí para escribir la altitud", fontSize = 12.sp, fontFamily = Montserrat, color = Kumand.dorado)
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            ritmo == null -> TINTA.copy(alpha = 0.25f)
                            rapido -> ROJO_SALUD
                            else -> SALVIA
                        },
                    ),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                when {
                    ritmo == null -> "Ritmo de subida en unos minutos"
                    ritmo >= 0 -> "Subiendo ${ritmo.toInt()} m/h" + if (rapido) " · rápido" else ""
                    else -> "Bajando ${(-ritmo).toInt()} m/h"
                },
                fontSize = 14.sp,
                fontFamily = Montserrat,
                fontWeight = if (rapido) FontWeight.SemiBold else FontWeight.Medium,
                color = if (rapido) ROJO_SALUD else TINTA.copy(alpha = 0.75f),
            )
        }
        Text(
            vm.estadoGps,
            fontSize = 11.sp,
            fontFamily = Montserrat,
            color = TINTA.copy(alpha = 0.4f),
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

private val ROJO_SALUD = Color(0xFFB3261E)

private fun Nivel.color(): Color = when (this) {
    Nivel.ROJO -> ROJO_SALUD
    Nivel.AMARILLO -> Color(0xFFC08A12)
    Nivel.VERDE -> SALVIA_OSCURA
    Nivel.SIN_DATOS -> Color(0xFF7A807E)
}

/** El resultado del triaje: una tarjeta blanca limpia con una franja del color del nivel. */
@Composable
private fun TarjetaTriaje(r: Resultado, detalle: String, modifier: Modifier = Modifier, onRepetir: () -> Unit) {
    val color = r.nivel.color()
    val forma = RoundedCornerShape(12.dp)
    Row(
        modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(forma)
            .background(Color.White)
            .border(1.dp, Color(0x1F17221E), forma),
    ) {
        Box(Modifier.width(5.dp).fillMaxHeight().background(color))
        Column(Modifier.weight(1f).padding(start = 18.dp, end = 12.dp, top = 16.dp, bottom = 18.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    r.titulo,
                    fontFamily = Fraunces,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    color = color,
                    lineHeight = 26.sp,
                    modifier = Modifier.weight(1f).padding(top = 4.dp),
                )
                BotonPapel("Repetir en voz alta", tamano = 36, onClick = onRepetir) { Parlante(TINTA.copy(alpha = 0.7f)) }
            }
            Spacer(Modifier.height(8.dp))
            Text(r.mensaje, fontSize = 15.sp, fontFamily = Montserrat, fontWeight = FontWeight.Medium, color = TINTA, lineHeight = 21.sp)
            if (r.acciones.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { r.acciones.forEach { Consejo(it) } }
            }
            Spacer(Modifier.height(12.dp))
            Text(r.aviso, fontSize = 12.sp, fontFamily = Montserrat, color = TINTA.copy(alpha = 0.55f), lineHeight = 17.sp)
            if (detalle.isNotEmpty()) {
                Text(detalle, fontSize = 11.sp, fontFamily = Montserrat, color = TINTA.copy(alpha = 0.35f), modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** Micrófono: un círculo dorado grande; mientras analiza, un anillo late alrededor. */
@Composable
private fun Microfono(ocupado: Boolean, onClick: () -> Unit) {
    val toque = remember { MutableInteractionSource() }
    val apretado by toque.collectIsPressedAsState()
    val escala by animateFloatAsState(if (apretado) 0.92f else 1f, tween(120), label = "escala")
    val latido = rememberInfiniteTransition(label = "latido")
    val onda by latido.animateFloat(0f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Restart), label = "onda")
    val fondo by animateColorAsState(if (ocupado) Kumand.dorado.copy(alpha = 0.55f) else Kumand.dorado, tween(200), label = "fondo")

    Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r0 = size.minDimension * 0.34f
            if (ocupado) {
                drawCircle(Kumand.dorado.copy(alpha = 0.45f * (1 - onda)), r0 + size.minDimension * 0.16f * onda, style = Stroke(2.dp.toPx()))
            } else {
                drawCircle(Kumand.dorado.copy(alpha = 0.35f), size.minDimension * 0.46f, style = Stroke(1.dp.toPx()))
            }
        }
        Box(
            Modifier
                .size(92.dp)
                .scale(escala)
                .clip(CircleShape)
                .background(fondo)
                .clickable(interactionSource = toque, indication = null, enabled = !ocupado, onClick = onClick)
                .semantics { contentDescription = if (ocupado) "Analizando" else "Dime qué sientes" },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(34.dp)) {
                val w = size.width
                val trazo = w * 0.08f
                val c = Kumand.negro
                // Cápsula, arco que la abraza y el pie.
                drawRoundRect(
                    c,
                    topLeft = Offset(w * 0.36f, w * 0.04f),
                    size = Size(w * 0.28f, w * 0.52f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.14f),
                )
                drawArc(
                    c, 0f, 180f, false,
                    topLeft = Offset(w * 0.22f, w * 0.2f),
                    size = Size(w * 0.56f, w * 0.52f),
                    style = Stroke(trazo, cap = StrokeCap.Round),
                )
                drawLine(c, Offset(w / 2, w * 0.72f), Offset(w / 2, w * 0.92f), trazo, StrokeCap.Round)
                drawLine(c, Offset(w * 0.34f, w * 0.93f), Offset(w * 0.66f, w * 0.93f), trazo, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun Sintoma(nombre: String, marcado: Boolean, onClick: () -> Unit) {
    val fondo by animateColorAsState(if (marcado) SALVIA_OSCURA else Color.Transparent, tween(160), label = "fondo")
    val tinta by animateColorAsState(if (marcado) Color.White else SALVIA_OSCURA, tween(160), label = "tinta")
    Text(
        nombre,
        fontSize = 13.sp,
        fontFamily = Montserrat,
        fontWeight = FontWeight.SemiBold,
        color = tinta,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(fondo)
            .border(1.dp, if (marcado) SALVIA_OSCURA else SALVIA.copy(alpha = 0.7f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** Botón redondo sobre papel: borde fino, y dorado cuando está encendido. */
@Composable
internal fun BotonPapel(
    descripcion: String,
    tamano: Int = 42,
    encendido: Boolean = false,
    onClick: () -> Unit,
    icono: @Composable () -> Unit,
) {
    val toque = remember { MutableInteractionSource() }
    val apretado by toque.collectIsPressedAsState()
    val escala by animateFloatAsState(if (apretado) 0.9f else 1f, tween(120), label = "escala")
    Box(
        Modifier
            .size(tamano.dp)
            .scale(escala)
            .clip(CircleShape)
            .background(if (encendido) Kumand.dorado else Color.White.copy(alpha = 0.7f))
            .border(1.dp, if (encendido) Kumand.dorado else Kumand.dorado.copy(alpha = 0.55f), CircleShape)
            .clickable(interactionSource = toque, indication = null, onClick = onClick)
            .semantics { contentDescription = descripcion },
        contentAlignment = Alignment.Center,
    ) { icono() }
}

@Composable
internal fun Chevron() {
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val t = w * 0.12f
        drawLine(TINTA, Offset(w * 0.64f, w * 0.14f), Offset(w * 0.3f, w * 0.5f), t, StrokeCap.Round)
        drawLine(TINTA, Offset(w * 0.3f, w * 0.5f), Offset(w * 0.64f, w * 0.86f), t, StrokeCap.Round)
    }
}

/** Montaña con una flecha que sube: simular el ascenso. */
@Composable
private fun Montana(color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val w = size.width
        val trazo = Stroke(w * 0.08f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawPath(
            Path().apply {
                moveTo(w * 0.06f, w * 0.88f)
                lineTo(w * 0.4f, w * 0.34f)
                lineTo(w * 0.58f, w * 0.6f)
                lineTo(w * 0.7f, w * 0.46f)
                lineTo(w * 0.94f, w * 0.88f)
                close()
            },
            color,
            style = trazo,
        )
        drawLine(color, Offset(w * 0.78f, w * 0.34f), Offset(w * 0.78f, w * 0.06f), trazo.width, StrokeCap.Round)
        drawLine(color, Offset(w * 0.68f, w * 0.16f), Offset(w * 0.78f, w * 0.06f), trazo.width, StrokeCap.Round)
        drawLine(color, Offset(w * 0.88f, w * 0.16f), Offset(w * 0.78f, w * 0.06f), trazo.width, StrokeCap.Round)
    }
}

@Composable
private fun Parlante(color: Color) {
    Canvas(Modifier.size(18.dp)) {
        val w = size.width
        val t = w * 0.09f
        drawPath(
            Path().apply {
                moveTo(w * 0.1f, w * 0.38f)
                lineTo(w * 0.28f, w * 0.38f)
                lineTo(w * 0.5f, w * 0.18f)
                lineTo(w * 0.5f, w * 0.82f)
                lineTo(w * 0.28f, w * 0.62f)
                lineTo(w * 0.1f, w * 0.62f)
                close()
            },
            color,
        )
        drawArc(color, -50f, 100f, false, Offset(w * 0.42f, w * 0.3f), Size(w * 0.4f, w * 0.4f), style = Stroke(t, cap = StrokeCap.Round))
        drawArc(color, -55f, 110f, false, Offset(w * 0.34f, w * 0.12f), Size(w * 0.76f, w * 0.76f), style = Stroke(t, cap = StrokeCap.Round))
    }
}

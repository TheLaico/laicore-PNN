package com.guardianaltura.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.Image
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guardianaltura.app.R
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.sin
import kotlin.math.PI
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.AnimatedVisibility
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.delay

/*
 * Pantalla de inicio: el páramo en 3D con el frailejón parado en la colina (EscenaParamo), el saludo y la
 * barra para preguntar. La imagen fondo_inicio.webp queda detrás solo mientras arranca la escena 3D.
 */

private val sombraTexto = Shadow(Color(0xAA000000), blurRadius = 12f)

/** Las funciones que se abren desde las tarjetas del inicio (cada una en su hoja). */
enum class Hoja { ESPECIES, SALUD, VISITA }

/** Tarjeta transparente con un ícono de línea y una etiqueta corta. */
@Composable
private fun Tarjeta(
    etiqueta: String,
    hoja: Hoja,
    onAbrir: (Hoja) -> Unit,
    modifier: Modifier,
    compacta: Boolean,
    icono: DrawScope.(Color) -> Unit,
) {
    val forma = RoundedCornerShape(20.dp)
    Column(
        modifier
            .height(if (compacta) 84.dp else 100.dp)
            .clip(forma)
            .background(Color(0x33101816))
            .border(1.dp, Color(0x4DFFFFFF), forma)
            .clickable { onAbrir(hoja) }
            .semantics { contentDescription = etiqueta },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Canvas(Modifier.size(if (compacta) 28.dp else 32.dp)) { icono(Kumand.blanco) }
        Text(
            etiqueta,
            fontFamily = Montserrat,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            color = Kumand.blanco,
            style = TextStyle(shadow = sombraTexto),
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

// Íconos de línea dibujados a mano (sin la librería de íconos), escalan con el tamaño del Canvas.

private fun DrawScope.trazo() = Stroke(width = size.minDimension * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun DrawScope.iconoCamara(c: Color) {
    val w = size.width
    val h = size.height
    val cuerpo = Path().apply {
        // Cuerpo con la joroba del visor arriba.
        moveTo(w * 0.12f, h * 0.30f)
        lineTo(w * 0.32f, h * 0.30f)
        lineTo(w * 0.40f, h * 0.18f)
        lineTo(w * 0.60f, h * 0.18f)
        lineTo(w * 0.68f, h * 0.30f)
        lineTo(w * 0.88f, h * 0.30f)
        quadraticTo(w * 0.94f, h * 0.30f, w * 0.94f, h * 0.36f)
        lineTo(w * 0.94f, h * 0.78f)
        quadraticTo(w * 0.94f, h * 0.84f, w * 0.88f, h * 0.84f)
        lineTo(w * 0.12f, h * 0.84f)
        quadraticTo(w * 0.06f, h * 0.84f, w * 0.06f, h * 0.78f)
        lineTo(w * 0.06f, h * 0.36f)
        quadraticTo(w * 0.06f, h * 0.30f, w * 0.12f, h * 0.30f)
        close()
    }
    drawPath(cuerpo, c, style = trazo())
    drawCircle(c, radius = w * 0.16f, center = Offset(w * 0.5f, h * 0.56f), style = trazo())
}

private fun DrawScope.iconoSalud(c: Color) {
    // Corazón con la línea del pulso.
    val w = size.width
    val h = size.height
    val corazon = Path().apply {
        moveTo(w * 0.5f, h * 0.88f)
        cubicTo(w * 0.10f, h * 0.62f, w * 0.02f, h * 0.36f, w * 0.18f, h * 0.20f)
        cubicTo(w * 0.32f, h * 0.07f, w * 0.46f, h * 0.16f, w * 0.5f, h * 0.27f)
        cubicTo(w * 0.54f, h * 0.16f, w * 0.68f, h * 0.07f, w * 0.82f, h * 0.20f)
        cubicTo(w * 0.98f, h * 0.36f, w * 0.90f, h * 0.62f, w * 0.5f, h * 0.88f)
        close()
    }
    drawPath(corazon, c, style = trazo())
    val pulso = Path().apply {
        moveTo(w * 0.20f, h * 0.48f)
        lineTo(w * 0.38f, h * 0.48f)
        lineTo(w * 0.45f, h * 0.36f)
        lineTo(w * 0.55f, h * 0.62f)
        lineTo(w * 0.62f, h * 0.48f)
        lineTo(w * 0.80f, h * 0.48f)
    }
    drawPath(pulso, c, style = Stroke(width = size.minDimension * 0.06f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.iconoQr(c: Color) {
    val w = size.width
    val lado = w * 0.32f
    val radio = CornerRadius(w * 0.05f)
    // Los 3 cuadros de las esquinas, con su punto adentro.
    listOf(Offset(w * 0.06f, w * 0.06f), Offset(w * 0.62f, w * 0.06f), Offset(w * 0.06f, w * 0.62f)).forEach { o ->
        drawRoundRect(c, o, Size(lado, lado), radio, style = trazo())
        drawRect(c, Offset(o.x + lado * 0.32f, o.y + lado * 0.32f), Size(lado * 0.36f, lado * 0.36f))
    }
    // Módulos sueltos abajo a la derecha.
    val m = w * 0.12f
    listOf(Offset(0.62f, 0.62f), Offset(0.82f, 0.62f), Offset(0.72f, 0.74f), Offset(0.62f, 0.84f), Offset(0.82f, 0.84f))
        .forEach { drawRect(c, Offset(w * it.x, w * it.y), Size(m, m)) }
}

@Composable
fun Inicio(
    vm: GuardianViewModel,
    alto: Dp,
    mostrarMascota: Boolean,
    onAbrir: (Hoja) -> Unit,
    modifier: Modifier = Modifier,
    /** Fotos o salud la tapan a pantalla completa: la escena 3D deja de dibujar. */
    tapado: Boolean = false,
) {
    // El frailejón saluda al aparecer y cada vez que lo tocan.
    var saludos by remember { mutableIntStateOf(0) }
    LaunchedEffect(mostrarMascota) {
        if (mostrarMascota) {
            delay(350)
            saludos++
        }
    }

    // La charla: al enviar, la barra se amplía en un panel blanco y el frailejón piensa. Piensa al menos
    // PENSAR_MIN_MS aunque la respuesta sea instantánea (preguntas frecuentes), para que se note.
    var charla by rememberSaveable { mutableStateOf(false) }
    var envios by remember { mutableIntStateOf(0) }
    var pensandoMin by remember { mutableStateOf(false) }
    LaunchedEffect(envios) {
        if (envios > 0) {
            pensandoMin = true
            delay(PENSAR_MIN_MS)
            pensandoMin = false
        }
    }
    val enviar = {
        if (!vm.preguntando && vm.pregunta.isNotBlank()) {
            vm.preguntar()
            vm.pregunta = ""
            envios++
            charla = true
        }
    }
    val cerrar = {
        charla = false
        vm.cerrarRespuesta()
    }
    BackHandler(enabled = charla) { cerrar() }

    // Ficha de un nevado: al tocar su nombre, la cámara se acerca y sube la ficha con fotos reales.
    var nevado by rememberSaveable { mutableStateOf<Int?>(null) }
    BackHandler(enabled = nevado != null) { nevado = null }

    BoxWithConstraints(modifier.fillMaxWidth().height(alto)) {
        val horizontal = maxWidth > maxHeight
        // En vertical la cámara sube suave para dejar al frailejón arriba del panel.
        val subir by animateFloatAsState(
            if (charla && !horizontal) 1f else 0f,
            tween(700, easing = FastOutSlowInEasing),
            label = "encuadre",
        )
        val encuadre = if (horizontal) Encuadre.HORIZONTAL else Encuadre.VERTICAL.hacia(Encuadre.VERTICAL_CHARLA, subir)

        Image(
            painter = painterResource(R.drawable.fondo_inicio),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (mostrarMascota) {
            EscenaParamo(
                encuadre = encuadre,
                aspecto = maxWidth / maxHeight,
                pensando = vm.preguntando || pensandoMin,
                tapada = tapado,
                saludos = saludos,
                onToque = { saludos++ },
                enfoque = nevado,
                // La cumbre queda al lado de la ficha: a la derecha en horizontal, arriba en vertical.
                cumbreEn = if (horizontal) Offset(0.74f, 0.42f) else Offset(0.5f, 0.24f),
                onNevado = { if (!charla) nevado = it },
                modifier = Modifier.fillMaxSize(),
            )
        }
        // Oscurece abajo para que se lea el texto y se funda con el resto de la app.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color(0x33000000),
                    0.12f to Color.Transparent,
                    if (horizontal) 0.75f to Color.Transparent else 0.55f to Color.Transparent,
                    if (horizontal) 0.92f to Color(0x99050606) else 0.78f to Color(0xB3050606),
                    1f to Kumand.negro,
                ),
            ),
        )

        BarraSuperior(Modifier.statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp))

        // Minimalista: una frase corta, la barra para preguntar y las 3 funciones en tarjetas
        // transparentes (en horizontal, a la derecha de la mascota).
        val abajo = if (horizontal) Alignment.BottomEnd else Alignment.BottomCenter
        AnimatedVisibility(
            visible = !charla && nevado == null,
            modifier = Modifier.align(abajo),
            enter = fadeIn(tween(300, delayMillis = 200)),
            exit = fadeOut(tween(150)),
        ) {
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 20.dp, end = 20.dp, bottom = if (horizontal) 24.dp else 40.dp)
                .then(if (horizontal) Modifier.width(maxWidth * 0.46f) else Modifier.fillMaxWidth()),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(if (horizontal) 10.dp else 14.dp),
        ) {
            // Alineado con el texto de la barra (mismo margen izquierdo que «Escribe tu pregunta…»).
            Text(
                "¡Qué bueno verte!",
                fontFamily = Fraunces,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = Kumand.blanco,
                style = TextStyle(shadow = sombraTexto),
                modifier = Modifier.padding(start = 20.dp),
            )
            BarraPregunta(vm, enviar, claro = false, Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Tarjeta("Identificar", Hoja.ESPECIES, onAbrir, Modifier.weight(1f), horizontal) { iconoCamara(it) }
                Tarjeta("Salud", Hoja.SALUD, onAbrir, Modifier.weight(1f), horizontal) { iconoSalud(it) }
                Tarjeta("Visita", Hoja.VISITA, onAbrir, Modifier.weight(1f), horizontal) { iconoQr(it) }
            }
        }
        }

        // El panel de la charla crece desde abajo (donde estaba la barra) hasta la mitad de la pantalla.
        // En horizontal va a la derecha de la mascota y usa casi todo el alto.
        AnimatedVisibility(
            visible = charla,
            modifier = Modifier.align(abajo),
            enter = expandVertically(tween(450, easing = FastOutSlowInEasing), expandFrom = Alignment.Bottom) +
                fadeIn(tween(250)),
            exit = shrinkVertically(tween(300), shrinkTowards = Alignment.Bottom) + fadeOut(tween(200)),
        ) {
            PanelCharla(
                vm = vm,
                pensando = pensandoMin,
                onEnviar = enviar,
                onCerrar = cerrar,
                onSintomas = {
                    vm.revisarSintomas()
                    onAbrir(Hoja.SALUD)
                },
                cerrarArriba = !horizontal,
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    // Espacio para la flecha que sobresale: a la izquierda en horizontal, arriba en vertical.
                    .padding(
                        start = if (horizontal) 22.dp else 12.dp,
                        end = 12.dp,
                        top = if (horizontal) 12.dp else 22.dp,
                        bottom = 12.dp,
                    )
                    .then(
                        if (horizontal) Modifier.width(maxWidth * 0.46f).height(maxHeight * 0.86f)
                        else Modifier.fillMaxWidth().height(maxHeight * 0.5f),
                    ),
            )
        }

        // Cada tanto KumandAI cuenta un dato curioso en una burbuja de cómic junto a su cara: en horizontal a la
        // derecha de la mascota (sobre el mar de nubes), en vertical arriba a la derecha de su cabeza.
        if (mostrarMascota) {
            DatoCuriosoPeriodico(
                activo = !charla && nevado == null && !tapado,
                piquito = if (horizontal) Piquito.IZQUIERDA else Piquito.ABAJO,
                modifier = if (horizontal) Modifier
                    .offset(x = maxWidth * 0.335f, y = maxHeight * 0.40f)
                    .width(maxWidth * 0.27f)
                else Modifier
                    .offset(x = maxWidth * 0.50f, y = maxHeight * 0.07f)
                    .width(maxWidth * 0.46f),
            )
        }

        // La ficha entra un poco después de que la cámara empieza a acercarse: a la izquierda en horizontal
        // (donde estaba la mascota), abajo en vertical.
        val fichaVisible = nevado?.let { FICHAS_NEVADOS.getOrNull(it) }
        var ultimaFicha by remember { mutableStateOf(fichaVisible) }
        if (fichaVisible != null) ultimaFicha = fichaVisible
        AnimatedVisibility(
            visible = fichaVisible != null,
            modifier = Modifier.align(if (horizontal) Alignment.CenterStart else Alignment.BottomCenter),
            enter = slideInVertically(tween(500, delayMillis = 350, easing = FastOutSlowInEasing)) { it / 3 } +
                fadeIn(tween(400, delayMillis = 350)),
            exit = slideOutVertically(tween(250)) { it / 4 } + fadeOut(tween(200)),
        ) {
            ultimaFicha?.let { info ->
                FichaNevado(
                    info = info,
                    onCerrar = { nevado = null },
                    onPreguntar = { q ->
                        nevado = null
                        vm.pregunta = q
                        enviar()
                    },
                    altoFoto = if (horizontal) 150.dp else 140.dp,
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp)
                        .then(
                            // Alto máximo (no fijo): la tarjeta se ajusta a su contenido y se apoya abajo o al centro.
                            if (horizontal) Modifier.width(maxWidth * 0.46f).heightIn(max = maxHeight * 0.9f)
                            else Modifier.fillMaxWidth().heightIn(max = maxHeight * 0.56f),
                        ),
                )
            }
        }
    }
}

@Composable
private fun BarraSuperior(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Image(
            painter = painterResource(R.drawable.kumandai_emblema),
            contentDescription = null,
            modifier = Modifier.width(40.dp),
        )
        Box(Modifier.padding(horizontal = 12.dp).width(1.dp).height(30.dp).background(Color(0x66FFFFFF)))
        Column {
            Text(
                buildAnnotatedString {
                    append("Kumand")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("AI") }
                },
                fontFamily = Montserrat,
                fontWeight = FontWeight.SemiBold,
                fontSize = 19.sp,
                color = Kumand.blanco,
                style = TextStyle(shadow = sombraTexto),
                modifier = Modifier.semantics { contentDescription = "KumandAI" },
            )
            Text(
                "PNN LOS NEVADOS",
                fontFamily = Montserrat,
                fontWeight = FontWeight.SemiBold,
                fontSize = 9.sp,
                letterSpacing = 1.4.sp,
                color = Kumand.blanco.copy(alpha = 0.85f),
                style = TextStyle(shadow = sombraTexto),
            )
        }
    }
}

/** Campo redondeado y delgado para preguntar, con el botón de enviar a la derecha. */
@Composable
internal fun BarraPregunta(
    vm: GuardianViewModel,
    onEnviar: () -> Unit,
    claro: Boolean,
    modifier: Modifier = Modifier,
    sugerencia: String = if (claro) "Pregunta otra cosa…" else "Escribe tu pregunta…",
    valor: String = vm.pregunta,
    onValor: (String) -> Unit = { vm.pregunta = it },
    ocupado: Boolean = vm.preguntando,
) {
    // Al enviar se esconde el teclado: deja ver la respuesta y la escena sin que la pantalla salte después.
    val teclado = LocalSoftwareKeyboardController.current
    val foco = LocalFocusManager.current
    val enviarYCerrarTeclado = {
        teclado?.hide()
        foco.clearFocus()
        onEnviar()
    }
    val puedeEnviar = !ocupado && valor.isNotBlank()
    val tinta = if (claro) TINTA else Kumand.blanco
    // Sobre el paisaje: píldora oscura semitransparente. Dentro del panel: un campo blanco limpio, de esquinas
    // suaves, con solo un borde fino.
    val forma = RoundedCornerShape(if (claro) 10.dp else 25.dp)
    Row(
        modifier
            .height(50.dp)
            .clip(forma)
            .background(if (claro) Color.White else Color(0x4D0B1211))
            .border(1.dp, if (claro) Color(0x2417221E) else Color(0x59FFFFFF), forma)
            .padding(start = if (claro) 16.dp else 20.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (valor.isEmpty()) {
                Text(
                    sugerencia,
                    color = tinta.copy(alpha = if (claro) 0.5f else 0.75f),
                    fontSize = 15.sp,
                    fontFamily = Montserrat,
                )
            }
            BasicTextField(
                value = valor,
                onValueChange = onValor,
                enabled = !ocupado,
                singleLine = true,
                textStyle = TextStyle(color = tinta, fontSize = 15.sp, fontFamily = Montserrat),
                cursorBrush = SolidColor(Kumand.dorado),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { enviarYCerrarTeclado() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        BotonEnviar(activo = puedeEnviar, pensando = ocupado, claro = claro, onClick = enviarYCerrarTeclado)
    }
}

/**
 * Botón circular de enviar: una flecha hacia arriba de trazo redondeado. Apagado es un círculo de vidrio con la
 * flecha tenue; con texto se enciende dorado (con transición suave); mientras el modelo piensa, gira un anillo.
 */
@Composable
private fun BotonEnviar(activo: Boolean, pensando: Boolean, claro: Boolean, onClick: () -> Unit) {
    val apagado = if (claro) Color(0x1422302B) else Color(0x26FFFFFF)
    val flechaApagada = if (claro) TINTA.copy(alpha = 0.45f) else Kumand.blanco.copy(alpha = 0.7f)
    val fondo by animateColorAsState(if (activo) Kumand.dorado else apagado, tween(180), label = "fondo")
    val flecha by animateColorAsState(if (activo) Kumand.negro else flechaApagada, tween(180), label = "flecha")
    Box(
        Modifier
            .size(38.dp)
            .clip(if (claro) RoundedCornerShape(8.dp) else CircleShape)
            .background(fondo)
            .clickable(enabled = activo, onClick = onClick)
            .semantics { contentDescription = "Enviar pregunta" },
        contentAlignment = Alignment.Center,
    ) {
        if (pensando) {
            Girando(Modifier.size(18.dp))
        } else {
            Canvas(Modifier.size(18.dp)) {
                val w = size.width
                val grosor = Stroke(width = w * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                drawLine(flecha, Offset(w / 2, w * 0.86f), Offset(w / 2, w * 0.16f), grosor.width, StrokeCap.Round)
                val punta = Path().apply {
                    moveTo(w * 0.18f, w * 0.46f)
                    lineTo(w / 2, w * 0.14f)
                    lineTo(w * 0.82f, w * 0.46f)
                }
                drawPath(punta, flecha, style = grosor)
            }
        }
    }
}

// ---------------------------------------------------------------- panel de la charla

private const val PENSAR_MIN_MS = 2_400L
internal val PAPEL = Color(0xFFFBF7EE)
internal val TINTA = Color(0xFF17221E)
internal val SALVIA = Color(0xFF8FA98A)
internal val SALVIA_OSCURA = Color(0xFF5E7D63)

/**
 * La pregunta en curso y su respuesta. Va aparte para que, mientras el modelo escribe, cada palabra nueva solo
 * vuelva a componer esto y no toda la charla.
 */
@Composable
private fun ColumnScope.RespuestaActual(vm: GuardianViewModel, pensando: Boolean, onSintomas: () -> Unit) {
    val r = vm.respuestaIA ?: return
    // Se escribe letra a letra solo si llegó ahora (no al volver a abrir la charla con la respuesta ya completa).
    val animar = remember(r.pregunta) { pensando || vm.preguntando }
    var alDia by remember(r.pregunta) { mutableStateOf(!animar) }
    // La pregunta, como burbuja a la derecha.
    BurbujaPregunta(r.pregunta)
    if (pensando || r.texto.isEmpty()) {
        Pensando()
    } else {
        TextoQueSeEscribe(r.texto, animar, TINTA, alDia = { alDia = it })
        // Fuentes y botones cuando el modelo terminó y el texto terminó de escribirse.
        if (!vm.preguntando && alDia) {
            if (r.fuentes.isNotEmpty()) Fuentes(r.fuentes, clave = r.pregunta)
            // «Escuchar» quitado por ahora (vm.hablar(r.texto) lo devuelve).
            if (r.sintomas) Pastilla("🩺 Revisar síntomas", onClick = onSintomas)
        }
    }
}

/**
 * Panel blanco de la charla: la pregunta (burbuja verde), la respuesta, las fuentes y las acciones, con la
 * barra para seguir preguntando abajo. Los bordes llevan una guirnalda de hojas de frailejón.
 * Mientras [pensando] (el mínimo de la animación) o el modelo aún no escribe, muestra «Pensando…».
 */
@Composable
private fun PanelCharla(
    vm: GuardianViewModel,
    pensando: Boolean,
    onEnviar: () -> Unit,
    onCerrar: () -> Unit,
    onSintomas: () -> Unit,
    modifier: Modifier = Modifier,
    cerrarArriba: Boolean = false,
) {
    val forma = RoundedCornerShape(14.dp)
    val scroll = rememberScrollState()
    // La charla baja sola hasta lo último cada vez que crece (pregunta nueva o palabras nuevas). Se sigue el
    // alto real ya medido (maxValue), no el texto: así baja en el mismo cuadro en que aparece la línea nueva.
    LaunchedEffect(scroll) { snapshotFlow { scroll.maxValue }.collect { scroll.scrollTo(it) } }

    // La flecha de cerrar sobresale de la card: en vertical, centrada en el borde de arriba; en horizontal,
    // del borde izquierdo a media altura.
    Box(modifier) {
    Column(
        Modifier
            .fillMaxSize()
            .shadow(18.dp, forma, ambientColor = Color(0x66000000), spotColor = Color(0x66000000))
            .clip(forma)
            .background(PAPEL)
            .drawBehind { bordeParamo() }
            .padding(start = 28.dp, end = 26.dp, top = 22.dp, bottom = 24.dp),
    ) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                // Desvanece el texto arriba y abajo al desplazarse, en vez de cortarlo en seco: dos franjas del
                // color del papel encima (sin capa fuera de pantalla, que en cada cuadro le quitaba GPU al modelo).
                // La capa propia hace que una palabra nueva solo redibuje la charla, no la sombra ni la guirnalda.
                .graphicsLayer()
                .drawWithContent {
                    drawContent()
                    val f = 16.dp.toPx()
                    drawRect(Brush.verticalGradient(listOf(PAPEL, PAPEL.copy(alpha = 0f)), startY = 0f, endY = f), size = Size(size.width, f))
                    drawRect(
                        Brush.verticalGradient(listOf(PAPEL.copy(alpha = 0f), PAPEL), startY = size.height - f, endY = size.height),
                        topLeft = Offset(0f, size.height - f),
                        size = Size(size.width, f),
                    )
                }
                .verticalScroll(scroll)
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (vm.anteriores.isNotEmpty() && !vm.preguntando) {
                Text(
                    "Nueva charla",
                    fontSize = 12.sp,
                    fontFamily = Montserrat,
                    fontWeight = FontWeight.SemiBold,
                    color = SALVIA_OSCURA,
                    modifier = Modifier
                        .align(Alignment.End)
                        .clip(RoundedCornerShape(50))
                        .border(1.dp, SALVIA.copy(alpha = 0.6f), RoundedCornerShape(50))
                        .clickable { vm.nuevaCharla() }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
            // Lo ya conversado, de lo más viejo a lo más nuevo (no se borra al preguntar otra cosa).
            vm.anteriores.forEachIndexed { i, a ->
                BurbujaPregunta(a.pregunta)
                Text(a.texto, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = TINTA, lineHeight = 24.sp)
                if (a.fuentes.isNotEmpty()) Fuentes(a.fuentes, clave = "$i ${a.pregunta}")
                Box(Modifier.padding(vertical = 2.dp).fillMaxWidth().height(1.dp).background(TINTA.copy(alpha = 0.08f)))
            }
            RespuestaActual(vm, pensando, onSintomas)
        }

        BarraPregunta(vm, onEnviar, claro = true, Modifier.fillMaxWidth())
    }
    Box(
        Modifier
            .then(
                if (cerrarArriba) Modifier.align(Alignment.TopCenter).offset(y = (-17).dp)
                else Modifier.align(Alignment.CenterStart).offset(x = (-17).dp),
            )
            .size(34.dp)
            .shadow(6.dp, CircleShape)
            .clip(CircleShape)
            .background(PAPEL)
            .border(1.dp, Kumand.dorado.copy(alpha = 0.6f), CircleShape)
            .clickable(onClick = onCerrar)
            .semantics { contentDescription = "Cerrar" },
        contentAlignment = Alignment.Center,
    ) {
        // Flechita de dos líneas que apunta hacia afuera (arriba o a la izquierda).
        Canvas(Modifier.size(12.dp).rotate(if (cerrarArriba) 90f else 0f)) {
            val g = size.width * 0.16f
            val punta = Offset(size.width * 0.3f, size.height / 2)
            drawLine(TINTA, Offset(size.width * 0.68f, size.height * 0.1f), punta, g, StrokeCap.Round)
            drawLine(TINTA, Offset(size.width * 0.68f, size.height * 0.9f), punta, g, StrokeCap.Round)
        }
    }
    }
}

/** La pregunta de la persona, como burbuja verde a la derecha. */
@Composable
private fun ColumnScope.BurbujaPregunta(texto: String) {
    Text(
        texto,
        color = Color.White,
        fontSize = 15.sp,
        fontFamily = Montserrat,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .align(Alignment.End)
            .widthIn(max = 280.dp)
            .clip(RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp))
            .background(SALVIA_OSCURA)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

/**
 * Fuentes plegadas: una línea discreta «Fuentes · n» con una flechita; al tocarla se despliega la lista,
 * una fuente por línea. Se pliega de nuevo con cada pregunta nueva ([clave]).
 */
@Composable
internal fun Fuentes(fuentes: List<String>, clave: String) {
    var abiertas by remember(clave) { mutableStateOf(false) }
    val giro by animateFloatAsState(if (abiertas) 180f else 0f, tween(200), label = "flechita")
    Column {
        Row(
            Modifier
                .clip(RoundedCornerShape(50))
                .clickable { abiertas = !abiertas }
                .padding(vertical = 4.dp, horizontal = 2.dp)
                .semantics { contentDescription = if (abiertas) "Ocultar fuentes" else "Ver fuentes" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                "Fuentes · ${fuentes.size}",
                fontSize = 12.sp,
                fontFamily = Montserrat,
                fontWeight = FontWeight.SemiBold,
                color = TINTA.copy(alpha = 0.55f),
            )
            Canvas(Modifier.size(9.dp).graphicsLayer { rotationZ = giro }) {
                val p = Path().apply {
                    moveTo(size.width * 0.1f, size.height * 0.32f)
                    lineTo(size.width * 0.5f, size.height * 0.72f)
                    lineTo(size.width * 0.9f, size.height * 0.32f)
                }
                drawPath(p, TINTA.copy(alpha = 0.55f), style = Stroke(size.width * 0.16f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        AnimatedVisibility(abiertas, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                fuentes.forEach { f ->
                    Row(verticalAlignment = Alignment.Top) {
                        Box(Modifier.padding(top = 6.dp, end = 8.dp).size(4.dp).clip(CircleShape).background(Kumand.dorado))
                        Text(f, fontSize = 12.sp, lineHeight = 17.sp, color = TINTA.copy(alpha = 0.6f))
                    }
                }
            }
        }
    }
}

@Composable
internal fun Pastilla(texto: String, onClick: () -> Unit) {
    Text(
        texto,
        fontSize = 13.sp,
        fontFamily = Montserrat,
        fontWeight = FontWeight.SemiBold,
        color = SALVIA_OSCURA,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .border(1.dp, SALVIA.copy(alpha = 0.7f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/**
 * «Pensando» con tres puntos que se encienden uno tras otro. Avanza a saltos de 1/12 de vuelta (unos 9 cuadros por
 * segundo) y no con una animación continua: a 120 cuadros por segundo le quitaba GPU al modelo mientras pensaba.
 */
@Composable
internal fun Pensando() {
    var paso by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(PENSANDO_VUELTA_MS / PENSANDO_PASOS)
            paso = (paso + 1) % PENSANDO_PASOS
        }
    }
    val fase = 3f * paso / PENSANDO_PASOS
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Text("Pensando", fontSize = 15.sp, fontFamily = Montserrat, color = TINTA.copy(alpha = 0.6f))
        repeat(3) { i ->
            val d = (fase - i).mod(3f)
            val brillo = if (d < 1f) 0.25f + 0.75f * sin(d * PI.toFloat()) else 0.25f
            Box(Modifier.padding(top = 4.dp).size(5.dp).clip(CircleShape).background(SALVIA_OSCURA.copy(alpha = brillo)))
        }
    }
}

/**
 * Arco que gira en el botón de enviar mientras el modelo responde. Reemplaza a CircularProgressIndicator: ese
 * anima a 120 cuadros por segundo y, sin capa propia, hacía redibujar toda la pantalla en cada cuadro (le quitaba
 * GPU al modelo y el texto salía a tirones). Este gira a saltos de 30° unas 10 veces por segundo, en su propia
 * capa: solo se redibuja el botón.
 */
@Composable
private fun Girando(modifier: Modifier = Modifier) {
    var paso by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(100)
            paso = (paso + 1) % 12
        }
    }
    Canvas(modifier.graphicsLayer { rotationZ = paso * 30f }) {
        val grosor = 2.dp.toPx()
        drawArc(
            Kumand.dorado,
            startAngle = 0f,
            sweepAngle = 270f,
            useCenter = false,
            topLeft = Offset(grosor / 2, grosor / 2),
            size = Size(size.width - grosor, size.height - grosor),
            style = Stroke(width = grosor, cap = StrokeCap.Round),
        )
    }
}

private const val PENSANDO_VUELTA_MS = 1_320L
private const val PENSANDO_PASOS = 12

/**
 * Borde decorativo del panel: una línea fina dorada por dentro y, entre ella y el borde, una guirnalda de
 * hojitas de frailejón alternadas sobre un tallo, con una roseta en cada esquina.
 */
internal fun DrawScope.bordeParamo() {
    val dp = density
    val banda = 8f * dp          // centro de la guirnalda, desde el borde
    val linea = 15f * dp         // línea dorada interior
    val esquina = 20f * dp       // donde terminan los tramos rectos (ahí va la roseta)
    val paso = 13f * dp
    val hoja = 6.5f * dp
    val tallo = SALVIA.copy(alpha = 0.45f)
    val w = size.width
    val h = size.height

    drawRoundRect(
        Kumand.dorado.copy(alpha = 0.45f),
        topLeft = Offset(linea, linea),
        size = Size(w - 2 * linea, h - 2 * linea),
        cornerRadius = CornerRadius(6f * dp),
        style = Stroke(width = 1f * dp),
    )

    // Cada tramo recto: desde, hasta y dirección (grados).
    val tramos = listOf(
        Triple(Offset(esquina + banda, banda), Offset(w - esquina - banda, banda), 0f),
        Triple(Offset(w - banda, esquina + banda), Offset(w - banda, h - esquina - banda), 90f),
        Triple(Offset(w - esquina - banda, h - banda), Offset(esquina + banda, h - banda), 180f),
        Triple(Offset(banda, h - esquina - banda), Offset(banda, esquina + banda), 270f),
    )
    for ((a, b, dir) in tramos) {
        drawLine(tallo, a, b, 0.8f * dp, StrokeCap.Round)
        val largo = (b - a).getDistance()
        val n = (largo / paso).toInt()
        val margen = (largo - n * paso) / 2
        for (i in 0..n) {
            val k = (margen + i * paso) / largo
            val p = Offset(a.x + (b.x - a.x) * k, a.y + (b.y - a.y) * k)
            if (i % 3 == 2) {
                drawCircle(Kumand.dorado.copy(alpha = 0.7f), 1.4f * dp, p)
            } else {
                // Hojas alternadas a cada lado del tallo, inclinadas hacia adelante.
                val lado = if (i % 3 == 0) -1f else 1f
                hojita(p, dir + lado * 32f, hoja, if (i % 2 == 0) SALVIA else SALVIA_OSCURA.copy(alpha = 0.8f))
            }
        }
    }
    // Rosetas de frailejón en las esquinas.
    val e = esquina * 0.62f
    listOf(Offset(e, e), Offset(w - e, e), Offset(w - e, h - e), Offset(e, h - e)).forEach { c ->
        repeat(7) { j ->
            hojita(c, j * 360f / 7 + 10f, 6f * dp, if (j % 2 == 0) SALVIA else SALVIA_OSCURA.copy(alpha = 0.85f))
        }
        drawCircle(Kumand.dorado, 1.8f * dp, c)
    }
}

/** Una hoja en forma de almendra que nace en [base] y apunta a [angulo] grados. */
internal fun DrawScope.hojita(base: Offset, angulo: Float, largo: Float, color: Color) {
    rotate(angulo, pivot = base) {
        val p = Path().apply {
            moveTo(base.x, base.y)
            quadraticTo(base.x + largo * 0.5f, base.y - largo * 0.36f, base.x + largo, base.y)
            quadraticTo(base.x + largo * 0.5f, base.y + largo * 0.36f, base.x, base.y)
            close()
        }
        drawPath(p, color)
    }
}

package com.guardianaltura.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.guardianaltura.app.species.girar
import com.guardianaltura.app.species.leerDeGaleria
import com.guardianaltura.app.species.reducir
import kotlinx.coroutines.launch

/*
 * Sección de fotos (flora y fauna): la cámara a pantalla completa y solo tres botones sin texto —galería,
 * disparador y girar cámara— más la flechita «‹» para volver. Al tomar o elegir una foto, la foto se queda
 * quieta con un barrido de luz mientras se identifica y luego sube una card blanca con la especie.
 */

@Composable
fun SeccionFotos(vm: GuardianViewModel, onCerrar: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val alcance = rememberCoroutineScope()

    var permiso by remember {
        mutableStateOf(context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permiso = it }
    LaunchedEffect(Unit) { if (!permiso) pedirPermiso.launch(Manifest.permission.CAMERA) }
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { leerDeGaleria(context, it) }?.let(vm::identificar)
    }

    var trasera by remember { mutableStateOf(true) }
    var tomando by remember { mutableStateOf(false) }
    val controlador = remember {
        LifecycleCameraController(context).apply {
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            setEnabledUseCases(CameraController.IMAGE_CAPTURE)
            imageCaptureMode = ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
        }
    }
    DisposableEffect(lifecycleOwner, permiso) {
        if (permiso) controlador.bindToLifecycle(lifecycleOwner)
        onDispose { controlador.unbind() }
    }
    val destello = remember { Animatable(0f) }

    val viendoFoto = vm.foto != null
    val volver = {
        if (viendoFoto) {
            if (!vm.identificando) vm.cerrarFoto()
        } else {
            onCerrar()
        }
    }
    BackHandler { volver() }

    fun disparar() {
        if (tomando || !permiso) return
        tomando = true
        alcance.launch {
            destello.snapTo(0.85f)
            destello.animateTo(0f, tween(320))
        }
        controlador.takePicture(
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(imagen: ImageProxy) {
                    val bmp = imagen.use { reducir(girar(it.toBitmap(), it.imageInfo.rotationDegrees)) }
                    tomando = false
                    vm.identificar(bmp)
                }

                override fun onError(e: ImageCaptureException) {
                    tomando = false
                }
            },
        )
    }

    fun girarCamara() {
        val otra = if (trasera) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        if (runCatching { controlador.hasCamera(otra) }.getOrDefault(false)) {
            controlador.cameraSelector = otra
            trasera = !trasera
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (permiso) {
            // La vista previa sigue viva debajo de la foto: al volver, la cámara ya está lista.
            // Pellizcar hace zoom y tocar enfoca (lo trae PreviewView).
            AndroidView(
                factory = {
                    PreviewView(it).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        controller = controlador
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // Sin permiso: un visor vacío con el marco, la galería sigue funcionando.
            Canvas(Modifier.align(Alignment.Center).size(72.dp).alpha(0.35f)) { iconoCamaraTachada() }
        }

        vm.foto?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = "Foto",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (vm.identificando) Barrido()

        // Arriba y abajo un poco de sombra para que los botones blancos se vean sobre cualquier foto.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color(0x66000000), 0.16f to Color.Transparent,
                    0.72f to Color.Transparent, 1f to Color(0x8C000000),
                ),
            ),
        )
        Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = destello.value)))

        BotonCristal("Volver", Modifier.align(Alignment.TopStart).statusBarsPadding().padding(16.dp), onClick = volver) {
            Canvas(Modifier.size(14.dp)) {
                val g = size.width * 0.15f
                val punta = Offset(size.width * 0.3f, size.height / 2)
                drawLine(Color.White, Offset(size.width * 0.68f, size.height * 0.1f), punta, g, StrokeCap.Round)
                drawLine(Color.White, Offset(size.width * 0.68f, size.height * 0.9f), punta, g, StrokeCap.Round)
            }
        }

        // Controles de la cámara: galería · disparador · girar.
        AnimatedVisibility(
            visible = !viendoFoto,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(150)),
        ) {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 36.dp, end = 36.dp, bottom = 36.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BotonCristal("Elegir de la galería", tamano = 54, onClick = {
                    galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Canvas(Modifier.size(24.dp)) { iconoGaleria(Color.White) } }

                Disparador(activo = permiso && !tomando, onClick = ::disparar)

                val giro by animateFloatAsState(if (trasera) 0f else 180f, tween(350, easing = FastOutSlowInEasing), label = "giro")
                BotonCristal("Girar la cámara", tamano = 54, onClick = ::girarCamara, activo = permiso) {
                    Canvas(Modifier.size(24.dp).graphicsLayer { rotationZ = giro }) { iconoGirar(Color.White) }
                }
            }
        }

        // El resultado sube desde abajo cuando hay algo que decir.
        val hayResultado = viendoFoto && !vm.identificando && (vm.identificacion != null || vm.detalleFoto.isNotEmpty())
        AnimatedVisibility(
            visible = hayResultado,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(380, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(250)),
            exit = slideOutVertically(tween(250)) { it / 2 } + fadeOut(tween(200)),
        ) {
            CardEspecie(vm, Modifier.navigationBarsPadding().imePadding().padding(12.dp))
        }
    }
}

/** Botón redondo de vidrio oscuro con borde fino y un ícono blanco. */
@Composable
private fun BotonCristal(
    descripcion: String,
    modifier: Modifier = Modifier,
    tamano: Int = 42,
    activo: Boolean = true,
    onClick: () -> Unit,
    icono: @Composable () -> Unit,
) {
    val toque = remember { MutableInteractionSource() }
    val apretado by toque.collectIsPressedAsState()
    val escala by animateFloatAsState(if (apretado) 0.9f else 1f, tween(120), label = "escala")
    Box(
        modifier
            .size(tamano.dp)
            .scale(escala)
            .alpha(if (activo) 1f else 0.4f)
            .clip(CircleShape)
            .background(Color(0x40000000))
            .border(1.dp, Color(0x66FFFFFF), CircleShape)
            .clickable(interactionSource = toque, indication = null, enabled = activo, onClick = onClick)
            .semantics { contentDescription = descripcion },
        contentAlignment = Alignment.Center,
    ) { icono() }
}

/** Disparador clásico: aro blanco con un círculo blanco adentro que se encoge al apretar. */
@Composable
private fun Disparador(activo: Boolean, onClick: () -> Unit) {
    val toque = remember { MutableInteractionSource() }
    val apretado by toque.collectIsPressedAsState()
    val interior by animateFloatAsState(if (apretado) 0.78f else 1f, tween(120), label = "interior")
    Box(
        Modifier
            .size(80.dp)
            .alpha(if (activo) 1f else 0.45f)
            .clickable(interactionSource = toque, indication = null, enabled = activo, onClick = onClick)
            .semantics { contentDescription = "Tomar foto" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            drawCircle(Color.White, r - 2.dp.toPx(), style = Stroke(4.dp.toPx()))
            drawCircle(Color.White, (r - 9.dp.toPx()) * interior)
        }
    }
}

/** Mientras se identifica: una franja de luz suave que recorre la foto de arriba abajo. */
@Composable
private fun BoxScope.Barrido() {
    val t = rememberInfiniteTransition(label = "barrido")
    val y by t.animateFloat(
        -0.2f, 1.2f,
        infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart),
        label = "y",
    )
    Canvas(Modifier.matchParentSize()) {
        val alto = size.height * 0.22f
        val centro = size.height * y
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent,
                0.5f to Color(0x55FFF3C4),
                1f to Color.Transparent,
                startY = centro - alto / 2,
                endY = centro + alto / 2,
            ),
            topLeft = Offset(0f, centro - alto / 2),
            size = Size(size.width, alto),
        )
        drawLine(Color(0x99FFF3C4), Offset(0f, centro), Offset(size.width, centro), 1.5.dp.toPx())
    }
}

/**
 * La especie identificada, en el mismo papel con guirnalda que la charla. Abajo, una barra para preguntar
 * sobre la foto: la respuesta usa el análisis de la foto como contexto (vm.preguntarSobreFoto).
 */
@Composable
private fun CardEspecie(vm: GuardianViewModel, modifier: Modifier = Modifier) {
    val forma = RoundedCornerShape(14.dp)
    val r = vm.identificacion
    val resp = vm.respuestaIA
    val scroll = rememberScrollState()
    // Al preguntar y mientras llega la respuesta, la card baja sola hasta ella.
    LaunchedEffect(resp?.pregunta, resp?.texto) { if (resp != null) scroll.animateScrollTo(scroll.maxValue) }

    Column(
        modifier
            .fillMaxWidth()
            .heightIn(max = 540.dp)
            .shadow(18.dp, forma)
            .clip(forma)
            .background(PAPEL)
            .drawBehind { bordeParamo() }
            .padding(start = 28.dp, end = 26.dp, top = 26.dp, bottom = 22.dp),
    ) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val e = r?.especie
            when {
                r == null -> Text(vm.detalleFoto, fontSize = 15.sp, color = TINTA)
                r.fueraDelCatalogo -> {
                    Text(r.titulo(), fontFamily = Fraunces, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = TINTA)
                    r.cientificoModelo?.let {
                        Text(it, fontStyle = FontStyle.Italic, fontSize = 14.sp, color = TINTA.copy(alpha = 0.65f))
                    }
                    r.veo?.let {
                        Text(it.replaceFirstChar { c -> c.uppercase() }, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TINTA, lineHeight = 22.sp)
                    }
                    Text(
                        "No está en mi lista revisada del parque: tómalo como una pista y confírmalo con un guardaparques.",
                        fontSize = 13.sp, color = TINTA.copy(alpha = 0.7f), lineHeight = 19.sp,
                    )
                    vm.identificador.catalogo.consejos_generales.take(2).forEach { Consejo(it) }
                }
                e == null -> {
                    Text(r.titulo(), fontFamily = Fraunces, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = TINTA)
                    Text(
                        "No es una de las especies que conozco, o no se ve bien. Pregúntale a un guardaparques.",
                        fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TINTA, lineHeight = 22.sp,
                    )
                    vm.identificador.catalogo.consejos_generales.take(2).forEach { Consejo(it) }
                }
                else -> {
                    Text(r.titulo(), fontFamily = Fraunces, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = TINTA)
                    Text("${e.cientifico} · ${e.grupo}", fontStyle = FontStyle.Italic, fontSize = 14.sp, color = TINTA.copy(alpha = 0.65f))
                    Text(
                        e.estado,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SALVIA_OSCURA,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .border(1.dp, SALVIA.copy(alpha = 0.7f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                    Text(e.dato, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TINTA, lineHeight = 22.sp)
                    e.consejos.take(3).forEach { Consejo(it) }
                    r.alternativa?.let {
                        Text("O quizá: ${it.nombre}", fontSize = 13.sp, color = TINTA.copy(alpha = 0.6f))
                    }
                }
            }

            // La conversación sobre la foto.
            if (resp != null) {
                Box(Modifier.padding(vertical = 6.dp).fillMaxWidth().height(1.dp).background(TINTA.copy(alpha = 0.1f)))
                Text(
                    resp.pregunta,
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
                if (resp.texto.isEmpty()) {
                    Pensando()
                } else {
                    val animar = remember(resp.pregunta) { vm.preguntando }
                    var alDia by remember(resp.pregunta) { mutableStateOf(!animar) }
                    TextoQueSeEscribe(resp.texto, animar, TINTA, fontSize = 15.sp, lineHeight = 22.sp, alDia = { alDia = it })
                    if (!vm.preguntando && alDia && resp.fuentes.isNotEmpty()) Fuentes(resp.fuentes, clave = resp.pregunta)
                }
            }
        }

        if (r != null) {
            BarraPregunta(
                vm,
                onEnviar = {
                    if (!vm.preguntando && vm.pregunta.isNotBlank()) {
                        vm.preguntarSobreFoto()
                        vm.pregunta = ""
                    }
                },
                claro = true,
                modifier = Modifier.padding(top = 14.dp).fillMaxWidth(),
                sugerencia = if (r.especie != null) "Pregunta sobre esta especie…" else "Pregunta sobre la foto…",
            )
        }
    }
}

@Composable
internal fun Consejo(texto: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 8.dp, end = 10.dp).size(5.dp).clip(CircleShape).background(Kumand.dorado))
        Text(texto, fontSize = 14.sp, color = TINTA.copy(alpha = 0.8f), lineHeight = 20.sp)
    }
}

// ---------------------------------------------------------------- íconos de línea

private fun DrawScope.trazoBlanco() = Stroke(width = size.minDimension * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)

/** Galería: un cuadro con una montaña y un sol. */
private fun DrawScope.iconoGaleria(c: Color) {
    val w = size.width
    val h = size.height
    drawRoundRect(c, Offset(w * 0.08f, h * 0.14f), Size(w * 0.84f, h * 0.72f), CornerRadius(w * 0.14f), style = trazoBlanco())
    val montes = Path().apply {
        moveTo(w * 0.16f, h * 0.76f)
        lineTo(w * 0.40f, h * 0.46f)
        lineTo(w * 0.56f, h * 0.64f)
        lineTo(w * 0.66f, h * 0.54f)
        lineTo(w * 0.84f, h * 0.76f)
    }
    drawPath(montes, c, style = trazoBlanco())
    drawCircle(c, w * 0.07f, Offset(w * 0.68f, h * 0.34f))
}

/** Girar cámara: dos flechas curvas que dan la vuelta. */
private fun DrawScope.iconoGirar(c: Color) {
    val w = size.width
    val r = w * 0.34f
    val centro = Offset(w / 2, w / 2)
    val tl = Offset(centro.x - r, centro.y - r)
    val caja = Size(r * 2, r * 2)
    drawArc(c, 200f, 130f, false, tl, caja, style = trazoBlanco())
    drawArc(c, 20f, 130f, false, tl, caja, style = trazoBlanco())
    // Puntas de flecha al final de cada arco (330° y 150°), apuntando en el sentido del giro.
    for (fin in listOf(330f, 150f)) {
        val a = Math.toRadians(fin.toDouble())
        val p = Offset(centro.x + r * kotlin.math.cos(a).toFloat(), centro.y + r * kotlin.math.sin(a).toFloat())
        val tangente = Offset(-kotlin.math.sin(a).toFloat(), kotlin.math.cos(a).toFloat())   // sentido horario
        val normal = Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat())
        val l = w * 0.16f
        val atras = p - tangente * l
        drawLine(c, p, atras + normal * (l * 0.7f), size.minDimension * 0.085f, StrokeCap.Round)
        drawLine(c, p, atras - normal * (l * 0.7f), size.minDimension * 0.085f, StrokeCap.Round)
    }
}

/** Sin permiso de cámara: el contorno de una cámara cruzado por una línea. */
private fun DrawScope.iconoCamaraTachada() {
    val w = size.width
    val h = size.height
    drawRoundRect(Color.White, Offset(w * 0.08f, h * 0.28f), Size(w * 0.84f, h * 0.56f), CornerRadius(w * 0.1f), style = trazoBlanco())
    drawCircle(Color.White, w * 0.15f, Offset(w * 0.5f, h * 0.56f), style = trazoBlanco())
    drawLine(Color.White, Offset(w * 0.12f, h * 0.12f), Offset(w * 0.88f, h * 0.92f), size.minDimension * 0.085f, StrokeCap.Round)
}

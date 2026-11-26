package com.guardianaltura.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import dev.romainguy.kotlin.math.Float3
import dev.romainguy.kotlin.math.Quaternion
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import kotlin.math.pow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import android.view.Choreographer
import com.google.android.filament.ColorGrading
import com.google.android.filament.LightManager
import com.google.android.filament.ToneMapper
import com.google.android.filament.View
import io.github.sceneview.Scene
import io.github.sceneview.SceneView
import io.github.sceneview.math.Position
import io.github.sceneview.node.LightNode
import io.github.sceneview.node.ModelNode
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberEnvironment
import io.github.sceneview.rememberEnvironmentLoader
import io.github.sceneview.rememberModelLoader
import io.github.sceneview.rememberNode
import io.github.sceneview.rememberNodes
import io.github.sceneview.rememberOnGestureListener
import io.github.sceneview.rememberView
import kotlinx.coroutines.delay
import kotlin.random.Random
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/*
 * Espacio 3D de la pantalla de inicio: el páramo (cielo, nevado, mar de nubes y una colina) y el frailejón
 * parado en la cima, con luz y sombra reales. Los dos GLB salen de ../../frailejon-3d:
 *   exports/paramo.glb     ← blender/paramo_escena.py (lo lejano sin luz, con la bruma ya pintada)
 *   exports/frailejon.glb  ← la mascota con rig y animaciones (1,18 m, origen en los pies)
 * Las luces y el encuadre son los mismos que usa paramo_escena.py para sus previews: si cambias algo
 * aquí, cámbialo allá también.
 */

private const val PAISAJE = "modelos/paramo.glb"
private const val MASCOTA = "modelos/frailejon.glb"
private const val ALTO_MASCOTA_M = 1.18f

/** Nevado del Ruiz (en metros, ejes glTF: x derecha, z hacia la cámara): orienta la cámara. */
private const val VOLCAN_X = 14f
private const val VOLCAN_DIST = 260f

/**
 * Cumbre de un nevado, en ejes glTF (la imprime paramo_escena.py al exportar). [apagado]: perdió su glaciar y va
 * solo como referencia (etiqueta de una línea, más tenue y pequeña).
 */
private class Nevado(
    val antes: String,
    val nombre: String,
    val x: Float,
    val y: Float,
    val z: Float,
    val apagado: Boolean = false,
)

/**
 * Los 5 nevados del parque alrededor de la mascota: los 3 con glaciar que se visitan (ver
 * conocimiento/documentos/senderos-sectores-y-rutas.md) y los paramillos del Cisne y del Quindío, que lo perdieron.
 */
private val NEVADOS = listOf(
    Nevado("NEVADO DEL", "Ruiz", x = 14.1f, y = 52.0f, z = -259.6f),
    Nevado("NEVADO DE", "Santa Isabel", x = 107.5f, y = 30.0f, z = -280.1f),
    Nevado("NEVADO DEL", "Tolima", x = 318.8f, y = 50.0f, z = -85.4f),
    Nevado("", "Cisne", x = -71.8f, y = 18.0f, z = -197.3f, apagado = true),
    Nevado("", "Quindío", x = 163.5f, y = 18.0f, z = -147.2f, apagado = true),
)

/**
 * Cuánto se puede girar la cámara con el dedo alrededor de la mascota (grados, + = hacia la derecha): del Cisne al
 * Tolima. Igual que ORBITA_MIN/MAX en paramo_escena.py (allá se cuida que el pasto no tape los pies en todo el giro).
 */
private const val ORBITA_MIN = -40f
private const val ORBITA_MAX = 72f
/** Cuánto se puede acercar (menos de 1) o alejar (más de 1) la cámara con el pellizco. */
private const val LEJANIA_MIN = 0.8f
private const val LEJANIA_MAX = 3f
/** Grados que gira la cámara al arrastrar el dedo todo el ancho de la pantalla. */
private const val GRADOS_POR_ANCHO = 75f

/** tan(fov vertical / 2) con la lente de 28 mm de SceneView (sensor de 24 mm de alto). */
private const val TAN_FOV_V = 12f / 28f

/**
 * Luz de ambiente con exposición 1. 0,78 equivale a la que trae SceneView por defecto (30 000 con la exposición
 * «sunny 16»); un poco menos para que la luz del sol siga marcando la forma.
 */
private const val INTENSIDAD_AMBIENTE = 0.7f

/** Duración de la animación Greeting (frailejon-3d/exports/metrics.json). */
private const val SALUDO_MS = 2_500L
private const val PARPADEO_MS = 500L
private const val PENSAR_MS = 3_000L   // duración de Thinking (metrics.json)

/**
 * Dónde queda la mascota en la pantalla, en fracciones del cuadro (0 = izquierda/arriba, 1 = derecha/abajo).
 * [altoMascota] es cuánto del alto ocupa; [volcanX] dónde se ve el nevado.
 */
data class Encuadre(val altoMascota: Float, val piesX: Float, val piesY: Float, val volcanX: Float) {
    companion object {
        // En vertical el Ruiz asoma a la izquierda y Santa Isabel a la derecha; los demás, girando con el dedo.
        // La mascota es la protagonista: ~25 % más grande que en la primera versión (0,36 y 0,56).
        val VERTICAL = Encuadre(altoMascota = 0.45f, piesX = 0.50f, piesY = 0.57f, volcanX = 0.12f)
        // En horizontal la mascota va a la izquierda y los nevados se ven a su derecha.
        val HORIZONTAL = Encuadre(altoMascota = 0.68f, piesX = 0.23f, piesY = 0.90f, volcanX = 0.36f)
        // En vertical con el panel de la charla abierto (ocupa la mitad de abajo): la mascota sube y se achica.
        val VERTICAL_CHARLA = Encuadre(altoMascota = 0.29f, piesX = 0.50f, piesY = 0.46f, volcanX = 0.12f)
    }

    /** Mezcla con [otro] (t = 0 es este, 1 es [otro]): sirve para mover la cámara suave entre encuadres. */
    fun hacia(otro: Encuadre, t: Float) = Encuadre(
        altoMascota + (otro.altoMascota - altoMascota) * t,
        piesX + (otro.piesX - piesX) * t,
        piesY + (otro.piesY - piesY) * t,
        volcanX + (otro.volcanX - volcanX) * t,
    )
}

private class Camara(
    val x: Float,
    val y: Float,
    val z: Float,
    val giro: Float,
    val tanH: Float,
    val tanV: Float = TAN_FOV_V,
    /** Cuánto mira hacia arriba (radianes); solo al acercarse a un nevado. */
    val cabeceo: Float = 0f,
) {
    /** Lente equivalente en mm (sensor de 24 mm de alto, como SceneView). */
    val lente get() = 12f / tanV
    val giroGrados get() = -Math.toDegrees(giro.toDouble()).toFloat()   // en Filament, + gira a la izquierda
}

/**
 * Coloca la cámara (mirando en horizontal) para que la mascota y el nevado caigan donde pide [e].
 * Misma cuenta que previsualizar() en paramo_escena.py.
 */
private fun encuadrar(e: Encuadre, aspecto: Float, lejania: Float = 1f): Camara {
    // Alejarse: la mascota se achica en el mismo lugar y la lente se abre un poco, para ver más paisaje.
    val tanV = TAN_FOV_V * lejania.coerceAtLeast(1f).pow(0.35f)
    val visibleAlto = ALTO_MASCOTA_M / (e.altoMascota / lejania)
    val distancia = visibleAlto / (2 * tanV)
    val tanH = tanV * aspecto
    val anguloVolcan = atan2(VOLCAN_X, VOLCAN_DIST)
    val giro = anguloVolcan - atan((e.volcanX - 0.5f) * 2 * tanH)        // + = mirar a la derecha
    val anguloMascota = giro + atan((e.piesX - 0.5f) * 2 * tanH)
    return Camara(
        x = -distancia * tan(anguloMascota),
        y = (e.piesY - 0.5f) * visibleAlto,
        z = distancia,
        giro = giro,
        tanH = tanH,
        tanV = tanV,
    )
}

/**
 * La misma cámara girada [grados] alrededor de la mascota (el eje vertical que pasa por sus pies, el origen):
 * la mascota queda en el mismo lugar de la pantalla y el paisaje de fondo pasa detrás.
 */
private fun Camara.orbitar(grados: Float): Camara {
    if (grados == 0f) return this
    val o = Math.toRadians(grados.toDouble()).toFloat()
    return Camara(
        x = x * cos(o) - z * sin(o),
        y = y,
        z = x * sin(o) + z * cos(o),
        giro = giro + o,
        tanH = tanH,
        tanV = tanV,
    )
}

/**
 * Teleobjetivo hacia la cumbre del nevado [n] desde donde está la cámara [c]: la cumbre cae en ([fx], [fy]) de la
 * pantalla (al lado de la ficha) y se ven unos [ALTO_VISTO_NEVADO_M] metros de montaña. [t] va de 0 (la cámara de
 * siempre) a 1 (el acercamiento completo). La cámara no se mueve: solo gira y cierra la lente, así nunca atraviesa
 * nubes ni laderas.
 */
private fun Camara.acercarA(n: Nevado, t: Float, fx: Float, fy: Float, aspecto: Float): Camara {
    if (t <= 0f) return this
    val dx = n.x - x
    val dz = n.z - z
    val d = kotlin.math.hypot(dx, dz)
    val tanVFin = ALTO_VISTO_NEVADO_M / (2 * d)
    val tanHFin = tanVFin * aspecto
    val giroFin = atan2(dx, -dz) - atan((fx - 0.5f) * 2 * tanHFin)
    val cabeceoFin = atan2(n.y - y, d) - atan((0.5f - fy) * 2 * tanVFin)
    // Giro por el camino corto.
    var dg = giroFin - giro
    while (dg > Math.PI) dg -= (2 * Math.PI).toFloat()
    while (dg < -Math.PI) dg += (2 * Math.PI).toFloat()
    // La lente se cierra en escala logarítmica: el acercamiento se siente parejo de principio a fin.
    val tv = tanV * (tanVFin / tanV).pow(t)
    return Camara(x, y, z, giro + dg * t, tv * aspecto, tv, cabeceo + (cabeceoFin - cabeceo) * t)
}

/** Metros de montaña que se ven de alto con el acercamiento completo. */
private const val ALTO_VISTO_NEVADO_M = 150f
private const val ACERCAR_MS = 1_300

/** Dónde se ve un punto (ejes glTF) en la pantalla, en fracciones del cuadro; null si queda detrás. */
private fun proyectar(c: Camara, x: Float, y: Float, z: Float): Pair<Float, Float>? {
    val rx = x - c.x
    val ry = y - c.y
    val rz = z - c.z
    // La cámara mira hacia −Z girada [giro] a la derecha.
    val profundidad = rx * sin(c.giro) - rz * cos(c.giro)
    if (profundidad <= 0f) return null
    val lateral = rx * cos(c.giro) + rz * sin(c.giro)
    return Pair(0.5f + lateral / (profundidad * 2 * c.tanH), 0.5f - ry / (profundidad * 2 * c.tanV))
}

/** Luz direccional; la dirección es hacia dónde viaja la luz (ejes glTF). */
private fun luz(
    engine: com.google.android.filament.Engine,
    direccion: FloatArray,
    color: FloatArray,
    intensidad: Float,
    sombra: Boolean,
) = LightNode(engine, LightManager.Type.DIRECTIONAL) {
    color(color[0], color[1], color[2])
    // Con exposición 1, los lux equivalen a la «Strength» del sol de Blender.
    intensity(intensidad)
    direction(direccion[0], direccion[1], direccion[2])
    castShadows(sombra)
    if (sombra) {
        shadowOptions(LightManager.ShadowOptions().apply {
            mapSize = 2048
            shadowCascades = 1
            shadowFar = 14f      // solo cerca: la sombra cae sobre la cima de la colina
            stable = true
            normalBias = 1.2f
            // Sombra de contacto: asienta los pies en el pasto, donde el mapa de sombras no alcanza.
            screenSpaceContactShadows = EFECTOS.contacto
            stepCount = 12
            maxShadowDistance = 0.25f
        })
    }
}

/**
 * El páramo en 3D con la mascota IA. Ocupa todo el [modifier]; [encuadre] decide dónde se para.
 *
 * - En reposo repite `Idle`; saluda (`Greeting`) cada vez que [saludos] cambia; piensa (`Thinking`) mientras
 *   [pensando]. Al tocar al frailejón llama a [onToque].
 * - El SurfaceView es opaco: queda detrás de la ventana y Compose puede dibujar encima (texto, degradados).
 */
@Composable
fun EscenaParamo(
    encuadre: Encuadre,
    aspecto: Float,
    modifier: Modifier = Modifier,
    pensando: Boolean = false,
    /** Otra pantalla la tapa por completo: no se dibuja. */
    tapada: Boolean = false,
    saludos: Int = 0,
    onToque: () -> Unit = {},
    /** Índice en NEVADOS del nevado al que se acerca la cámara (null: la vista de siempre). */
    enfoque: Int? = null,
    /** Dónde cae la cumbre en la pantalla al acercarse (fracciones del cuadro), para que no la tape la ficha. */
    cumbreEn: Offset = Offset(0.5f, 0.3f),
    /** Tocaron el nombre de un nevado con glaciar (índice en NEVADOS, igual que FICHAS_NEVADOS). */
    onNevado: (Int) -> Unit = {},
) {
    val engine = rememberEngine()
    val modelLoader = rememberModelLoader(engine)

    val vista = rememberView(engine) {
        SceneView.createView(engine).apply {
            setShadowingEnabled(true)
            // Estos tres usan "separableGaussianBlur", que no compila en la GPU de la tablet (ver EFECTOS).
            setScreenSpaceRefractionEnabled(false)
            bloomOptions = bloomOptions.apply { enabled = false }
            screenSpaceReflectionsOptions = screenSpaceReflectionsOptions.apply { enabled = false }
            setShadowType(if (EFECTOS.dpcf) View.ShadowType.DPCF else View.ShadowType.PCF)   // DPCF: sombra suave
            // Penumbra más ancha: la sombra del frailejón se difumina sobre la colina en vez de tener borde duro.
            softShadowOptions = View.SoftShadowOptions().apply {
                penumbraScale = 3f
                penumbraRatioScale = 1.5f
            }
            // Oclusión ambiental: oscurece suave el pasto junto a los pies y los pliegues de las hojas.
            ambientOcclusionOptions = View.AmbientOcclusionOptions().apply {
                enabled = EFECTOS.oclusion
                radius = 0.5f
                intensity = 1.2f
                power = 1.2f
            }
            // Se dibuja a menos resolución y Filament la escala a la pantalla: en la tablet (2560×1600) la escena a
            // resolución completa ocupaba el hilo principal ~30 ms por cuadro y la interfaz se trababa al girar.
            // El paisaje es pintado y suave: al 70 % no se nota la diferencia.
            dynamicResolutionOptions = dynamicResolutionOptions.apply {
                enabled = true
                homogeneousScaling = true
                minScale = ESCALA_RENDER
                maxScale = ESCALA_RENDER
                quality = View.QualityLevel.MEDIUM
            }
            // Lineal: los colores pintados del cielo y las nubes salen tal cual (como en Blender «Standard»).
            colorGrading = ColorGrading.Builder().toneMapper(ToneMapper.Linear()).build(engine)
        }
    }
    // Luz de ambiente neutra (IBL de SceneView): sin ella las caras en sombra quedan negras y los colores del
    // frailejón se ensucian. Lo lejano es unlit y no la recibe.
    val environmentLoader = rememberEnvironmentLoader(engine)
    val ambiente = rememberEnvironment(environmentLoader) {
        SceneView.createEnvironment(environmentLoader, isOpaque = true).also {
            it.indirectLight?.intensity = INTENSIDAD_AMBIENTE
        }
    }

    val nodos = rememberNodes {
        add(
            ModelNode(modelInstance = modelLoader.createModelInstance(PAISAJE), autoAnimate = false).apply {
                isShadowCaster = false
                isShadowReceiver = true
            },
        )
        add(
            // Escala real; el origen del GLB está en los pies y la cima de la colina es el origen del páramo.
            ModelNode(modelInstance = modelLoader.createModelInstance(MASCOTA), autoAnimate = false).apply {
                isShadowCaster = true
                isShadowReceiver = false
            },
        )
        // Contraluz dorado y relleno azulado (la luz clave, con sombra, es mainLightNode).
        // El contraluz es fuerte y dorado: dibuja un borde de luz en las hojas y separa al frailejón del fondo.
        add(luz(engine, floatArrayOf(0.20f, -0.40f, 0.75f), floatArrayOf(1.00f, 0.80f, 0.52f), 2.6f, sombra = false))
        add(luz(engine, floatArrayOf(0.55f, -0.35f, -0.60f), floatArrayOf(0.80f, 0.88f, 1.00f), 0.9f, sombra = false))
    }
    val mascota = nodos[1] as ModelNode
    // Sol cálido desde adelante a la derecha: ilumina la cara y deja la sombra a la izquierda, sobre la colina.
    val clave = rememberNode {
        luz(engine, floatArrayOf(-0.62f, -0.72f, -0.30f), floatArrayOf(1.00f, 0.94f, 0.85f), 2.8f, sombra = true)
    }

    // Giro con el dedo alrededor de la mascota, con inercia al soltar y tope en los extremos.
    val orbita = remember { Animatable(0f).apply { updateBounds(ORBITA_MIN, ORBITA_MAX) } }
    val alcance = rememberCoroutineScope()
    // Pellizcar acerca o aleja la cámara (1 = el encuadre normal; más = más lejos).
    val lejania = remember { Animatable(1f).apply { updateBounds(LEJANIA_MIN, LEJANIA_MAX) } }
    // Acercamiento a un nevado: 0 = la vista de siempre, 1 = teleobjetivo sobre la cumbre.
    val acercar = remember { Animatable(0f) }
    var ultimoEnfoque by remember { mutableStateOf(enfoque) }
    if (enfoque != null) ultimoEnfoque = enfoque
    LaunchedEffect(enfoque) {
        acercar.animateTo(if (enfoque != null) 1f else 0f, tween(ACERCAR_MS, easing = FastOutSlowInEasing))
    }
    val nevadoVisto = ultimoEnfoque?.let { NEVADOS.getOrNull(it) }
    // La cámara del momento se calcula al dibujar (onFrame) y al ubicar las etiquetas, no al componer: así girar con
    // el dedo no recompone toda la escena en cada cuadro (antes la interfaz tardaba ~48 ms por cuadro al girar).
    val encuadreFijo by rememberUpdatedState(encuadre)
    val cumbreFija by rememberUpdatedState(cumbreEn)
    val nevadoFijo by rememberUpdatedState(nevadoVisto)
    val camaraDelMomento: () -> Camara = remember(aspecto) {
        {
            val c = encuadrar(encuadreFijo, aspecto, lejania.value).orbitar(orbita.value)
            val n = nevadoFijo
            if (n == null) c else c.acercarA(n, acercar.value, cumbreFija.x, cumbreFija.y, aspecto)
        }
    }
    val acercando by remember { derivedStateOf { acercar.value > 0.001f } }
    // Con el teleobjetivo la mascota quedaría enorme y borrosa en primer plano: se esconde.
    LaunchedEffect(mascota, acercando) { mascota.isVisible = !acercando }
    val nodoCamara = rememberCameraNode(engine) {
        near = 0.1f
        far = 1000f
        setExposure(1f)
    }

    // «Thinking» suena una sola vez por pregunta (no en bucle mientras el modelo escribe) y luego vuelve a Idle.
    // Al terminar la respuesta no saluda: solo saluda cuando [saludos] cambia.
    var yaPenso by remember { mutableStateOf(false) }
    var saludoVisto by remember { mutableStateOf(0) }
    LaunchedEffect(mascota, pensando, saludos) {
        mascota.playingAnimations.clear()
        if (!pensando) yaPenso = false
        if (pensando && !yaPenso) {
            yaPenso = true
            mascota.playAnimation("Thinking", loop = false)
            delay(PENSAR_MS)
            mascota.playingAnimations.clear()
        } else if (saludos != saludoVisto && saludos > 0) {
            saludoVisto = saludos
            mascota.playAnimation("Greeting", loop = false)
            delay(SALUDO_MS)
            mascota.playingAnimations.clear()
        }
        saludoVisto = saludos
        mascota.playAnimation("Idle", loop = true)
    }

    // Parpadea solo cada 2,5–6 s al azar (a veces dos seguidas), encima de la animación que esté sonando.
    // «Blink» solo mueve la escala del hueso eyes (ver frailejon-3d/blender/glb_blink_ojos.py), y SceneView
    // aplica las animaciones en el orden en que se agregan: va después de la base y solo cierra los ojos.
    LaunchedEffect(mascota) {
        while (true) {
            delay(Random.nextLong(2_500, 6_000))
            mascota.playAnimation("Blink", loop = false)
            if (Random.nextFloat() < 0.2f) {
                delay(PARPADEO_MS + 120)
                mascota.playAnimation("Blink", loop = false)
            }
        }
    }

    // Mientras el modelo escribe, la escena baja a ~10 cuadros por segundo: Gemma corre en la misma GPU y, con
    // la escena a 120 cuadros, las respuestas tardaban 3 veces más (medido en la tablet el 25-nov).
    // Tapada (fotos, salud o visita encima) no dibuja nada: con la escena a 120 cuadros detrás, mirar una foto con
    // el modelo tardaba unos 50 s.
    var vistaScene by remember { mutableStateOf<SceneView?>(null) }
    val ciclo = LocalLifecycleOwner.current.lifecycle
    // Ritmo de la escena: SceneView dibuja en cada vsync (120 por segundo en la tablet) aunque solo respire, y le
    // quita GPU a la interfaz y al modelo. Se cambia su callback por uno propio que dibuja a ~60 cuadros (uno de
    // cada dos vsync, igual de suave a la vista), a 10 mientras piensa y nada si está tapada.
    val intervaloNs = when {
        tapada -> Long.MAX_VALUE
        pensando -> CUADRO_PENSANDO_MS * 1_000_000
        else -> CUADRO_NORMAL_NS
    }
    val intervaloActual by rememberUpdatedState(intervaloNs)
    DisposableEffect(vistaScene) {
        val sv = vistaScene ?: return@DisposableEffect onDispose {}
        val (llamada, dibujar) = cuadroManual(sv) ?: return@DisposableEffect onDispose {}
        val coreografo = Choreographer.getInstance()
        var ultimo = 0L
        val propio = object : Choreographer.FrameCallback {
            var vivo = true
            override fun doFrame(t: Long) {
                if (!vivo) return
                // SceneView vuelve a poner su callback al volver a primer plano: se saca cada vez.
                coreografo.removeFrameCallback(llamada)
                val intervalo = intervaloActual
                // Margen de 2 ms: el vsync no llega exacto y sin él se saltaría un cuadro de cada tanto.
                if (intervalo != Long.MAX_VALUE && t - ultimo >= intervalo - 2_000_000) {
                    ultimo = t
                    dibujar(t)
                }
                // En segundo plano no pide más vsync (no gasta batería); al volver lo reactiva el observador.
                if (ciclo.currentState.isAtLeast(Lifecycle.State.STARTED)) coreografo.postFrameCallback(this)
            }
        }
        val alVolver = LifecycleEventObserver { _, evento ->
            if (evento == Lifecycle.Event.ON_START) {
                coreografo.removeFrameCallback(propio)
                coreografo.postFrameCallback(propio)
            }
        }
        coreografo.removeFrameCallback(llamada)
        coreografo.postFrameCallback(propio)
        ciclo.addObserver(alVolver)
        onDispose {
            propio.vivo = false
            ciclo.removeObserver(alVolver)
            coreografo.removeFrameCallback(propio)
        }
    }

    // Con un nevado enfocado no se gira ni se pellizca: se cierra la ficha para volver.
    Box(modifier.pointerInput(enfoque == null) { if (enfoque == null) girarConElDedo(orbita, lejania, alcance) }) {
    Scene(
        modifier = Modifier.fillMaxSize(),
        engine = engine,
        modelLoader = modelLoader,
        view = vista,
        isOpaque = true,
        environmentLoader = environmentLoader,
        environment = ambiente,
        mainLightNode = clave,
        cameraNode = nodoCamara,
        childNodes = nodos,
        cameraManipulator = null,
        // Un toque sobre el frailejón (su rectángulo en pantalla) lo hace saludar.
        onGestureListener = rememberOnGestureListener(onSingleTapUp = { e, _ ->
            val v = vista.viewport
            if (v.width > 0 && v.height > 0 && !acercando) {
                val fx = e.x / v.width
                val fy = e.y / v.height
                val e = encuadreFijo.let { it.copy(altoMascota = it.altoMascota / lejania.value) }
                val medioAncho = e.altoMascota * 0.45f / aspecto
                if (fx in (e.piesX - medioAncho)..(e.piesX + medioAncho) &&
                    fy in (e.piesY - e.altoMascota * 1.05f)..(e.piesY + 0.03f)
                ) onToque()
            }
        }),
        // Un vaivén muy lento de la cámara: el nevado y las nubes se desplazan menos que la colina (paralaje).
        onViewCreated = { vistaScene = this },
        onFrame = { t ->
            val s = t / 1_000_000_000.0
            val c = camaraDelMomento()
            nodoCamara.position = Position(
                x = c.x + 0.06f * sin(s * 2 * Math.PI / 11).toFloat(),
                y = c.y + 0.02f * sin(s * 2 * Math.PI / 7).toFloat(),
                z = c.z,
            )
            nodoCamara.quaternion = if (c.cabeceo == 0f) Quaternion.fromAxisAngle(EJE_Y, c.giroGrados)
            else Quaternion.fromAxisAngle(EJE_Y, c.giroGrados) *
                Quaternion.fromAxisAngle(EJE_X, Math.toDegrees(c.cabeceo.toDouble()).toFloat())
            if (abs(nodoCamara.focalLength - c.lente) > 0.01) nodoCamara.focalLength = c.lente.toDouble()
        },
    )
    // Los nombres van en Compose encima del SurfaceView opaco (Filament no dibuja texto).
    if (!acercando) EtiquetasNevados(camaraDelMomento, Modifier.fillMaxSize(), onNevado)
    }
}

/**
 * Arrastrar en horizontal gira la cámara (como recorrer un panorama: el dedo a la izquierda muestra lo que hay a la
 * derecha) y pellizcar con dos dedos la acerca o la aleja. Se mira en el pase inicial, antes que la escena, y solo
 * se consume cuando ya es un arrastre o un pellizco: así un toque sigue llegando al frailejón para que salude.
 */
private suspend fun PointerInputScope.girarConElDedo(
    orbita: Animatable<Float, AnimationVector1D>,
    lejania: Animatable<Float, AnimationVector1D>,
    alcance: CoroutineScope,
) {
    val inercia = splineBasedDecay<Float>(this)
    awaitEachGesture {
        val abajo = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val porPx = GRADOS_POR_ANCHO / size.width.coerceAtLeast(1)
        val rastreo = VelocityTracker().apply { addPosition(abajo.uptimeMillis, abajo.position) }
        alcance.launch { orbita.stop() }
        var arrastrando = false
        var pellizcando = false
        var acumulado = Offset.Zero
        while (true) {
            val evento = awaitPointerEvent(PointerEventPass.Initial)
            val apretados = evento.changes.count { it.pressed }
            if (apretados == 0) break
            if (apretados >= 2) pellizcando = true
            if (pellizcando) {
                // Separar los dedos acerca (menos lejanía); juntarlos aleja.
                val factor = evento.calculateZoom()
                if (factor != 1f) {
                    val destino = (lejania.value / factor).coerceIn(LEJANIA_MIN, LEJANIA_MAX)
                    alcance.launch { lejania.snapTo(destino) }
                }
                evento.changes.forEach { it.consume() }
                continue
            }
            val dedo = evento.changes.firstOrNull { it.id == abajo.id } ?: break
            if (!dedo.pressed) break
            val paso = dedo.position - dedo.previousPosition
            rastreo.addPosition(dedo.uptimeMillis, dedo.position)
            if (!arrastrando) {
                acumulado += paso
                if (abs(acumulado.x) > viewConfiguration.touchSlop && abs(acumulado.x) > abs(acumulado.y)) arrastrando = true
                else if (abs(acumulado.y) > viewConfiguration.touchSlop) break   // vertical: no es para girar
            }
            if (arrastrando) {
                dedo.consume()
                val destino = (orbita.value - paso.x * porPx).coerceIn(ORBITA_MIN, ORBITA_MAX)
                alcance.launch { orbita.snapTo(destino) }
            }
        }
        if (arrastrando && !pellizcando) {
            val velocidad = -rastreo.calculateVelocity().x * porPx
            alcance.launch { orbita.animateDecay(velocidad, inercia) }
        }
    }
}

/**
 * Nombre de cada nevado sobre su cumbre, con una rayita que baja hasta ella. Se ubica proyectando la cumbre con la
 * misma cámara (el vaivén de 6 cm no se nota a 300 m). Las cumbres quedan cerca unas de otras, así que si una
 * etiqueta pisaría a otra ya puesta, sube por encima de ella y su rayita se alarga.
 */
@Composable
private fun EtiquetasNevados(camara: () -> Camara, modifier: Modifier = Modifier, onNevado: (Int) -> Unit = {}) {
    // Se componen las 5 etiquetas una sola vez; cuáles se ven y dónde se decide al medir, leyendo la cámara del
    // momento: girar con el dedo solo vuelve a ubicarlas, sin recomponer.
    Layout(
        modifier = modifier,
        content = {
            NEVADOS.forEachIndexed { i, n ->
                val alfa = if (n.apagado) 0.6f else 1f
                // Los nevados con glaciar abren su ficha; los paramillos son solo referencia.
                val tocar = if (n.apagado) Modifier else Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClickLabel = "Ver el ${n.nombre}") { onNevado(i) }
                    .padding(horizontal = 6.dp, vertical = 3.dp)
                Column(tocar, horizontalAlignment = Alignment.CenterHorizontally) {
                    // Los paramillos llevan solo el nombre, en una línea: son referencia, no destino.
                    if (n.antes.isNotEmpty()) Text(
                        n.antes,
                        fontFamily = Montserrat,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 8.sp,
                        letterSpacing = 1.2.sp,
                        color = SALVIA_OSCURA.copy(alpha = alfa),
                        style = TextStyle(shadow = SOMBRA_ETIQUETA),
                    )
                    Text(
                        n.nombre,
                        fontFamily = Montserrat,
                        fontWeight = if (n.apagado) FontWeight.Medium else FontWeight.SemiBold,
                        fontSize = if (n.apagado) 10.sp else 13.sp,
                        color = TINTA.copy(alpha = alfa),
                        style = TextStyle(shadow = SOMBRA_ETIQUETA),
                    )
                }
            }
            NEVADOS.forEach { n -> Box(Modifier.background(TINTA.copy(alpha = if (n.apagado) 0.3f else 0.55f))) }
            NEVADOS.forEach { n -> Box(Modifier.background(TINTA.copy(alpha = if (n.apagado) 0.45f else 0.8f), CircleShape)) }
        },
    ) { medibles, limites ->
        val ancho = limites.maxWidth
        val alto = limites.maxHeight
        val k = NEVADOS.size
        val c = camara()
        // Cumbres a la vista (índice y posición en fracciones del cuadro).
        val visibles = NEVADOS.indices.mapNotNull { i ->
            val n = NEVADOS[i]
            proyectar(c, n.x, n.y, n.z)
                ?.takeIf { (fx, fy) -> fx in 0.04f..0.96f && fy in 0f..1f }
                ?.let { i to it }
        }
        val margen = 8.dp.roundToPx()
        val holgura = 4.dp.roundToPx()
        val rayaMin = 14.dp.roundToPx()
        val punto = 4.dp.roundToPx()
        val grosor = 1.dp.roundToPx().coerceAtLeast(1)

        // Ubica las etiquetas en orden (primero los nevados con glaciar); si choca con una ya puesta, sube.
        val cajas = ArrayList<IntArray>()   // izquierda, arriba, derecha, abajo
        val ubicadas = visibles.map { (i, p) ->
            val e = medibles[i].measure(Constraints())
            val cx = p.first * ancho
            val x = (cx - e.width / 2f).toInt().coerceIn(margen, (ancho - e.width - margen).coerceAtLeast(margen))
            var y = (p.second * alto).toInt() - punto - rayaMin - e.height
            var movida = true
            while (movida) {
                movida = false
                for (b in cajas) {
                    val pisa = x < b[2] + holgura && x + e.width + holgura > b[0] && y < b[3] + holgura && y + e.height + holgura > b[1]
                    if (pisa) {
                        y = b[1] - e.height - holgura
                        movida = true
                    }
                }
            }
            cajas += intArrayOf(x, y, x + e.width, y + e.height)
            // La rayita baja desde la etiqueta hasta la cumbre.
            val desde = y + e.height + 3.dp.roundToPx()
            val largo = ((p.second * alto).toInt() - punto / 2 - desde).coerceAtLeast(0)
            val raya = medibles[k + i].measure(Constraints.fixed(grosor, largo))
            val bolita = medibles[2 * k + i].measure(Constraints.fixed(punto, punto))
            Ubicada(e, x, y, raya, desde, bolita, (p.first * ancho).toInt(), (p.second * alto).toInt())
        }

        layout(ancho, alto) {
            ubicadas.forEach { u ->
                u.etiqueta.place(u.x, u.y)
                u.raya.place(u.cx - grosor / 2, u.desde)
                u.punto.place(u.cx - punto / 2, u.cy - punto / 2)
            }
        }
    }
}

private class Ubicada(
    val etiqueta: Placeable,
    val x: Int,
    val y: Int,
    val raya: Placeable,
    val desde: Int,
    val punto: Placeable,
    val cx: Int,
    val cy: Int,
)

private val EJE_Y = Float3(0f, 1f, 0f)
private val EJE_X = Float3(1f, 0f, 0f)

private const val CUADRO_PENSANDO_MS = 100L
/** Fracción de la resolución de pantalla a la que se dibuja la escena 3D. */
private const val ESCALA_RENDER = 0.7f

/** ~60 cuadros por segundo (16,7 ms). */
private const val CUADRO_NORMAL_NS = 16_666_667L

/**
 * SceneView 2.3.0 dibuja en cada vsync con un Choreographer.FrameCallback privado y no deja bajar el ritmo.
 * Devuelve ese callback (para sacarlo del Choreographer) y una función que dibuja un cuadro a mano.
 * Si una versión nueva cambia los nombres, devuelve null y la escena sigue a ritmo normal.
 */
private fun cuadroManual(sv: SceneView): Pair<Choreographer.FrameCallback, (Long) -> Unit>? = runCatching {
    val campo = SceneView::class.java.getDeclaredField("frameCallback").apply { isAccessible = true }
    val llamada = campo.get(sv) as Choreographer.FrameCallback
    val onFrame = SceneView::class.java.getDeclaredMethod("onFrame", Long::class.javaPrimitiveType).apply { isAccessible = true }
    llamada to { t: Long -> onFrame.invoke(sv, t); Unit }
}.getOrNull()

/** Nombres en tinta oscura (sobre el cielo claro el blanco se perdía), con un halo claro de papel por si pasan
 *  sobre una ladera en sombra. */
private val SOMBRA_ETIQUETA = Shadow(Color(0xB3FBF7EE), blurRadius = 10f)

/**
 * Efectos de Filament que dependen de la GPU. En la Redmi Pad Pro (Adreno, OpenGL ES, "FEngine feature level 1")
 * la app se cerraba al abrir: "OpenGL program separableGaussianBlur failed to link or compile" (SIGABRT en
 * FEngine::loop). La causa era la refracción en pantalla / bloom / reflejos (se apagan en la vista); estos tres
 * se probaron activos en la tablet el 25-nov y funcionan. Si otra GPU falla, apagarlos aquí primero.
 */
private object EFECTOS {
    const val dpcf = true
    // Apagada el 26-nov: costaba ~5 ms de GPU por cuadro y la interfaz se trababa al girar (cuadros con tirón del
    // 40 % al 17 %); sin ella la mascota se ve casi igual.
    const val oclusion = false
    const val contacto = true
}

package com.guardianaltura.app.ui

import android.app.Application
import android.graphics.Bitmap
import com.guardianaltura.app.species.ClasificadorEspecies
import com.guardianaltura.app.species.Confianza
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.guardianaltura.app.species.Identificacion
import com.guardianaltura.app.species.Observacion
import com.guardianaltura.app.species.Via
import com.guardianaltura.app.species.IdentificadorEspecies
import com.guardianaltura.app.species.aJpeg
import android.os.BatteryManager
import android.util.Log
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.guardianaltura.app.conocimiento.BaseConocimiento
import com.guardianaltura.app.conocimiento.PreguntasFrecuentes
import com.guardianaltura.app.conocimiento.Turno
import com.guardianaltura.app.llm.ModeloLocal
import com.guardianaltura.app.location.CalculadoraAscenso
import com.guardianaltura.app.location.CalculadoraAscenso.Companion.HORA
import com.guardianaltura.app.location.HistorialAltitud
import com.guardianaltura.app.location.Muestra
import com.guardianaltura.app.location.ProveedorGps
import com.guardianaltura.app.triage.ExtractorSintomas
import com.guardianaltura.app.triage.MotorTriaje
import com.guardianaltura.app.triage.Resultado
import com.guardianaltura.app.visit.GestorVisita
import com.guardianaltura.app.visit.Visita
import kotlinx.coroutines.launch
import java.util.Locale

/** Respuesta a una pregunta libre, con de dónde salió. */
/** Tope de largo de una respuesta del páramo: 2–4 frases caben de sobra; evita respuestas que se alargan. */
private const val MAX_TOKENS = 160
/** Preguntas que piden razonar (BaseConocimiento.esCompleja): 5–8 frases. */
private const val MAX_TOKENS_EXPLICAR = 450

/** Pregunta con síntomas que los documentos no cubren: se remite al triaje, que es el que sabe de eso. */
private const val SOBRE_SINTOMAS = "Lo que cuentas suena a síntomas. Usa el botón de abajo para revisar lo que sientes " +
    "y saber qué hacer. Si es grave o empeora rápido, llama al 123 o avisa a un guardaparques."

/**
 * [sintomas]: la pregunta menciona síntomas; la pantalla ofrece revisarlos con el triaje.
 * [busqueda]: con qué se buscó en los documentos (en un seguimiento, junto con la pregunta anterior).
 */
data class RespuestaIA(
    val pregunta: String,
    val texto: String,
    val fuentes: List<String>,
    val detalle: String,
    val sintomas: Boolean = false,
    val busqueda: String = pregunta,
)

/** Preguntas anteriores que se ven en la charla (las más viejas se van). */
private const val MAX_ANTERIORES = 30
private const val FUENTE_FOTO = "Análisis de la foto"

class GuardianViewModel(app: Application) : AndroidViewModel(app) {

    private fun asset(nombre: String) = getApplication<Application>().assets.open("triaje/$nombre").bufferedReader().use { it.readText() }

    val motor = MotorTriaje(asset("sintomas.json"), asset("reglas.json"), asset("textos.json"))
    private val extractor = ExtractorSintomas(motor.sintomas)
    private val modelo = ModeloLocal(app)

    var estadoModelo by mutableStateOf("Cargando modelo…")
        private set
    /** El intento de cargar el modelo terminó (cargado o no está): la pantalla de carga puede cerrarse. */
    var modeloRevisado by mutableStateOf(false)
        private set
    var ocupado by mutableStateOf(false)
        private set
    var texto by mutableStateOf("")
    var altitud by mutableStateOf("")          // si se escribe, reemplaza al GPS
    var altitudGps by mutableStateOf<Double?>(null)
        private set
    var ritmo by mutableStateOf<Double?>(null)
        private set
    var estadoGps by mutableStateOf("GPS sin permiso")
        private set
    var simulando by mutableStateOf(false)
        private set

    private val gestorVisita = GestorVisita(app)
    var visita by mutableStateOf(gestorVisita.actual())
        private set

    fun guardarVisita(v: Visita) {
        gestorVisita.guardar(v)
        visita = v
        hablar("Visita registrada. Sendero ${v.sendero}. Te avisaré una hora antes de tu hora de regreso.")
    }

    fun terminarVisita() {
        gestorVisita.terminar()
        visita = null
    }

    // ---------- Preguntas sobre el parque (documentos + modelo) ----------

    val conocimiento = BaseConocimiento(
        app.assets.open("conocimiento/fragmentos.json").bufferedReader().use { it.readText() },
    )
    val frecuentes = PreguntasFrecuentes(
        app.assets.open("conocimiento/preguntas-frecuentes.json").bufferedReader().use { it.readText() },
    )
    var pregunta by mutableStateOf("")
    var respuestaIA by mutableStateOf<RespuestaIA?>(null)
        private set
    /** La charla: lo ya respondido, de la más vieja a la más nueva. [respuestaIA] es la actual. */
    val anteriores = mutableStateListOf<RespuestaIA>()
    var preguntando by mutableStateOf(false)
        private set

    /** La respuesta actual pasa a la charla (no se borra al preguntar otra cosa ni al cerrar el panel). */
    private fun archivar() {
        val r = respuestaIA ?: return
        // Las preguntas sobre una foto se quedan en su tarjeta: en la charla general no tendrían sentido.
        if (r.texto.isNotBlank() && FUENTE_FOTO !in r.fuentes) anteriores.add(r)
        while (anteriores.size > MAX_ANTERIORES) anteriores.removeAt(0)
        respuestaIA = null
    }

    /** Empieza una charla nueva: se olvidan las preguntas anteriores. */
    fun nuevaCharla() {
        if (preguntando) return
        anteriores.clear()
        respuestaIA = null
        callar()
    }

    /**
     * 1. Si es una pregunta frecuente, la respuesta revisada, al instante.
     * 2. Si no, los fragmentos relevantes de los documentos y el modelo responde con ellos.
     * Si la pregunta menciona síntomas, además se ofrece el triaje.
     */
    fun preguntar(p: String = pregunta, sobreFoto: Identificacion? = null) {
        val q = p.trim()
        if (q.isEmpty() || preguntando) return
        pregunta = q
        archivar()
        val sintomas = extractor.porPalabras(q).isNotEmpty()
        val inicio = System.currentTimeMillis()
        // Sobre una foto, «¿qué come?» habla de esa especie: la respuesta frecuente genérica no sirve.
        val foto = sobreFoto?.let(::describirFoto)
        if (foto == null) frecuentes.buscar(q)?.let { f ->
            respuestaIA = RespuestaIA(q, f.respuesta, listOf(f.fuente),
                "Respuesta revisada · ${System.currentTimeMillis() - inicio} ms", sintomas)
            return
        }
        // «¿y cuánto pesa?» después de «¿qué es la danta?»: se busca con las dos y el modelo ve el turno anterior.
        val previo = anteriores.lastOrNull()
        val seguimiento = foto == null && previo != null && BaseConocimiento.esSeguimiento(q)
        val busqueda = if (seguimiento) "${previo!!.busqueda} $q" else q
        val anterior = if (seguimiento) Turno(previo!!.pregunta, previo.texto, previo.busqueda) else null
        preguntando = true
        viewModelScope.launch {
            // Con foto se busca también por el nombre de la especie, para traer su ficha.
            val hallazgos = if (seguimiento) conocimiento.relevantesSeguimiento(previo!!.busqueda, q)
                else conocimiento.relevantes(listOfNotNull(q, sobreFoto?.especie?.nombre).joinToString(" "))
            val explicar = BaseConocimiento.esCompleja(q)
            val fuentesVisibles = (listOfNotNull(foto?.let { FUENTE_FOTO }) +
                hallazgos.map { "${it.fragmento.fuente} › ${it.fragmento.titulo}" }).distinct()
            var primera = 0L
            val pendiente = java.util.concurrent.atomic.AtomicReference<String?>(null)
            val (texto, via) = when {
                hallazgos.isEmpty() && foto == null && sintomas -> SOBRE_SINTOMAS to "síntomas"
                hallazgos.isEmpty() && foto == null -> BaseConocimiento.NO_ENCONTRE to "no es del parque"
                modelo.listo -> runCatching {
                    respuestaIA = RespuestaIA(q, "", fuentesVisibles, if (explicar) "Analizando la pregunta…" else "Pensando…", busqueda = busqueda)
                    modelo.responderEnVivo(
                        if (explicar) conocimiento.instruccionExplicar() else conocimiento.instruccion(),
                        conocimiento.mensaje(q, hallazgos, foto, anterior),
                        if (explicar) MAX_TOKENS_EXPLICAR else MAX_TOKENS,
                    ) { parcial ->
                        // Llega desde el hilo del modelo: se pasa al hilo de la pantalla. Si la pantalla aún no
                        // pintó el pedazo anterior, solo se cambia el texto pendiente (una actualización por cuadro).
                        val habiaPendiente = pendiente.getAndSet(parcial) != null
                        if (!habiaPendiente) viewModelScope.launch {
                            val t = pendiente.getAndSet(null) ?: return@launch
                            if (primera == 0L) primera = System.currentTimeMillis() - inicio
                            if (preguntando) respuestaIA = RespuestaIA(q, limpiar(t), fuentesVisibles, "Escribiendo…", sintomas, busqueda)
                        }
                    }
                }
                    .map { cerrarFrase(limpiar(it)) }
                    .fold(
                        onSuccess = { if (it.isNotBlank()) it to (if (explicar) "modelo (explicación)" else "modelo") else conocimiento.sinModelo(hallazgos) to "documento (respuesta vacía)" },
                        onFailure = {
                            Log.w("Preguntas", "El modelo falló", it)
                            conocimiento.sinModelo(hallazgos) to "documento (el modelo falló: ${it.message ?: it.javaClass.simpleName})"
                        },
                    )
                else -> (if (hallazgos.isEmpty()) sobreFoto?.especie?.dato ?: BaseConocimiento.NO_ENCONTRE
                         else conocimiento.sinModelo(hallazgos)) to "documento (modelo no cargado)"
            }
            val ms = System.currentTimeMillis() - inicio
            val tiempos = if (primera > 0) "primeras palabras en $primera ms · completa en $ms ms" else "$ms ms"
            preguntando = false
            val conContexto = if (seguimiento) " · con la pregunta anterior" else ""
            respuestaIA = RespuestaIA(q, texto, fuentesVisibles, "Vía $via$conContexto · $tiempos", sintomas, busqueda)
        }
    }

    /** Pregunta sobre la foto de la sección de fotos: el análisis va como contexto para el modelo. */
    fun preguntarSobreFoto(p: String = pregunta) = preguntar(p, identificacion)

    /** El análisis de la foto en una frase o dos, para dárselo al modelo junto con la pregunta. */
    private fun describirFoto(r: Identificacion): String = buildString {
        val e = r.especie
        if (r.fueraDelCatalogo) {
            append("posiblemente ${r.nombreModelo}${r.cientificoModelo?.let { " ($it)" } ?: ""}, según lo que vio el modelo; ")
            append("no está en el catálogo revisado del parque, así que no es seguro.")
        } else if (e == null) {
            append("no se reconoció ninguna especie del catálogo del parque.")
        } else {
            append(if (r.confianza == Confianza.BAJA) "posiblemente " else "")
            append("${e.nombre} (${e.cientifico}), ${e.grupo}. Estado de conservación: ${e.estado}. ${e.dato}")
            if (e.consejos.isNotEmpty()) append(" Consejos: ").append(e.consejos.joinToString(" "))
        }
        r.veo?.let { append(" Al mirarla se vio: $it.") }
        r.alternativa?.let { append(" También podría ser ${it.nombre}.") }
    }

    /** La pregunta hablaba de síntomas: se pasa al triaje ("Dime qué sientes") tal cual. */
    fun revisarSintomas() {
        val q = respuestaIA?.pregunta ?: return
        texto = q
        analizarTexto()
    }

    /** Cierra el panel; la respuesta queda en la charla para la próxima vez que se abra. */
    fun cerrarRespuesta() {
        if (!preguntando) archivar()
        callar()
    }

    /** Quita el formato Markdown que a veces agrega el modelo. */
    private fun limpiar(t: String) =
        // Sin marcas de markdown: viñetas a "•" y fuera los asteriscos (antes salía "*Espeletia hartwegiana*").
        t.replace(Regex("^\\s*[*-]\\s+", RegexOption.MULTILINE), "• ").replace("*", "").replace("#", "").trim()

    /** Si el límite de largo cortó la respuesta a mitad de frase, la deja hasta la última frase completa. */
    private fun cerrarFrase(t: String): String {
        if (t.isEmpty() || t.last() in ".!?)\"»") return t
        val corte = t.indexOfLast { it in ".!?" }
        return if (corte > t.length / 3) t.substring(0, corte + 1) else "$t…"
    }

    // ---------- Flora y fauna ----------

    /** Presenta la especie con su toma grabada completa (guion hablado, ver ../../voz/guiones.json). */
    fun hablarEspecie(r: Identificacion) = hablar(identificador.partesVoz(r), tomaCompleta = true)

    val identificador = IdentificadorEspecies(
        getApplication<Application>().assets.open("especies/especies.json").bufferedReader().use { it.readText() },
    )
    var foto by mutableStateOf<Bitmap?>(null)
        private set
    var identificacion by mutableStateOf<Identificacion?>(null)
        private set
    var detalleFoto by mutableStateOf("")
        private set
    var identificando by mutableStateOf(false)
        private set

    /** Clasificador entrenado (entrenamiento/). Si falta en el APK, se usa el modelo de lenguaje. */
    private val clasificador: ClasificadorEspecies? = runCatching {
        val a = getApplication<Application>().assets
        ClasificadorEspecies(
            a.open("especies/clasificador.onnx").use { it.readBytes() },
            a.open("especies/clasificador.json").bufferedReader().use { it.readText() },
        )
    }.getOrNull()

    fun identificar(bmp: Bitmap) {
        if (identificando) return
        foto = bmp
        identificacion = null
        if (clasificador == null && !modelo.listo) {
            detalleFoto = "Para reconocer especies hace falta el modelo ($estadoModelo)."
            return
        }
        identificando = true
        detalleFoto = "Mirando la foto…"
        viewModelScope.launch {
            val bateriaAntes = bateria()
            val inicio = System.currentTimeMillis()
            val resultado = runCatching {
                clasificador?.let { c ->
                    val r = identificador.desdeClasificador(withContext(Dispatchers.Default) { c.clasificar(bmp) })
                    // El clasificador solo conoce 18 especies: si no la reconoce o duda, mira el modelo (sabe de
                    // muchas más plantas y animales, p. ej. el chocho de páramo).
                    if ((r.especie != null && r.confianza != Confianza.BAJA) || !modelo.listo) return@runCatching r
                    detalleFoto = "Mirando la foto con más detalle…"
                    val o = runCatching {
                        identificador.parsearObservacion(
                            modelo.responderConImagen(identificador.instruccionMirar(), aJpeg(bmp), identificador.preguntaMirar),
                        )
                    }.onFailure { Log.w("Especies", "El modelo no pudo mirar la foto", it) }.getOrNull()
                    Log.i("Especies", "Clasificador: ${r.especie?.id ?: "otro"} ${r.probabilidad} · modelo: $o")
                    val porNombre = identificador.respaldoDelModelo(o)
                    if (porNombre?.especie != null || o?.veo == null || identificador.dijoNinguno(o)) return@runCatching porNombre ?: r
                    // El nombre no está en el catálogo o no sirvió: elegir de la lista por lo que describió.
                    val eleccion = runCatching {
                        identificador.parsearRespuesta(modelo.responder(identificador.instruccionElegir(), identificador.mensajeElegir(o)))
                    }.getOrNull()
                    Log.i("Especies", "Elección de la lista: ${eleccion?.especie?.id ?: "ninguna"}")
                    return@runCatching eleccion?.let { identificador.respaldoConLista(o, it) } ?: porNombre ?: r
                }
                // Paso 1: mirar la foto sin la lista.
                val o = identificador.parsearObservacion(
                    modelo.responderConImagen(identificador.instruccionMirar(), aJpeg(bmp), identificador.preguntaMirar),
                ) ?: Observacion(null, null, null, Confianza.BAJA)
                // Paso 2 solo si el nombre no está en el catálogo: elegir de la lista, en texto.
                identificador.resolverPorNombre(o) ?: identificador.combinar(
                    o,
                    identificador.parsearRespuesta(
                        modelo.responder(identificador.instruccionElegir(), identificador.mensajeElegir(o)),
                    ),
                )
            }
            val ms = System.currentTimeMillis() - inicio
            resultado.onSuccess { r ->
                identificacion = r
                val via = when (r.via) {
                    Via.CLASIFICADOR -> "clasificador" + (r.probabilidad?.let { " ${(it * 100).toInt()} %" } ?: "")
                    Via.NOMBRE -> "modelo, por nombre"
                    Via.LISTA -> "modelo, eligiendo de la lista"
                }
                detalleFoto = "${ms} ms · $via · ${bmp.width}×${bmp.height} · batería ${bateriaAntes}% → ${bateria()}%"
                Log.i("Especies", "${r.titulo()} · $detalleFoto")
                hablarEspecie(r)
            }.onFailure {
                detalleFoto = "El modelo no pudo leer la imagen: ${it.message ?: it.javaClass.simpleName}"
            }
            identificando = false
        }
    }

    fun cerrarFoto() {
        if (respuestaIA != null && !preguntando) cerrarRespuesta()
        foto = null
        identificacion = null
        detalleFoto = ""
    }

    private val calculadora = CalculadoraAscenso()
    private val historial = HistorialAltitud(app)
    private val gps = ProveedorGps(app) { m, precision -> if (!simulando) registrar(m, precision) }
    var marcados by mutableStateOf(setOf<String>())
    var resultado by mutableStateOf<Resultado?>(null)
        private set
    var detalle by mutableStateOf("")           // cómo se obtuvo el resultado (para la demo)
        private set

    private var tts: TextToSpeech? = null
    /** Voz pregrabada (ElevenLabs). Si una frase no está grabada, se usa [tts]. */
    private val voz = VozGrabada(app.assets)

    init {
        tts = TextToSpeech(app) { ok ->
            if (ok == TextToSpeech.SUCCESS) tts?.language = Locale("es", "CO")
        }
        viewModelScope.launch {
            val error = modelo.cargar()
            modeloRevisado = true
            if (error != null) {
                estadoModelo = error
                return@launch
            }
            estadoModelo = "Preparando el modelo…"
            modelo.calentar()
            estadoModelo = "Modelo listo (sin conexión)"
        }
        historial.cargar().forEach(calculadora::agregar)
        actualizarAltura()
        iniciarGps()
    }

    // ---------- GPS ----------

    /** Llamar al arrancar y otra vez cuando la persona concede el permiso. */
    fun iniciarGps() {
        estadoGps = when {
            !gps.tienePermiso() -> "GPS sin permiso"
            !gps.gpsEncendido() -> "Activa la ubicación del teléfono (funciona en modo avión)"
            gps.iniciar() -> if (altitudGps == null) "Buscando señal GPS…" else "GPS activo"
            else -> "No se pudo iniciar el GPS"
        }
    }

    private fun registrar(m: Muestra, precision: Float?) {
        calculadora.agregar(m)
        historial.guardar(calculadora.historial)
        actualizarAltura()
        estadoGps = "GPS activo" + (precision?.let { " · ±${it.toInt()} m" } ?: "")
    }

    private fun actualizarAltura() {
        altitudGps = calculadora.altitudActual()
        ritmo = calculadora.ritmoMH(System.currentTimeMillis())
    }

    /** Para la demo en un salón: simula la subida en carro de Manizales al Valle de las Tumbas. */
    fun alternarSimulacion() {
        calculadora.limpiar()
        simulando = !simulando
        if (simulando) {
            val ahora = System.currentTimeMillis()
            // Una lectura por minuto, como el GPS real: con lecturas espaciadas la mediana
            // de altitud se atrasa cientos de metros.
            val pasos = 120
            for (i in 0..pasos) {
                val t = ahora - 2 * HORA + i * (2 * HORA / pasos)
                calculadora.agregar(Muestra(t, 2150.0 + i * (4250.0 - 2150.0) / pasos))
            }
            estadoGps = "Simulación: subida en carro de 2.150 a 4.250 m en 2 h"
        } else {
            historial.cargar().forEach(calculadora::agregar)
            estadoGps = "GPS activo"
        }
        actualizarAltura()
    }

    fun alternar(id: String) {
        marcados = if (id in marcados) marcados - id else marcados + id
    }

    /** Analiza lo que escribió o dictó la persona. Usa el modelo si está listo; si no, palabras clave. */
    fun analizarTexto() {
        val t = texto.trim()
        if (t.isEmpty() || ocupado) return
        ocupado = true
        viewModelScope.launch {
            val bateriaAntes = bateria()
            val inicio = System.currentTimeMillis()
            val (ids, via) = if (modelo.listo) {
                val respuesta = runCatching { modelo.responder(extractor.instruccionSistema(), t) }.getOrNull()
                val porModelo = respuesta?.let { extractor.parsearRespuesta(it) }.orEmpty()
                // Si el modelo falla o no reconoce nada, el respaldo por palabras clave.
                if (porModelo.isNotEmpty()) porModelo to "modelo" else extractor.porPalabras(t) to "palabras clave"
            } else {
                extractor.porPalabras(t) to "palabras clave"
            }
            val ms = System.currentTimeMillis() - inicio
            detalle = "Vía $via · ${ms} ms · batería ${bateriaAntes}% → ${bateria()}%"
            actualizarAltura()
            detalle += contexto()
            mostrar(motor.evaluar(ids, altitudM(), ritmo))
            ocupado = false
        }
    }

    /** Versión liviana: cuestionario sin modelo. */
    fun analizarCuestionario() {
        actualizarAltura()
        detalle = "Vía cuestionario" + contexto()
        mostrar(motor.evaluar(marcados, altitudM(), ritmo))
    }

    private fun mostrar(r: Resultado) {
        resultado = r
        hablar(r.partesVoz())
    }

    fun hablar(s: String) {
        voz.callar()
        tts?.speak(s, TextToSpeech.QUEUE_FLUSH, null, "resultado")
    }

    /** Lee los fragmentos con la voz grabada; si alguno falta, la frase entera con la voz del sistema. */
    fun hablar(partes: List<String>, tomaCompleta: Boolean = false) {
        tts?.stop()
        if (!voz.decir(partes, tomaCompleta)) hablar(partes.joinToString(" ") { it.trim().let { t -> if (t.last() in ".!?:") t else "$t." } })
    }

    fun callar() {
        tts?.stop()
        voz.callar()
    }

    /** Qué altitud y ritmo usó el motor (para que se vea en la demo). */
    private fun contexto(): String =
        " · altitud " + (altitudM()?.let { "${it.toInt()} m" } ?: "desconocida (se asume altura)") +
            " · ritmo " + (ritmo?.let { "${it.toInt()} m/h" } ?: "sin datos")

    private fun altitudM(): Double? = altitud.replace(',', '.').toDoubleOrNull() ?: altitudGps

    private fun bateria(): Int =
        getApplication<Application>().getSystemService(BatteryManager::class.java)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

    override fun onCleared() {
        tts?.shutdown()
        voz.callar()
        gps.detener()
        modelo.liberar()
        clasificador?.close()
    }
}

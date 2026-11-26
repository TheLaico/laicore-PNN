package com.guardianaltura.app.llm

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Modelo de lenguaje dentro del celular (LiteRT-LM).
 *
 * El archivo del modelo NO va en el APK (pesa ~2,6 GB). Se copia aparte a
 * [archivoModelo]: /sdcard/Android/data/com.guardianaltura.app/files/modelo.litertlm
 *
 * Todo el trabajo con el motor corre en un único hilo propio, como pide la librería.
 */
class ModeloLocal(private val context: Context) {

    private val ejecutor = Executors.newSingleThreadExecutor()
    private val hilo = ejecutor.asCoroutineDispatcher()
    private var engine: Engine? = null

    val archivoModelo: File
        get() = File(context.getExternalFilesDir(null), NOMBRE_ARCHIVO)

    val listo: Boolean get() = engine != null

    /** Carga el modelo (puede tardar varios segundos). Devuelve un error legible o null si todo bien. */
    suspend fun cargar(): String? = withContext(hilo) {
        if (engine != null) return@withContext null
        val f = archivoModelo
        if (!f.exists()) return@withContext "No se encontró el modelo en ${f.absolutePath}"
        // Primero GPU; si el teléfono no la soporta, CPU. El codificador de imágenes (para flora y fauna)
        // usa el mismo backend; la librería lo carga solo cuando llega la primera foto.
        if (iniciar(gpu = true) || iniciar(gpu = false)) null else "El modelo no pudo iniciar en este teléfono"
    }

    private var enGpu = false

    /** Debe llamarse en [hilo]. */
    private fun iniciar(gpu: Boolean): Boolean = try {
        val backend = if (gpu) Backend.GPU() else Backend.CPU()
        engine = Engine(
            EngineConfig(
                modelPath = archivoModelo.absolutePath,
                backend = backend,
                visionBackend = backend,
                maxNumImages = 1,
                cacheDir = context.cacheDir.path,
            ),
        ).also { it.initialize() }
        enGpu = gpu
        true
    } catch (e: Exception) {
        engine = null
        false
    }

    /**
     * Ejecuta [trabajo] con el motor. Algunos equipos inician en GPU pero fallan al generar
     * (p. ej. sin OpenCL, como el emulador): en ese caso se pasa a CPU y se reintenta una vez.
     */
    private fun <T> conMotor(trabajo: (Engine) -> T): T {
        val e = checkNotNull(engine) { "Modelo no cargado" }
        return try {
            trabajo(e)
        } catch (falla: Exception) {
            if (!enGpu) throw falla
            runCatching { e.close() }
            engine = null
            if (!iniciar(gpu = false)) throw falla
            trabajo(engine!!)
        }
    }

    /** Envía una instrucción de sistema y un mensaje, y devuelve el texto de la respuesta. */
    suspend fun responder(instruccion: String, mensaje: String): String = withContext(hilo) {
        val config = ConversationConfig(
            systemInstruction = Contents.of(instruccion),
            // topK = 1: siempre la opción más probable, para que la extracción sea estable.
            samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.1),
        )
        conMotor { e -> e.createConversation(config).use { it.sendMessage(mensaje).toString() } }
    }

    /**
     * Como [responder], pero entrega el texto a medida que el modelo lo escribe: [alAvanzar] recibe el texto
     * acumulado (desde el hilo del motor). [maxTokens] corta respuestas largas. Devuelve el texto completo.
     */
    suspend fun responderEnVivo(
        instruccion: String,
        mensaje: String,
        maxTokens: Int,
        alAvanzar: (String) -> Unit,
    ): String = withContext(hilo) {
        val config = ConversationConfig(
            systemInstruction = Contents.of(instruccion),
            samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.1),
        )
        conMotor { e ->
            e.createConversation(config).use { conv ->
                val texto = StringBuilder()
                val fin = CountDownLatch(1)
                var error: Throwable? = null
                conv.sendMessageAsync(
                    mensaje,
                    object : MessageCallback {
                        override fun onMessage(message: Message) {
                            val parte = message.toString()
                            // Cada mensaje trae un pedazo nuevo; si alguna versión trajera todo lo acumulado, se reemplaza.
                            if (parte.startsWith(texto) && texto.isNotEmpty()) texto.setLength(0)
                            texto.append(parte)
                            alAvanzar(texto.toString())
                        }
                        override fun onDone() = fin.countDown()
                        override fun onError(throwable: Throwable) {
                            error = throwable
                            fin.countDown()
                        }
                    },
                    maxOutputToken = maxTokens,
                )
                if (!fin.await(LIMITE_SEGUNDOS, TimeUnit.SECONDS)) {
                    conv.cancelProcess()
                    throw IllegalStateException("El modelo tardó más de $LIMITE_SEGUNDOS s")
                }
                // Si falla antes de escribir nada (p. ej. GPU sin OpenCL), conMotor reintenta en CPU.
                error?.let { if (texto.isEmpty()) throw Exception(it) }
                texto.toString()
            }
        }
    }

    /** Hace una consulta mínima para que la primera pregunta real no pague el arranque de la GPU. */
    suspend fun calentar() = withContext(hilo) {
        runCatching { conMotor { e -> e.createConversation().use { it.sendMessage("Hola", maxOutputToken = 4) } } }
    }

    /** Igual que [responder], pero con una foto (JPEG) antes de la pregunta. */
    suspend fun responderConImagen(instruccion: String, jpeg: ByteArray, pregunta: String): String = withContext(hilo) {
        val config = ConversationConfig(
            systemInstruction = Contents.of(instruccion),
            samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.1),
        )
        conMotor { e ->
            e.createConversation(config).use {
                it.sendMessage(Contents.of(Content.ImageBytes(jpeg), Content.Text(pregunta))).toString()
            }
        }
    }

    /** Libera el modelo en su propio hilo, después de terminar lo que esté en curso. */
    fun liberar() {
        ejecutor.execute {
            engine?.close()
            engine = null
        }
        ejecutor.shutdown()
    }

    companion object {
        const val NOMBRE_ARCHIVO = "modelo.litertlm"
        private const val LIMITE_SEGUNDOS = 90L
    }
}

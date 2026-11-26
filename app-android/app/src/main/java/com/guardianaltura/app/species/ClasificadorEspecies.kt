package com.guardianaltura.app.species

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.graphics.Bitmap
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.FloatBuffer

@Serializable
data class InfoClasificador(val clases: List<String>, val tam: Int, val validacion: Double = 0.0)

/**
 * Clasificador de imágenes entrenado con fotos de las especies del parque (ver entrenamiento/).
 * MobileNetV3 en ONNX: menos de 1 s por foto, sin conexión y sin necesitar el modelo de lenguaje.
 */
class ClasificadorEspecies(modelo: ByteArray, infoJson: String) : AutoCloseable {

    val info: InfoClasificador = Json { ignoreUnknownKeys = true }.decodeFromString(infoJson)
    private val entorno = OrtEnvironment.getEnvironment()
    private val sesion: OrtSession = entorno.createSession(modelo, OrtSession.SessionOptions())

    fun clasificar(bmp: Bitmap): List<Prediccion> {
        val entrada = FloatBuffer.wrap(aTensor(recortarCentro(bmp, info.tam), info.tam))
        OnnxTensor.createTensor(entorno, entrada, longArrayOf(1, 3, info.tam.toLong(), info.tam.toLong())).use { t ->
            sesion.run(mapOf("imagen" to t)).use { r ->
                @Suppress("UNCHECKED_CAST")
                val p = (r[0].value as Array<FloatArray>)[0]
                return p.indices.map { Prediccion(info.clases[it], p[it]) }.sortedByDescending { it.probabilidad }
            }
        }
    }

    override fun close() {
        sesion.close()
    }

    companion object {
        /** Mismo preprocesamiento que la validación en Python: lado corto a [tam] y recorte central. */
        fun recortarCentro(b: Bitmap, tam: Int): Bitmap {
            val lado = minOf(b.width, b.height)
            val cuadrado = Bitmap.createBitmap(b, (b.width - lado) / 2, (b.height - lado) / 2, lado, lado)
            return Bitmap.createScaledBitmap(cuadrado, tam, tam, true)
        }

        /** RGB 0..1 en orden NCHW (la normalización de ImageNet va dentro del modelo). */
        fun aTensor(b: Bitmap, tam: Int): FloatArray {
            val px = IntArray(tam * tam)
            b.getPixels(px, 0, tam, 0, 0, tam, tam)
            val out = FloatArray(3 * tam * tam)
            val plano = tam * tam
            for (i in px.indices) {
                val c = px[i]
                out[i] = ((c shr 16) and 0xFF) / 255f
                out[plano + i] = ((c shr 8) and 0xFF) / 255f
                out[2 * plano + i] = (c and 0xFF) / 255f
            }
            return out
        }
    }
}

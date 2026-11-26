package com.guardianaltura.app.ui

import android.content.res.AssetManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import java.security.MessageDigest

/**
 * Voz pregrabada con ElevenLabs (voz "Lis Acevedo"), dentro del APK en assets/voz/<clave>.mp3,
 * con la misma clave que calcula ../../voz/generar_voz.py.
 * - Especies: una toma por frase completa, con un guion hablado cercano y tranquilo
 *   (../../voz/guiones.json). Si falta, se intenta con fragmentos sueltos.
 * - Triaje: un audio por fragmento, que se reproducen en orden.
 *
 * Solo reproduce una frase si TODOS sus fragmentos tienen audio; si no, quien llama usa la voz
 * del sistema para la frase completa (mezclar dos voces en una frase suena mal).
 */
class VozGrabada(private val assets: AssetManager) {

    private val disponibles: Set<String> =
        runCatching { assets.list("voz")?.map { it.removeSuffix(".mp3") }?.toSet() }.getOrNull().orEmpty()
    private var reproductor: MediaPlayer? = null

    val hayAudios: Boolean get() = disponibles.isNotEmpty()

    /**
     * Audios para decir [partes]: con [tomaCompleta] (especies), una sola toma de la frase entera;
     * si no, o si esa toma falta, un audio por fragmento (triaje). null si falta alguno.
     */
    fun audios(partes: List<String>, tomaCompleta: Boolean = false): List<String>? {
        if (partes.isEmpty()) return null
        if (tomaCompleta) claveToma(partes).let { if (it in disponibles) return listOf(it) }
        return partes.map { clave(it) }.takeIf { c -> c.all { it in disponibles } }
    }

    fun puedeDecir(partes: List<String>, tomaCompleta: Boolean = false): Boolean = audios(partes, tomaCompleta) != null

    /** Reproduce la frase. Devuelve false si falta algún audio (no reproduce nada). */
    fun decir(partes: List<String>, tomaCompleta: Boolean = false): Boolean {
        val claves = audios(partes, tomaCompleta) ?: return false
        callar()
        reproducirDesde(claves, 0)
        return true
    }

    fun callar() {
        reproductor?.run { runCatching { stop() }; release() }
        reproductor = null
    }

    private fun reproducirDesde(claves: List<String>, i: Int) {
        if (i >= claves.size) { callar(); return }
        val mp = MediaPlayer()
        reproductor?.release()
        reproductor = mp
        runCatching {
            assets.openFd("voz/${claves[i]}.mp3").use { fd ->
                mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
            }
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            mp.setOnCompletionListener { if (reproductor === mp) reproducirDesde(claves, i + 1) }
            mp.prepare()
            mp.start()
        }.onFailure { callar() }
    }

    companion object {
        /** Frase completa: las partes unidas por saltos de línea (igual que generar_voz.py). */
        fun frase(partes: List<String>): String = partes.joinToString("\n") { it.trim() }

        /** Clave de la toma completa de una especie: la de "especie\n<frase>" (igual que generar_voz.py). */
        fun claveToma(partes: List<String>): String = clave("especie\n" + frase(partes))

        /** Primeros 16 caracteres hex del SHA-1 del texto sin espacios al borde. */
        fun clave(texto: String): String =
            MessageDigest.getInstance("SHA-1").digest(texto.trim().toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }.take(16)
    }
}

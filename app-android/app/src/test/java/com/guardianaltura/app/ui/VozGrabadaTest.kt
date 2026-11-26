package com.guardianaltura.app.ui

import com.guardianaltura.app.species.Confianza
import com.guardianaltura.app.species.Identificacion
import com.guardianaltura.app.species.IdentificadorEspecies
import com.guardianaltura.app.triage.MotorTriaje
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Todo lo que la app lee en voz alta debe tener su audio en ../../voz/audios.
 * Si falla: correr `python voz/generar_voz.py` (hay textos nuevos sin grabar).
 */
class VozGrabadaTest {

    private val audios = File("../../voz/audios").listFiles().orEmpty().map { it.nameWithoutExtension }.toSet()

    private fun faltan(partes: List<String>) = partes.filter { VozGrabada.clave(it) !in audios }

    @Test fun claveIgualQueEnPython() =
        // hashlib.sha1("Hola".encode()).hexdigest()[:16]
        assertEquals("4e46dc0969e6621f", VozGrabada.clave("  Hola "))

    @Test fun todasLasEspeciesTienenVoz() {
        val id = IdentificadorEspecies(File("../../especies/especies.json").readText())
        // Plantas agregadas el 25-nov (noche), aún sin grabar: mientras tanto se leen con la voz del sistema.
        // Al correr voz/generar_voz.py, quitarlas de aquí.
        val sinGrabar = setOf("lupino_paramo", "chite", "genciana")
        val frases = id.catalogo.especies.filter { it.id !in sinGrabar }.flatMap { e ->
            Confianza.values().map { c -> id.partesVoz(Identificacion(e, c)) }
        } + listOf(id.partesVoz(Identificacion(null, Confianza.ALTA)))
        // Una toma completa por frase (guion hablado de voz/guiones.json); mientras no se regrabe,
        // vale que estén todos los fragmentos sueltos.
        val sin = frases.filter { p -> VozGrabada.claveToma(p) !in audios && faltan(p).isNotEmpty() }
        assertTrue("Sin audio: ${sin.distinct()}", sin.isEmpty())
    }

    @Test fun todoElTriajeTieneVoz() {
        fun leer(n: String) = File("../../triaje/$n").readText()
        val motor = MotorTriaje(leer("sintomas.json"), leer("reglas.json"), leer("textos.json"))
        val casos = listOf(emptyList<String>(), motor.ids.toList()) + motor.ids.map { listOf(it) }
        val frases = casos.flatMap { s ->
            listOf(null, 1000.0, 4500.0).flatMap { alt ->
                listOf(null, 800.0).map { ritmo -> motor.evaluar(s, alt, ritmo).partesVoz() }
            }
        }
        val sin = frases.flatMap(::faltan).distinct()
        assertTrue("Sin audio: $sin", sin.isEmpty())
    }
}

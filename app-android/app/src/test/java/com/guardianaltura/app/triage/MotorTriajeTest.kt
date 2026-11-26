package com.guardianaltura.app.triage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Réplica de triaje/test_motor.py: el port debe comportarse igual que la referencia en Python. */
class MotorTriajeTest {

    companion object {
        private fun leer(nombre: String) = File("../../triaje/$nombre").readText()
        val motor = MotorTriaje(leer("sintomas.json"), leer("reglas.json"), leer("textos.json"))
    }

    private fun nivel(s: List<String>, alt: Double? = null, ritmo: Double? = null) =
        motor.evaluar(s, alt, ritmo).nivel

    @Test fun cadaSintomaSoloProduceUnNivel() {
        for (s in motor.ids) for (alt in listOf(0.0, null, 5000.0)) {
            assertNotEquals("$s a $alt m", Nivel.SIN_DATOS, nivel(listOf(s), alt))
        }
    }

    @Test fun sinSintomasEsSinDatos() = assertEquals(Nivel.SIN_DATOS, nivel(emptyList()))

    @Test fun sintomasInventadosSeIgnoran() {
        val r = motor.evaluar(listOf("dolor_de_alma"))
        assertEquals(Nivel.SIN_DATOS, r.nivel)
        assertEquals(listOf("dolor_de_alma"), r.ignorados)
    }

    @Test fun soloDolorDeCabezaEsVerde() = assertEquals(Nivel.VERDE, nivel(listOf("dolor_cabeza"), 4200.0))

    @Test fun malAgudoDeMontanaEsAmarillo() =
        assertEquals(Nivel.AMARILLO, nivel(listOf("dolor_cabeza", "mareo"), 4200.0))

    @Test fun malAgudoBajo2500NoEscala() =
        assertEquals(Nivel.VERDE, nivel(listOf("dolor_cabeza", "mareo"), 2000.0))

    @Test fun sinGpsSeAsumeAltura() =
        assertEquals(Nivel.AMARILLO, nivel(listOf("dolor_cabeza", "nauseas"), null))

    @Test fun ascensoRapidoEscalaAAmarillo() {
        assertEquals(Nivel.AMARILLO, nivel(listOf("mareo"), 4200.0, 600.0))
        assertEquals(Nivel.VERDE, nivel(listOf("mareo"), 4200.0, 200.0))
        assertEquals(Nivel.VERDE, nivel(listOf("mareo"), 4200.0, null))
    }

    @Test fun confusionEsRojo() = assertEquals(Nivel.ROJO, nivel(listOf("confusion")))

    @Test fun faltaDeAireEnReposoEsRojo() = assertEquals(Nivel.ROJO, nivel(listOf("falta_aire_reposo"), 4800.0))

    @Test fun temblorAmarilloYDejarDeTemblarRojo() {
        assertEquals(Nivel.AMARILLO, nivel(listOf("temblor")))
        assertEquals(Nivel.ROJO, nivel(listOf("temblor_dejo")))
    }

    @Test fun ganaElMasGrave() =
        assertEquals(Nivel.ROJO, nivel(listOf("sed_intensa", "dolor_cabeza", "dificultad_caminar"), 4500.0))

    @Test fun rojoEmpiezaConBajar() =
        assertTrue(motor.evaluar(listOf("confusion")).acciones[0].startsWith("Baja de inmediato"))

    @Test fun noMezclaConsejosDeNivelesMenores() {
        val r = motor.evaluar(listOf("dolor_cabeza", "mareo"), 4200.0)
        assertFalse("Toma agua y descansa unos minutos." in r.acciones)
        assertEquals(r.acciones.size, r.acciones.toSet().size)
    }

    @Test fun siempreTraeAvisoMedico() = assertTrue("no reemplaza" in motor.evaluar(listOf("mareo")).aviso)
}

class ExtractorSintomasTest {
    private val ex = ExtractorSintomas(MotorTriajeTest.motor.sintomas)

    @Test fun parseaJsonConTextoAlrededor() =
        assertEquals(
            listOf("dolor_cabeza", "mareo"),
            ex.parsearRespuesta("Claro: {\"sintomas\": [\"dolor_cabeza\", \"mareo\", \"mareo\"]} listo"),
        )

    @Test fun descartaIdsInventadosYJsonRoto() {
        assertEquals(listOf("vomito"), ex.parsearRespuesta("""{"sintomas": ["vomito", "dolor_rodilla"]}"""))
        assertEquals(emptyList<String>(), ex.parsearRespuesta("no sé"))
        assertEquals(emptyList<String>(), ex.parsearRespuesta("{\"sintomas\": [}"))
    }

    @Test fun palabrasClaveSinTildesNiMayusculas() {
        val r = ex.porPalabras("Me duele la CABEZA y estoy MAREADO, tengo mucha sed")
        assertTrue(r.containsAll(listOf("dolor_cabeza", "mareo", "sed_intensa")))
    }

    @Test fun instruccionListaTodoElCatalogo() {
        val p = ex.instruccionSistema()
        MotorTriajeTest.motor.ids.forEach { assertTrue(it, it in p) }
    }
}

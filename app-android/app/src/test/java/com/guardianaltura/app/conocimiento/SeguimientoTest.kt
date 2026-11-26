package com.guardianaltura.app.conocimiento

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Preguntas que dependen de la anterior en la charla (ver BaseConocimiento.esSeguimiento y GuardianViewModel.preguntar). */
class SeguimientoTest {

    private val base = BaseConocimiento(File("../../conocimiento/fragmentos.json").readText())

    @Test fun reconoceLosSeguimientos() {
        for (p in listOf("¿y cuánto pesa?", "¿Qué come?", "¿dónde vive?", "y el puma?", "¿dónde vive esa?",
                         "¿Está en peligro de extinción?", "¿Cuántos años vive?", "¿por qué?"))
            assertTrue(p, BaseConocimiento.esSeguimiento(p))
    }

    @Test fun lasPreguntasCompletasNoLoSon() {
        for (p in listOf("¿Qué es el páramo?", "¿Qué hago si veo un oso?", "¿Cuánto pesa la danta?",
                         "¿Qué pasó en Armero?", "¿Cómo llego a la Laguna del Otún?"))
            assertFalse(p, BaseConocimiento.esSeguimiento(p))
    }

    @Test fun conLaPreguntaAnteriorEncuentraElTema() {
        // Como lo arma el ViewModel: la búsqueda anterior + la pregunta nueva.
        fun titulos(p: String) = base.relevantes(p).map { it.fragmento.titulo }
        assertTrue(titulos("¿Qué es la danta? ¿y cuánto pesa?").any { "Danta" in it })
        assertTrue(titulos("¿Qué es la danta? ¿y qué come?").any { "anta" in it })
        assertTrue(titulos("¿Qué come el oso andino? ¿dónde vive?").any { "Oso" in it || "oso" in it })
    }

    @Test fun noMezclaOtrosAnimales() {
        // En la tablet, "¿y qué come?" después de la danta le atribuyó la dieta del oso.
        val t = base.relevantesSeguimiento("Que es la danta? y cuanto pesa?", "y que come?").map { it.fragmento.titulo }
        assertTrue("$t", t.isNotEmpty() && t.none { "oso" in it.lowercase() })
        val o = base.relevantesSeguimiento("¿Qué hago si veo un oso?", "¿y qué come?").map { it.fragmento.titulo }
        assertTrue("$o", o.any { "Qué come el oso" in it })
    }

    @Test fun elMensajeLlevaElTurnoAnterior() {
        val anterior = Turno("¿Qué es la danta?", "La danta de montaña es el mamífero terrestre más grande del parque.", "¿Qué es la danta?")
        val m = base.mensaje("¿y cuánto pesa?", base.relevantes("¿Qué es la danta? ¿y cuánto pesa?"), anterior = anterior)
        assertTrue(m, "Persona: ¿Qué es la danta?" in m && "KumandAI: La danta de montaña" in m && m.endsWith("Pregunta: ¿y cuánto pesa?"))
    }
    @Test fun mamiferosPequenos() {
        // En la tablet, musarañas, murciélagos y ratones solo decían "se han registrado en el parque".
        fun titulos(p: String) = base.relevantes(p).map { it.fragmento.titulo }
        assertTrue(titulos("que es una musaraña").first().contains("Musarañas"))
        assertTrue(titulos("que tipos de murciélagos hay?").first().contains("Murciélagos"))
        assertTrue(titulos("que es el cusumbo?").first().contains("usumbo"))
        val r = base.relevantesSeguimiento("que tipos de murciélagos hay?", "y ratones?").map { it.fragmento.titulo }
        assertTrue("$r", r.isNotEmpty() && r.first().contains("Ratones"))
    }
}
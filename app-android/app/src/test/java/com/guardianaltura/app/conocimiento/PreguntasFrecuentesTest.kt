package com.guardianaltura.app.conocimiento

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PreguntasFrecuentesTest {

    private val frecuentes = PreguntasFrecuentes(File("../../conocimiento/preguntas-frecuentes.json").readText())
    private val base = BaseConocimiento(File("../../conocimiento/fragmentos.json").readText())

    private fun id(p: String) = frecuentes.buscar(p)?.id

    @Test fun cadaVarianteLlevaASuRespuesta() {
        for (f in frecuentes.preguntas) for (v in f.variantes) assertEquals(v, f.id, id(v))
    }

    @Test fun otrasFormasDePreguntarLoMismo() {
        assertEquals("guia", id("necesito guia para caminar"))            // sin tildes ni signos
        assertEquals("mascotas", id("¿Puedo llevar mis perros?"))          // plural
        assertEquals("mal_altura", id("¿Qué es el SOROCHE?"))
        assertEquals("oso", id("Qué hago si me encuentro un oso"))
        assertEquals("ingreso", id("precio de la entrada"))
        assertEquals("altura", id("cual es la montaña mas alta"))
        assertEquals("animales", id("¿Qué animales hay?"))
        assertEquals("animales", id("dime todos los animales de el parques"))  // así lo escribieron en la tablet
        assertEquals("animales", id("que animales puedo encontrar"))
        assertEquals("cuantos_nevados", id("cuántos Nevados son?"))                      // así lo escribieron en la tablet
        assertEquals("animales", id("¿Qué animales hay en el Parque Los Nevados?"))      // "nevados" no estorba
        assertEquals("oso", id("¿Qué hago si veo un oso en Los Nevados?"))
        assertEquals("amenazados", id("animales en peligro de extincion"))
        assertEquals("agua_tomar", id("el agua de el páramo se puede tomar?"))   // así lo escribieron en la tablet
        assertEquals("agua_tomar", id("¿Puedo beber agua de la quebrada?"))
        assertEquals("agua_tomar", id("¿El agua de la laguna es potable?"))
        assertEquals("reportar", id("que hago si una persona está molestando un animal"))  // así lo escribieron en la tablet
        assertEquals("reportar", id("¿Qué hago si un turista molesta a un animal?"))
        assertEquals("reportar", id("¿Qué hago si alguien hace una fogata?"))
        assertEquals("fogata", id("¿Puedo hacer una fogata?"))                            // la propia, no la de otro
        assertEquals("basura_encontrada", id("encontré basura que hago"))                 // así lo escribieron en la tablet
        assertEquals("basura_encontrada", id("¿Qué hago si me encuentro basura?"))
        assertEquals("basura_encontrada", id("encontre plasticos en el sendero"))
        assertEquals("basura", id("¿Qué hago con la basura?"))                            // la propia sigue igual
        assertEquals("ingreso", id("¿A qué hora abren?"))                  // no se confunde con hora_salir
    }

    @Test fun siLaPreguntaCambiaNoUsaLaRespuestaFija() {
        assertNull(id("¿Qué hago si veo un oso herido?"))
        assertNull(id("¿Qué come el oso?"))
        assertNull(id("¿Cuánto mide un frailejón?"))
        assertNull(id("¿Cuánto cuesta un celular?"))
        assertNull(id("¿Qué pasó en Armero?"))
        assertNull(id("hola"))
    }

    @Test fun lasFuentesExisten() {
        val fuentes = base.fragmentos.map { "${it.fuente} › ${it.titulo}" }.toSet()
        for (f in frecuentes.preguntas) assertTrue("${f.id}: ${f.fuente}", f.fuente in fuentes)
    }
}

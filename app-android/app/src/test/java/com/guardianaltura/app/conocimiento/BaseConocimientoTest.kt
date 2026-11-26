package com.guardianaltura.app.conocimiento

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BaseConocimientoTest {

    private val base = BaseConocimiento(File("../../conocimiento/fragmentos.json").readText())

    /** Títulos de los primeros resultados. */
    private fun top(p: String, k: Int = 3) = base.buscar(p, k).map { it.fragmento.titulo }

    private fun aparece(p: String, titulo: String, k: Int = 3) =
        assertTrue("\"$p\" -> ${top(p, k)}", top(p, k).any { titulo in it })

    @Test fun pluralesYTildesDanLaMismaRaiz() {
        assertEquals(BaseConocimiento.tokens("frailejón"), BaseConocimiento.tokens("Frailejones"))
        assertEquals(BaseConocimiento.tokens("oso"), BaseConocimiento.tokens("osos"))
    }

    @Test fun frailejon() {
        // Al modelo le llegan los 4 primeros: ahí debe estar lo que responde la pregunta, sin aves de por medio.
        val vive = top("¿Cuánto tiempo vive un frailejón?", 4)
        assertTrue("$vive", vive.all { "railej" in it })
        aparece("¿Cuántos años puede tener un frailejón?", "Cómo crece un frailejón", k = 4)
        aparece("¿por qué los frailejones tienen hojas peludas?", "Cómo sobrevive al frío", k = 4)
    }

    @Test fun fauna() {
        aparece("¿Qué hago si me encuentro un oso?", "Oso andino")
        aparece("cuanto miden las alas del condor", "Cóndor andino")
    }

    @Test fun masFauna() {
        aparece("¿Qué come el oso de anteojos?", "Qué come el oso andino")
        aparece("¿Cómo diferencio un cóndor de un águila?", "Cómo distinguir el cóndor")
        aparece("¿Por qué se llama chivito el colibrí?", "Chivito de los nevados")
        aparece("¿Cuánto dura el embarazo de la danta?", "Reproducción de la danta", k = 4)
        aparece("¿Cómo sobreviven los colibríes al frío de la noche?", "Colibríes del páramo")
        aparece("¿Las ranas del páramo tienen renacuajos?", "Ranas del páramo")
        aparece("¿Puedo poner cantos grabados para atraer aves?", "Cómo observar fauna")
        aparece("¿Qué hago si encuentro un animal herido?", "Reportar avistamientos")
    }

    @Test fun masFlora() {
        aparece("¿Por qué la palma de cera está en peligro?", "Por qué la palma de cera está en peligro")
        aparece("¿Qué loro vive en la palma de cera?", "La palma de cera y el loro orejiamarillo")
        aparece("¿Por qué el árbol de papel tiene la corteza pelada?", "Árbol de papel", k = 4)
        aparece("¿En qué se diferencia una puya de un frailejón?", "Cómo diferenciar una puya de un frailejón")
        aparece("¿Qué es una turbera?", "Turberas")
        aparece("¿Qué son los líquenes?", "Líquenes")
        aparece("¿Por qué no se siembran pinos en el páramo?", "Plantas invasoras")
        aparece("¿Qué plantas crecen cerca de la nieve?", "Plantas del superpáramo", k = 4)
        aparece("¿Qué son las orquídeas y bromelias que crecen sobre los árboles?", "Plantas que crecen sobre los árboles")
    }

    @Test fun historia() {
        aparece("¿Cuándo se creó el parque?", "Cuándo se creó el parque")
        aparece("¿Qué significa Kumanday?", "Kumanday")
        aparece("¿Qué pasó en Armero?", "La tragedia de Armero en 1985")
        aparece("¿Qué indígenas vivían en la región?", "Los pueblos indígenas y las montañas")
        aparece("¿Qué significa la alerta naranja del volcán?", "Los niveles de alerta del volcán")
        aparece("¿Quién vigila el volcán Nevado del Ruiz?", "La vigilancia del volcán después de 1985", k = 4)
        aparece("¿Por qué se están derritiendo los glaciares?", "Cómo han cambiado los glaciares", k = 4)
        aparece("¿Qué es un sitio Ramsar?", "Laguna del Otún, humedal de importancia mundial")
        aparece("¿Qué significa el nombre KumandAI?", "Kumanday")
    }

    @Test fun senderos() {
        aparece("¿Qué senderos están abiertos?", "Senderos habilitados")
        aparece("¿Cómo llego a la Laguna del Otún?", "Laguna del Otún")
        aparece("¿Se puede subir al Nevado de Santa Isabel?", "Nevado de Santa Isabel")
        aparece("¿Qué hay en el Valle de las Tumbas?", "Sector Brisas y Valle de las Tumbas")
        aparece("¿Qué sendero es bueno para ir con niños?", "Senderos para familias", k = 4)
        aparece("¿Necesito guía para caminar?", "Guía para caminar")
        aparece("¿A qué hora debo empezar la caminata?", "A qué hora empezar")
        aparece("¿Qué hago si me pierdo en la niebla?", "Perderse en la niebla")
        aparece("¿Cómo me aclimato antes de subir?", "Aclimatarse")
        aparece("¿Hay señal de celular en el sendero?", "Señalización y mapas")
    }

    @Test fun sinonimos() {
        aparece("¿En qué año fundaron el parque?", "Cuándo se creó el parque")
        aparece("¿Qué come el tapir?", "danta", k = 4)
        aparece("¿Qué hago si me extravío?", "Perderse en la niebla", k = 4)
        aparece("¿Hay internet en el parque?", "Señalización y mapas", k = 4)
        aparece("¿Me puede dar soroche?", "Mal de altura")
        aparece("¿Puedo llevar a mi perro?", "Animales domésticos")
        // El sinónimo pesa menos que lo escrito: no debe tapar el tema de la pregunta.
        val q = BaseConocimiento.consulta("¿cuándo fundaron el parque?")
        assertTrue("$q", q.values.max() == 1.0 && q.values.min() < 1.0)
    }

    @Test fun alModeloLeLlegaSoloLoQueSirve() {
        fun titulos(p: String) = base.relevantes(p).map { it.fragmento.titulo }
        assertEquals(listOf("Mal de altura", "Si alguien tiene mal de altura y el grupo quiere seguir",
            "Ritmo y descansos al caminar en altura"), titulos("¿Me puede dar soroche?"))
        assertEquals(listOf("Perderse en la niebla", "Clima y niebla"), titulos("¿Qué hago si me pierdo en la niebla?"))
        assertTrue(titulos("¿Qué pasó en Armero?").all { "Armero" in it })
    }

    @Test fun preguntarPorAnimalesTraeFaunaSilvestre() {
        // En la tablet, "dime todos los animales de el parques" respondía con perros y mascotas.
        for (p in listOf("dime todos los animales de el parques", "¿Qué animales grandes viven en el páramo?")) {
            val primero = base.relevantes(p).first().fragmento.titulo
            assertTrue("$p -> $primero", primero != "Animales domésticos")
        }
        aparece("¿Puedo llevar a mi perro?", "Animales domésticos")
    }

    @Test fun siOtraPersonaHaceDaño() {
        aparece("¿Qué hago si un señor está maltratando a un perro en el parque?", "Si ves a alguien")
        aparece("¿Qué hago si unos turistas persiguen a un venado?", "Si ves a alguien")
    }

    @Test fun preguntasConPeso() {
        // En la tablet, "que es la danta y cuando pesa?" decía "no es del parque": "pesa" no estaba en ningún documento.
        for ((p, titulo) in listOf("que es la danta y cuando pesa?" to "Danta de montaña",
                                   "¿Cuánto pesa un oso andino?" to "Oso andino")) {
            val r = base.relevantes(p).map { it.fragmento.titulo }   // lo que le llega al modelo, tras el filtro
            assertTrue("$p -> $r", r.any { titulo in it })
        }
    }

    @Test fun aguaParaTomar() {
        aparece("¿El agua del páramo se puede tomar sin hervir?", "Agua para tomar")
        aparece("¿Puedo beber agua de una quebrada en la travesía?", "Agua para tomar")
    }

    @Test fun preguntasDeOtrosTemasNoLleganAlModelo() {
        for (p in listOf("¿Quién ganó el partido?", "¿Cómo hago arepas?", "¿Cuál es la capital de Francia?",
                         "¿Cuánto mide la torre Eiffel?", "¿Cómo está el clima en Bogotá?", "¿Dónde queda el baño?",
                         "¿Cuál es tu color favorito?",
                         // Palabras que están en los documentos con otro sentido (ver BaseConocimiento.AJENAS).
                         "¿Qué día es hoy?", "¿Hay restaurantes cerca?", "¿Cuánto cuesta un celular?", "¿Qué hora es?",
                         "¿Qué es la inteligencia artificial?", "¿Dónde puedo comer?", "¿Dónde puedo dormir?")) {
            assertTrue(p, base.relevantes(p).isEmpty())
        }
        // …pero las del parque sí, aunque sean cortas o usen sinónimos o alguna palabra "ajena".
        for (p in listOf("¿Qué significa Kumanday?", "¿Puedo hacer una fogata?", "¿En qué año fundaron el parque?",
                         "¿Necesito guía para caminar?", "¿Me puede dar soroche?", "¿Hay señal de celular?",
                         "¿A qué hora debo empezar la caminata?", "¿Cuántos años tiene el parque?",
                         "¿Qué equipo necesito?", "¿Qué come el oso?", "¿Cómo llego desde Manizales?")) {
            assertTrue(p, base.relevantes(p).isNotEmpty())
        }
    }

    @Test fun seguridadYNormas() {
        aparece("¿Qué es el mal de altura?", "Mal de altura")
        aparece("¿Puedo hacer una fogata?", "Fuego y basura")
        aparece("¿Qué ropa debo llevar?", "Qué llevar")
        aparece("¿El Ruiz es un volcán activo?", "Los nevados y volcanes")
    }

    @Test fun sinRelacionNoEncuentraNada() {
        assertTrue(base.buscar("hola").isEmpty())
        assertEquals(BaseConocimiento.NO_ENCONTRE, base.sinModelo(emptyList()))
    }

    @Test fun elMensajeLlevaLosFragmentosYLaPregunta() {
        val h = base.buscar("frailejón", 2)
        val m = base.mensaje("¿Qué es un frailejón?", h)
        assertTrue(m.contains(h.first().fragmento.texto))
        assertTrue(m.endsWith("Pregunta: ¿Qué es un frailejón?"))
    }
}

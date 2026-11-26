package com.guardianaltura.app.species

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IdentificadorEspeciesTest {

    private val id = IdentificadorEspecies(File("../../especies/especies.json").readText())

    private fun obs(nombre: String?, cientifico: String? = null, conf: Confianza = Confianza.ALTA) =
        Observacion("algo", nombre, cientifico, conf)

    @Test fun catalogoValido() {
        val ids = id.catalogo.especies.map { it.id }
        assertEquals("ids repetidos", ids.size, ids.toSet().size)
        assertTrue("ninguna es palabra reservada", "ninguna" !in ids)
        id.catalogo.especies.forEach {
            assertTrue(it.id, it.tipo in setOf("fauna", "flora"))
            assertTrue(it.id, it.rasgos.isNotBlank() && it.consejos.isNotEmpty() && it.alias.isNotEmpty())
        }
    }

    @Test fun cadaEspecieSeEncuentraPorSuNombreYSuCientifico() {
        id.catalogo.especies.forEach { e ->
            assertEquals("nombre de ${e.id}", e.id, id.buscarPorNombre(obs(e.nombre))?.id)
            assertEquals("científico de ${e.id}", e.id, id.buscarPorNombre(obs(null, e.cientifico))?.id)
        }
    }

    @Test fun elPaso1NoMuestraLaLista() {
        val s = id.instruccionMirar()
        id.catalogo.especies.forEach { assertTrue(it.id, it.id !in s) }
    }

    @Test fun elPaso2ListaTodasLasEspeciesSinNombresComunes() {
        val s = id.instruccionElegir()
        id.catalogo.especies.forEach { assertTrue(it.id, "- ${it.id} (" in s) }
        assertTrue("Árbol de papel" !in s)
    }

    @Test fun frailejonPorGeneroAunqueLaEspecieSeaOtra() {
        val o = id.parsearObservacion("""```json
            {"veo":"roseta plateada sobre un tronco con hojas secas","nombre":"Frailejón","cientifico":"Espeletia grandiflora","confianza":"alta"}
            ```""")!!
        val r = id.resolverPorNombre(o)!!
        assertEquals("frailejon", r.especie?.id)
        assertEquals(Via.NOMBRE, r.via)
        assertEquals("roseta plateada sobre un tronco con hojas secas", r.veo)
    }

    @Test fun aliasConPalabrasCompletas() {
        // "paja" no debe salir de "pájaro", ni "puma" de otra palabra.
        assertNull(id.buscarPorNombre(obs("pájaro carpintero")))
        assertEquals("oso_andino", id.buscarPorNombre(obs("Spectacled bear"))?.id)
        assertEquals("polylepis", id.buscarPorNombre(obs("queñua"))?.id)
    }

    @Test fun ganaElPrimerNombreQueDijoElModelo() {
        assertEquals("puya", id.buscarPorNombre(obs("Puya, parecida a un frailejón"))?.id)
    }

    @Test fun ningunoTerminaSinEspecie() {
        val r = id.resolverPorNombre(obs("ninguno"))!!
        assertNull(r.especie)
        assertEquals("No la reconozco", r.titulo())
    }

    @Test fun nombreDesconocidoPasaAlPaso2() {
        assertNull(id.resolverPorNombre(obs("Orquídea", "Odontoglossum")))
    }

    @Test fun laListaNuncaDaConfianzaAlta() {
        val o = obs("planta rara")
        val r = id.combinar(o, id.parsearRespuesta("""{"id":"cojines","confianza":"alta"}"""))
        assertEquals("cojines", r.especie?.id)
        assertEquals(Confianza.MEDIA, r.confianza)
        assertEquals(Via.LISTA, r.via)
    }

    @Test fun confianzaBajaDicePosiblemente() {
        val r = id.resolverPorNombre(obs("oso de anteojos", conf = Confianza.BAJA))!!
        assertEquals("Posiblemente: Oso andino (de anteojos)", r.titulo())
    }

    private fun p(vararg x: Pair<String, Float>) = x.map { Prediccion(it.first, it.second) }

    @Test fun clasificadorSeguro() {
        val r = id.desdeClasificador(p("frailejon" to 0.91f, "puya" to 0.05f, "otro" to 0.04f))
        assertEquals("frailejon", r.especie?.id)
        assertEquals(Confianza.ALTA, r.confianza)
        assertEquals(Via.CLASIFICADOR, r.via)
        assertNull(r.alternativa)
    }

    @Test fun clasificadorDudosoBajaUnNivelYMuestraAlternativa() {
        val r = id.desdeClasificador(p("puya" to 0.48f, "frailejon" to 0.40f, "otro" to 0.12f))
        assertEquals("puya", r.especie?.id)
        assertEquals(Confianza.BAJA, r.confianza)
        assertEquals("frailejon", r.alternativa?.id)
        assertEquals("Posiblemente: Puya", r.titulo())
    }

    @Test fun clasificadorOtroOMuyBajoNoReconoce() {
        assertNull(id.desdeClasificador(p("otro" to 0.8f, "puma" to 0.2f)).especie)
        assertNull(id.desdeClasificador(p("puma" to 0.2f, "oso_andino" to 0.19f)).especie)
        assertNull(id.desdeClasificador(emptyList()).especie)
    }

    @Test fun respuestasRotasNoRompen() {
        assertNull(id.parsearObservacion("basura"))
        assertNull(id.parsearRespuesta("""{"id":"leon_africano","confianza":"alta"}""").especie)
        assertNotNull(id.parsearObservacion("""{"nombre": null}"""))
        assertEquals(Confianza.BAJA, id.parsearRespuesta("""{"id":"puma"}""").confianza)
    }
    @Test fun respaldoDelModeloConLupino() {
        // En la tablet, la foto de un Lupinus alopecuroides salía "No la reconozco" (el clasificador no lo conoce).
        val r = id.respaldoDelModelo(obs("lupino", "Lupinus alopecuroides"))
        assertEquals("lupino_paramo", r?.especie?.id)
        assertTrue(r!!.confianza != Confianza.ALTA)
    }

    @Test fun respaldoFueraDelCatalogo() {
        val r = id.respaldoDelModelo(obs("orquídea de páramo", "Epidendrum sp."))!!
        assertNull(r.especie)
        assertTrue(r.fueraDelCatalogo)
        assertEquals("Parece: Orquídea de páramo", r.titulo())
        assertEquals("Epidendrum sp.", r.cientificoModelo)
        assertTrue(id.partesVoz(r).single().startsWith("Parece orquídea de páramo"))
    }

    @Test fun respaldoSinNadaUtil() {
        assertNull(id.respaldoDelModelo(null))
        assertNull(id.respaldoDelModelo(obs("ninguno")))
        assertNull(id.respaldoDelModelo(obs("planta")))
        assertNull(id.respaldoDelModelo(obs(null)))
        // Lo que respondió Gemma en la tablet con la foto del chocho de páramo.
        assertNull(id.respaldoDelModelo(obs("Pasto o planta ornamental", "Inconnu", Confianza.BAJA)))
        assertNull(id.respaldoDelModelo(obs("Pasto o planta ornamental", "Inconnu", Confianza.MEDIA)))
        val lista = id.respaldoConLista(obs("Pasto o planta ornamental"), id.parsearRespuesta("""{"id": "lupino_paramo", "confianza": "alta"}"""))
        assertEquals("Posiblemente: Chocho de páramo (lupino)", lista?.titulo())
    }
}
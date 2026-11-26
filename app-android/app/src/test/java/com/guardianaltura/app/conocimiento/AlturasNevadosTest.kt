package com.guardianaltura.app.conocimiento

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** La ficha de cada nevado (FichaNevado.kt) muestra su altura: el chat debe poder responderla igual. */
class AlturasNevadosTest {
    private val base = BaseConocimiento(File("../../conocimiento/fragmentos.json").readText())

    private fun encuentra(pregunta: String, cifra: String) {
        val textos = base.relevantes(pregunta).map { it.fragmento.texto }
        assertTrue("«$pregunta» debería traer $cifra: $textos", textos.any { cifra in it })
    }

    @Test fun santaIsabel() = encuentra("que altura tiene el nevado de santa isabel", "4.950")
    @Test fun tolima() = encuentra("que tan alto es el tolima", "5.200")
    @Test fun ruiz() = encuentra("cuanto mide el nevado del ruiz", "5.300")
}

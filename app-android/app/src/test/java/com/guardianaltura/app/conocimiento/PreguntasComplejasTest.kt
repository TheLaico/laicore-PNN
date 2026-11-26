package com.guardianaltura.app.conocimiento

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Preguntas de razonamiento como las del jurado del hackatón (modo "explicar", ver BaseConocimiento.esCompleja). */
class PreguntasComplejasTest {

    private val base = BaseConocimiento(File("../../conocimiento/fragmentos.json").readText())

    /** Pregunta → parte del título de una sección que el modelo debe recibir. */
    private val casos = listOf(
        "En una zona de páramo se observa una disminución de frailejones, un aumento de vegetación invasora y una reducción de humedad en el suelo. ¿Cómo podrían estar relacionados estos tres fenómenos? Explica qué procesos ecológicos podrían estar alterándose y cuáles serían las posibles consecuencias para la regulación hídrica."
            to "frailejones, las plantas invasoras y la humedad",
        "Si el retroceso glaciar modifica la disponibilidad de agua durante determinadas épocas del año, ¿por qué sería incorrecto afirmar que la desaparición de los glaciares significa necesariamente que todos los ríos de la región dejarán de tener agua? Explica las diferencias entre precipitación, almacenamiento glaciar, aguas subterráneas y regulación hídrica."
            to "precipitación, glaciar, aguas subterráneas",
        "Un visitante observa que dos sectores del parque, ubicados a una altitud similar, presentan vegetación muy diferente. ¿Qué variables ambientales podrían explicar esta diferencia sin que necesariamente exista una alteración humana?"
            to "vegetación cambia entre sectores",
        "Un grupo de cuatro personas realiza una caminata. Una de ellas presenta dolor de cabeza, náuseas y dificultad para mantener el equilibrio. Otra persona quiere continuar porque considera que los síntomas son normales debido al esfuerzo físico. ¿Cómo debería intervenir el asistente, qué señales debe considerar prioritarias y qué decisiones debería recomendar?"
            to "mal de altura y el grupo quiere seguir",
        "Un visitante se encuentra desorientado, empieza a llover, tiene poca batería y no conoce su ubicación exacta. No tiene conexión móvil. ¿Qué información debería priorizar el asistente y qué recomendaciones puede proporcionar sin conocer las condiciones exactas del terreno?"
            to "perdido, llueve",
        "Una persona presenta síntomas de hipotermia, mientras que el resto del grupo está preocupado por llegar al destino antes de que oscurezca. ¿Cómo debería cambiar la prioridad de las decisiones y qué medidas inmediatas deberían considerarse?"
            to "Hipotermia cuando se acerca la noche",
        "Si una actividad turística genera ingresos para una comunidad campesina, pero también produce deterioro progresivo de un sendero de páramo, ¿cómo podría diseñarse una estrategia que reduzca el impacto ambiental sin eliminar completamente la actividad económica?"
            to "Turismo que deja ingresos",
        "¿Sería ambientalmente correcto introducir una especie vegetal nativa de otra región de Colombia para recuperar rápidamente un terreno degradado dentro del parque? Justifica tu respuesta considerando procedencia genética, adaptación ecológica y composición natural del ecosistema."
            to "Restaurar con plantas de la misma zona",
        "Si un visitante encuentra un animal silvestre alimentándose de residuos orgánicos dejados por turistas, ¿por qué retirar los residuos puede ser necesario, pero no necesariamente suficiente para solucionar el problema?"
            to "Animales silvestres que comen basura",
    )

    @Test fun lasNuevePreguntasLleganConSuDocumento() {
        for ((p, titulo) in casos) {
            assertTrue(p.take(40), BaseConocimiento.esCompleja(p))
            val r = base.relevantes(p).map { it.fragmento.titulo }
            assertTrue("${p.take(40)}… -> $r", r.any { titulo in it })
        }
    }

    @Test fun lasLargasDeOtrosTemasSiguenFuera() {
        for (p in listOf(
            "Explica cómo funciona la economía de Estados Unidos y por qué sube la inflación cada año en los supermercados",
            "¿Cuál fue el resultado del partido de fútbol de ayer entre Nacional y Millonarios y quién hizo los goles?",
            "Justifica por qué Python es mejor lenguaje de programación que Java para hacer aplicaciones web modernas",
            "Explica por qué el cielo es azul y por qué los atardeceres son rojos en la playa del Caribe",
        )) assertTrue(p, base.relevantes(p).isEmpty())
    }

    @Test fun lasCortasNoSonComplejas() {
        for (p in listOf("¿Qué hago si veo un oso?", "¿Por qué se derriten los glaciares?", "¿Cuánto pesa la danta?"))
            assertFalse(p, BaseConocimiento.esCompleja(p))
    }
}

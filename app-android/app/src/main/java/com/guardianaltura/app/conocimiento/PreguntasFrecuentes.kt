package com.guardianaltura.app.conocimiento

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Frecuente(val id: String, val variantes: List<String>, val respuesta: String, val fuente: String)

@Serializable
private data class ArchivoFrecuentes(val preguntas: List<Frecuente>)

/**
 * Respuestas revisadas para las preguntas más comunes (../../conocimiento/preguntas-frecuentes.json):
 * salen al instante y sin pasar por el modelo, así que no hay riesgo de que diga algo raro.
 *
 * Coincide si TODAS las palabras clave de una variante están en la pregunta (o un sinónimo) y a la
 * pregunta no le sobra ninguna (una, si la variante tiene 3 o más): "¿Qué hago si veo un oso herido?"
 * no es "¿Qué hago si veo un oso?", porque "herido" cambia la pregunta.
 * Si no coincide, la pregunta sigue al modelo con los documentos.
 */
class PreguntasFrecuentes(json: String) {

    val preguntas: List<Frecuente> = formato.decodeFromString<ArchivoFrecuentes>(json).preguntas

    private val claves: List<Pair<Frecuente, Set<String>>> = preguntas.flatMap { f ->
        f.variantes.map { f to BaseConocimiento.tokens(it).toSet() }.filter { it.second.isNotEmpty() }
    }

    fun buscar(pregunta: String): Frecuente? {
        val propias = BaseConocimiento.tokens(pregunta).toSet()
        if (propias.isEmpty()) return null
        val conSinonimos = BaseConocimiento.consulta(pregunta).keys
        return claves
            .filter { (_, v) -> v.all { it in conSinonimos } }
            .map { (f, v) ->
                // Palabras de la pregunta que la variante no tiene (ni ellas ni sus sinónimos).
                val sobran = propias.count { t -> t !in NEUTRAS && t !in v && BaseConocimiento.consulta(t).keys.none { it in v } }
                Triple(f, v, sobran)
            }
            .filter { (_, v, sobran) -> sobran <= if (v.size >= 3) 1 else 0 }
            // La variante más parecida: menos palabras de sobra y, a igualdad, más palabras en común.
            .minWithOrNull(compareBy<Triple<Frecuente, Set<String>, Int>> { it.third }.thenByDescending { it.second.size })
            ?.first
    }

    private companion object {
        val formato = Json { ignoreUnknownKeys = true }
        /** No cuentan como palabra de sobra: "¿qué animales hay en el Parque Los Nevados?" = "¿qué animales hay?". */
        val NEUTRAS = BaseConocimiento.tokens("nevados").toSet()
    }
}

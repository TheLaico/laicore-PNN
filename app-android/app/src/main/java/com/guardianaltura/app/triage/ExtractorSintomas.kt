package com.guardianaltura.app.triage

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.text.Normalizer

/**
 * Convierte lo que dice la persona en ids del catálogo.
 *
 * - [instruccionSistema] y [parsearRespuesta]: para el modelo de lenguaje.
 * - [porPalabras]: respaldo sin modelo (celulares viejos o mientras carga).
 *   Es deliberadamente sobre-sensible: "no me duele la cabeza" también marca dolor_cabeza.
 *   Es preferible sobre-alertar que pasar por alto un síntoma.
 */
class ExtractorSintomas(private val catalogo: List<Sintoma>) {

    private val ids = catalogo.map { it.id }.toSet()

    fun instruccionSistema(): String = buildString {
        appendLine("Eres un extractor de síntomas para visitantes de alta montaña.")
        appendLine("Lee lo que dice la persona y devuelve SOLO un JSON con esta forma exacta:")
        appendLine("""{"sintomas": ["id1", "id2"]}""")
        appendLine("Usa únicamente estos ids (entre paréntesis, formas comunes de decirlo):")
        for (s in catalogo) {
            append("- ").append(s.id).append(": ").append(s.nombre)
            if (s.sinonimos.isNotEmpty()) append(" (").append(s.sinonimos.joinToString(", ")).append(")")
            appendLine()
        }
        appendLine("Reglas: no inventes ids; si la persona niega un síntoma, no lo incluyas;")
        appendLine("si no reconoces ningún síntoma, devuelve {\"sintomas\": []}. No escribas nada más.")
    }

    /** Extrae los ids válidos de la respuesta del modelo. Tolera texto alrededor del JSON. */
    fun parsearRespuesta(texto: String): List<String> {
        val inicio = texto.indexOf('{')
        val fin = texto.lastIndexOf('}')
        if (inicio < 0 || fin <= inicio) return emptyList()
        return try {
            Json.parseToJsonElement(texto.substring(inicio, fin + 1))
                .jsonObject["sintomas"]?.jsonArray
                ?.mapNotNull { it.jsonPrimitive.content.takeIf { id -> id in ids } }
                ?.distinct()
                ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun porPalabras(texto: String): List<String> {
        val t = normalizar(texto)
        return catalogo.filter { s ->
            (s.sinonimos + s.nombre).any { frase -> normalizar(frase).let { it.isNotBlank() && it in t } }
        }.map { it.id }
    }

    companion object {
        fun normalizar(s: String): String =
            Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
    }
}

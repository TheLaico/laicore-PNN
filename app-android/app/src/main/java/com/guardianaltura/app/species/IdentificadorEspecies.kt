package com.guardianaltura.app.species

import com.guardianaltura.app.triage.ExtractorSintomas
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class Especie(
    val id: String,
    val nombre: String,
    val cientifico: String,
    val tipo: String,
    val grupo: String,
    val rasgos: String,
    val estado: String,
    val dato: String,
    val consejos: List<String> = emptyList(),
    /** Formas en que el modelo puede nombrarla (común, científico, inglés). */
    val alias: List<String> = emptyList(),
)

@Serializable
data class CatalogoEspecies(
    val version: String,
    val aviso: String,
    val consejos_generales: List<String>,
    val especies: List<Especie>,
)

enum class Confianza { ALTA, MEDIA, BAJA }

/** Probabilidad que el clasificador le da a una clase (id del catálogo u "otro"). */
data class Prediccion(val clase: String, val probabilidad: Float)

/** Cómo se llegó a la especie: clasificador entrenado, o el modelo de lenguaje (por nombre o eligiendo de la lista). */
enum class Via { CLASIFICADOR, NOMBRE, LISTA }

/** Resultado de mirar una foto. [especie] es null si no es ninguna especie del catálogo. */
data class Identificacion(
    val especie: Especie?,
    val confianza: Confianza,
    val veo: String? = null,
    val nombreModelo: String? = null,
    val via: Via = Via.LISTA,
    val probabilidad: Float? = null,
    /** Segunda opción del clasificador, si está cerca. */
    val alternativa: Especie? = null,
    /** Nombre científico que dio el modelo (solo cuando nombró algo fuera del catálogo). */
    val cientificoModelo: String? = null,
    /** El modelo nombró una planta o animal que no está en el catálogo revisado del parque ([nombreModelo]). */
    val fueraDelCatalogo: Boolean = false,
) {
    /** Título para la tarjeta: con confianza baja se dice "posiblemente". */
    fun titulo(): String = when {
        fueraDelCatalogo -> "Parece: ${nombreModelo!!.replaceFirstChar { it.uppercase() }}"
        especie == null -> "No la reconozco"
        confianza == Confianza.BAJA -> "Posiblemente: ${especie.nombre}"
        else -> especie.nombre
    }
}

/** Lo que el modelo dijo de la foto sin ver la lista. */
data class Observacion(val veo: String?, val nombre: String?, val cientifico: String?, val confianza: Confianza)

/**
 * Identificación de flora y fauna con el modelo multimodal, en dos pasos.
 *
 * 1. El modelo mira la foto SIN la lista y dice qué ve y qué especie cree que es ([instruccionMirar]).
 *    Si le damos la lista antes, copia los rasgos de la lista en vez de describir la foto.
 * 2. Ese nombre se busca en el catálogo con código ([buscarPorNombre]): sin modelo, determinista.
 *    Solo si no aparece, el modelo elige de la lista a partir de su propia descripción, en texto
 *    ([instruccionElegir]); esa vía nunca da confianza "alta".
 *
 * La lista cerrada evita que la app afirme especies que no viven en el parque.
 */
class IdentificadorEspecies(json: String) {

    val catalogo: CatalogoEspecies = formato.decodeFromString(json)
    private val porId = catalogo.especies.associateBy { it.id }

    // ---------- Paso 1: mirar la foto sin lista ----------

    fun instruccionMirar(): String = buildString {
        appendLine("Eres un naturalista experto en los páramos y bosques altoandinos de Colombia.")
        appendLine("Mira la foto con atención y describe SOLO lo que realmente se ve (forma, tronco, hojas, color, pelaje, plumas).")
        appendLine("Luego di qué planta o animal es: nombre común en Colombia y nombre científico (género si no sabes la especie).")
        appendLine("Responde SOLO un JSON con esta forma exacta:")
        appendLine("""{"veo": "descripción corta", "nombre": "nombre común", "cientifico": "Género especie", "confianza": "alta" | "media" | "baja"}""")
        appendLine("Si no hay una planta o un animal, o no se distingue, usa \"nombre\": \"ninguno\". No escribas nada más.")
    }

    val preguntaMirar = "¿Qué planta o animal aparece en esta foto?"

    fun parsearObservacion(texto: String): Observacion? {
        val obj = objetoJson(texto) ?: return null
        return Observacion(
            veo = campo(obj, "veo"),
            nombre = campo(obj, "nombre"),
            cientifico = campo(obj, "cientifico"),
            confianza = confianza(obj),
        )
    }

    /** Busca la especie por lo que dijo el modelo (nombre común o científico), sin usar el modelo. */
    fun buscarPorNombre(o: Observacion): Especie? {
        val texto = " " + ExtractorSintomas.normalizar(listOfNotNull(o.nombre, o.cientifico).joinToString(" ")) + " "
        if (texto.isBlank()) return null
        // Gana el alias que aparece primero en lo que dijo el modelo; a igual posición, el más largo.
        return catalogo.especies.mapNotNull { e ->
            e.alias.map { ExtractorSintomas.normalizar(it) }
                .mapNotNull { a -> Regex("(?<![a-z])" + Regex.escape(a) + "(?![a-z])").find(texto)?.let { it.range.first to a.length } }
                .minWithOrNull(compareBy<Pair<Int, Int>> { it.first }.thenByDescending { it.second })
                ?.let { e to it }
        }.minWithOrNull(compareBy<Pair<Especie, Pair<Int, Int>>> { it.second.first }.thenByDescending { it.second.second })
            ?.first
    }

    fun dijoNinguno(o: Observacion): Boolean =
        o.nombre?.let { ExtractorSintomas.normalizar(it) in setOf("ninguno", "ninguna", "nada") } == true

    // ---------- Paso 2 (solo si el nombre no está en el catálogo): elegir de la lista en texto ----------

    fun instruccionElegir(): String = buildString {
        appendLine("Te doy la descripción de una foto tomada en el Parque Nacional Natural Los Nevados (Colombia).")
        appendLine("Elige cuál de estas especies encaja con la descripción. Solo puedes elegir de esta lista:")
        for (e in catalogo.especies) appendLine("- ${e.id} (${e.grupo}): ${e.rasgos}.")
        appendLine("Responde SOLO un JSON: {\"id\": \"id_de_la_lista\", \"confianza\": \"alta\" | \"media\" | \"baja\"}")
        appendLine("Si ninguna encaja claramente, responde {\"id\": \"ninguna\", \"confianza\": \"alta\"}. No inventes ids.")
    }

    fun mensajeElegir(o: Observacion): String =
        "Descripción: ${o.veo ?: "sin descripción"}. El observador creyó que era: ${o.nombre ?: "no sabe"} (${o.cientifico ?: "?"})."

    /** Lee la elección de la lista. Un id desconocido cuenta como "ninguna". */
    fun parsearRespuesta(texto: String): Identificacion {
        val obj = objetoJson(texto) ?: return Identificacion(null, Confianza.BAJA)
        val id = campo(obj, "id")?.lowercase()
        val conf = confianza(obj)
        val especie = porId[id]
        return if (especie == null) Identificacion(null, if (id == "ninguna") conf else Confianza.BAJA, campo(obj, "veo"))
        else Identificacion(especie, conf, campo(obj, "veo"))
    }

    // ---------- Clasificador entrenado ----------

    /**
     * Convierte las probabilidades del clasificador en una respuesta prudente:
     * - "otro" o probabilidad < [UMBRAL_MINIMO] -> no la reconoce;
     * - >= 0,70 alta, >= 0,45 media, si no baja ("Posiblemente");
     * - si la segunda especie está a menos de 0,15, se baja un nivel y se muestra como alternativa.
     */
    fun desdeClasificador(p: List<Prediccion>): Identificacion {
        val orden = p.sortedByDescending { it.probabilidad }
        val primera = orden.firstOrNull() ?: return Identificacion(null, Confianza.BAJA, via = Via.CLASIFICADOR)
        val especie = porId[primera.clase]
        if (especie == null || primera.probabilidad < UMBRAL_MINIMO) {
            return Identificacion(null, Confianza.ALTA, via = Via.CLASIFICADOR, probabilidad = primera.probabilidad)
        }
        val segunda = orden.drop(1).firstOrNull { porId[it.clase] != null }
        val cerca = segunda != null && primera.probabilidad - segunda.probabilidad < 0.15f
        var conf = when {
            primera.probabilidad >= 0.70f -> Confianza.ALTA
            primera.probabilidad >= 0.45f -> Confianza.MEDIA
            else -> Confianza.BAJA
        }
        if (cerca) conf = if (conf == Confianza.ALTA) Confianza.MEDIA else Confianza.BAJA
        return Identificacion(
            especie, conf, via = Via.CLASIFICADOR, probabilidad = primera.probabilidad,
            alternativa = if (cerca) porId[segunda!!.clase] else null,
        )
    }

    // ---------- Combinar ----------

    /** Resultado del paso 1 si basta; null si hay que pasar al paso 2. */
    fun resolverPorNombre(o: Observacion): Identificacion? {
        buscarPorNombre(o)?.let { return Identificacion(it, o.confianza, o.veo, o.nombre, Via.NOMBRE) }
        if (dijoNinguno(o)) return Identificacion(null, o.confianza, o.veo, o.nombre, Via.NOMBRE)
        return null
    }

    /**
     * Respaldo cuando el clasificador no la reconoce (o duda): lo que dijo el modelo mirando la foto.
     * - Si nombró una especie del catálogo, esa (sin confianza alta: el clasificador no estuvo de acuerdo).
     * - Si nombró otra planta o animal, se muestra como "Parece: …" fuera del catálogo revisado. No se fuerza a la
     *   lista: un chocho de páramo (Lupinus) se parecería a una puya por la vara floral y saldría mal.
     * - Si no vio nada o no se le entendió, null: queda lo del clasificador.
     */
    fun respaldoDelModelo(o: Observacion?): Identificacion? {
        if (o == null || dijoNinguno(o)) return null
        buscarPorNombre(o)?.let {
            return Identificacion(it, if (o.confianza == Confianza.ALTA) Confianza.MEDIA else o.confianza, o.veo, o.nombre, Via.NOMBRE)
        }
        // Solo se muestra un nombre de fuera si el modelo no dudó y nombró algo concreto (en la tablet dijo
        // "Pasto o planta ornamental", cientifico "Inconnu", con confianza baja: eso no sirve como pista).
        if (o.confianza == Confianza.BAJA) return null
        val nombre = o.nombre?.takeIf { n -> n.isNotBlank() && ExtractorSintomas.normalizar(n).split(Regex("[^a-z]+")).none { it in GENERICOS } }
            ?: return null
        val cientifico = o.cientifico?.takeIf { c -> ExtractorSintomas.normalizar(c).split(Regex("[^a-z]+")).none { it in GENERICOS } }
        return Identificacion(null, Confianza.BAJA, o.veo, nombre, Via.NOMBRE, cientificoModelo = cientifico, fueraDelCatalogo = true)
    }

    /**
     * Si el nombre no sirvió, el modelo elige de la lista a partir de lo que describió ([instruccionElegir]):
     * "estructura alta y cilíndrica, lanuda, blanca con tonos morados" es el chocho de páramo. Siempre "Posiblemente".
     */
    fun respaldoConLista(o: Observacion, eleccion: Identificacion): Identificacion? =
        eleccion.especie?.let { Identificacion(it, Confianza.BAJA, o.veo, o.nombre, Via.LISTA) }

    /** Une el paso 2 con lo observado. Elegir de la lista nunca da confianza alta. */
    fun combinar(o: Observacion, eleccion: Identificacion): Identificacion = eleccion.copy(
        confianza = if (eleccion.especie != null && eleccion.confianza == Confianza.ALTA) Confianza.MEDIA else eleccion.confianza,
        veo = o.veo,
        nombreModelo = o.nombre,
        via = Via.LISTA,
    )

    /** Texto que se lee en voz alta. */
    fun paraVoz(r: Identificacion): String {
        val p = partesVoz(r)
        return if (r.especie == null) p.first() else (listOf(p.first() + ".") + p.drop(1)).joinToString(" ")
    }

    /** Fragmentos que se leen en voz alta, en orden. Cada uno tiene su audio pregrabado (../../voz). */
    fun partesVoz(r: Identificacion): List<String> {
        if (r.fueraDelCatalogo) return listOf("Parece ${r.nombreModelo}, pero no está en mi lista del parque. Confírmalo con un guardaparques.")
        val e = r.especie ?: return listOf(NO_RECONOZCO)
        return listOfNotNull(r.titulo(), e.dato, e.consejos.firstOrNull())
    }

    private fun objetoJson(texto: String): JsonObject? {
        val inicio = texto.indexOf('{')
        val fin = texto.lastIndexOf('}')
        if (inicio < 0 || fin <= inicio) return null
        return runCatching { Json.parseToJsonElement(texto.substring(inicio, fin + 1)).jsonObject }.getOrNull()
    }

    private fun campo(obj: JsonObject, k: String): String? =
        runCatching { obj[k]?.jsonPrimitive?.content?.trim() }.getOrNull()?.takeIf { it.isNotEmpty() && it != "null" }

    private fun confianza(obj: JsonObject) = when (campo(obj, "confianza")?.lowercase()) {
        "alta" -> Confianza.ALTA
        "media" -> Confianza.MEDIA
        else -> Confianza.BAJA     // ausente o raro: no afirmar
    }

    companion object {
        private val formato = Json { ignoreUnknownKeys = true }
        const val UMBRAL_MINIMO = 0.25f
        /** Respuestas que no nombran nada concreto. */
        private val GENERICOS = setOf(
            "planta", "plantas", "flor", "flores", "animal", "ave", "pajaro", "arbusto", "hierba", "pasto", "ornamental",
            "desconocido", "desconocida", "inconnu", "unknown", "generico", "ninguno", "ninguna",
        )
        const val NO_RECONOZCO = "No reconozco esta especie. Pregúntale a un guardaparques."
    }
}

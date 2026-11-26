package com.guardianaltura.app.conocimiento

import com.guardianaltura.app.triage.ExtractorSintomas
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.ln

@Serializable
data class Fragmento(val id: Int, val fuente: String, val titulo: String, val texto: String)

@Serializable
private data class ArchivoFragmentos(val fragmentos: List<Fragmento>)

/** Una pregunta ya respondida de la charla; [busqueda] es con qué se buscó (en un seguimiento, con la anterior). */
data class Turno(val pregunta: String, val respuesta: String, val busqueda: String)

/** Un fragmento encontrado y qué tanto tiene que ver con la pregunta. */
data class Hallazgo(val fragmento: Fragmento, val puntaje: Double)

/**
 * Preguntas en lenguaje natural respondidas con documentos, sin internet (RAG).
 *
 * 1. [buscar]: encuentra los fragmentos de ../../conocimiento/fragmentos.json que tienen que ver con
 *    la pregunta, con BM25 (palabras en común, pesando más las raras). Sin modelo y en milisegundos.
 * 2. [instruccion] + [mensaje]: se los pasa al modelo del celular para que responda SOLO con eso.
 * Si el modelo no está, [sinModelo] muestra el fragmento más cercano tal cual.
 */
class BaseConocimiento(json: String) {

    val fragmentos: List<Fragmento> = formato.decodeFromString<ArchivoFragmentos>(json).fragmentos

    // Índice BM25 sobre fuente + título + texto.
    private val docs: List<Map<String, Int>> = fragmentos.map { f ->
        (tokens(f.titulo) + tokens(f.fuente) + tokens(f.texto)).groupingBy { it }.eachCount()
    }
    // El título dice de qué trata el fragmento: si la pregunta lo nombra, suma aparte.
    private val titulos: List<Set<String>> = fragmentos.map { tokens(it.titulo).toSet() }
    private val largos = docs.map { d -> d.values.sum() }
    private val largoMedio = largos.average()
    private val df: Map<String, Int> = docs.flatMap { it.keys }.groupingBy { it }.eachCount()

    fun buscar(pregunta: String, k: Int = 4): List<Hallazgo> {
        val q = consulta(pregunta)
        if (q.isEmpty()) return emptyList()
        val n = fragmentos.size
        return docs.indices.filter { i ->
            SOLO_SI_SE_NOMBRA[fragmentos[i].titulo]?.let { palabras -> palabras.any { it in q } } ?: true
        }.map { i ->
            val d = docs[i]
            val s = q.entries.sumOf { (t, peso) ->
                val tf = d[t] ?: return@sumOf 0.0
                val idf = ln(1 + (n - df.getValue(t) + 0.5) / (df.getValue(t) + 0.5))
                val bm25 = idf * tf * (K1 + 1) / (tf + K1 * (1 - B + B * largos[i] / largoMedio))
                peso * (bm25 + if (t in titulos[i]) PESO_TITULO * idf else 0.0)
            }
            Hallazgo(fragmentos[i], s)
        }.filter { it.puntaje > 0 }.sortedByDescending { it.puntaje }.take(k)
    }

    /**
     * Lo que se le pasa al modelo: los mejores fragmentos, sin los que quedan muy por debajo del primero
     * (meten ruido: "soroche" traía "Pisos de vegetación según la altura"). Vacío si la pregunta no es
     * del parque: el mejor fragmento cubre menos de [COBERTURA_MINIMA] de sus palabras ("¿cuánto mide
     * la torre Eiffel?" solo comparte "mide"), o cubre justo la mitad y la otra mitad son palabras que no
     * están en ningún documento ("¿cómo está el clima en Bogotá?").
     */
    fun relevantes(pregunta: String, k: Int = 4): List<Hallazgo> {
        if (tokens(pregunta).all { it in AJENAS }) return emptyList()
        if (esCompleja(pregunta)) return relevantesParaExplicar(pregunta)
        val h = buscar(pregunta, k)
        val mejor = h.firstOrNull() ?: return emptyList()
        val c = cobertura(pregunta, mejor.fragmento)
        val desconocidas = tokens(pregunta).any { t -> t !in df && SINONIMOS[t].orEmpty().none { it in df } }
        if (c < COBERTURA_MINIMA || (c <= COBERTURA_MINIMA && desconocidas)) return emptyList()
        return h.filter { it.puntaje >= RELATIVO * mejor.puntaje }
    }

    /**
     * Preguntas largas o que piden razonar ("explica…", "justifica…"). Ningún fragmento solo cubre la mitad de
     * sus 15–28 palabras, así que la regla de [relevantes] las rechazaba todas: aquí se mira lo que cubren
     * juntos los [K_EXPLICAR] mejores, y se le pasan más fragmentos al modelo.
     */
    private fun relevantesParaExplicar(pregunta: String): List<Hallazgo> {
        val h = buscar(pregunta, K_EXPLICAR)
        val mejor = h.firstOrNull() ?: return emptyList()
        if (coberturaPonderada(pregunta, h) < COBERTURA_EXPLICAR) return emptyList()
        return h.filter { it.puntaje >= RELATIVO_EXPLICAR * mejor.puntaje }
    }

    /**
     * Qué tanto de la pregunta cubren juntos los [hallazgos], pesando cada palabra por lo rara que es (idf):
     * "frailejón" o "hipotermia" pesan mucho, "funciona" o "año" casi nada, y las que no están en ningún
     * documento ("inflación", "Python") pesan como las más raras. Así "explica cómo funciona la economía…"
     * no pasa aunque comparta varias palabras comunes con los documentos.
     */
    fun coberturaPonderada(pregunta: String, hallazgos: List<Hallazgo>): Double {
        val propias = tokens(pregunta).distinct()
        if (propias.isEmpty()) return 0.0
        val n = fragmentos.size
        fun idf(t: String): Double {
            val f = (listOf(t) + SINONIMOS[t].orEmpty()).mapNotNull { df[it] }.minOrNull() ?: 0
            return ln(1 + (n - f + 0.5) / (f + 0.5))
        }
        val ds = hallazgos.map { docs[fragmentos.indexOf(it.fragmento)] }
        val total = propias.sumOf(::idf)
        val cubierto = propias.filter { t -> ds.any { d -> t in d || SINONIMOS[t].orEmpty().any { it in d } } }.sumOf(::idf)
        return cubierto / total
    }

    /**
     * Para una pregunta de seguimiento ([esSeguimiento]): busca con lo anterior y la pregunta nueva, y se queda solo
     * con los fragmentos que hablan del tema anterior. Sin ese filtro, "¿y qué come?" después de la danta traía
     * "Qué come el oso andino" y el modelo le atribuía a la danta la dieta del oso.
     */
    fun relevantesSeguimiento(busquedaAnterior: String, pregunta: String): List<Hallazgo> {
        val h = relevantes("$busquedaAnterior $pregunta")
        fun habla(x: Hallazgo, temas: Set<String>): Boolean {
            val d = docs[fragmentos.indexOf(x.fragmento)]
            return temas.any { t -> t in d || SINONIMOS[t].orEmpty().any { it in d } }
        }
        // "¿y ratones?" después de los murciélagos: la pregunta nombra un tema nuevo y manda ese.
        val nuevos = tokens(pregunta).filter { it !in ATRIBUTOS }.toSet()
        if (nuevos.isNotEmpty()) return h.filter { habla(it, nuevos) }.ifEmpty { relevantes(pregunta) }
        val temas = tokens(busquedaAnterior).filter { it !in ATRIBUTOS }.toSet()
        if (temas.isEmpty()) return h
        val delTema = h.filter { x ->
            val d = docs[fragmentos.indexOf(x.fragmento)]
            temas.any { t -> t in d || SINONIMOS[t].orEmpty().any { it in d } }
        }
        return delTema.ifEmpty { h }
    }

    /** Fracción de las palabras de la pregunta que aparecen en el fragmento (él mismo o un sinónimo). */
    fun cobertura(pregunta: String, f: Fragmento): Double {
        val propias = tokens(pregunta).distinct()
        if (propias.isEmpty()) return 0.0
        val d = docs[fragmentos.indexOf(f)]
        return propias.count { t -> t in d || SINONIMOS[t].orEmpty().any { it in d } }.toDouble() / propias.size
    }

    fun instruccion(): String = buildString {
        appendLine("Eres KumandAI, una guía amable del Parque Nacional Natural Los Nevados (Colombia).")
        appendLine("Responde en español de Colombia, de forma natural y cercana, en 2 o 3 frases cortas.")
        appendLine("Empieza directamente con la respuesta: sin saludos como \"¡Hola!\" y sin repetir la pregunta.")
        appendLine("Usa SOLO la información de los fragmentos que te doy. No inventes datos, cifras ni nombres.")
        appendLine("Si la respuesta no está en los fragmentos, dilo con sinceridad y sugiere preguntarle a un guardaparques.")
        appendLine("Si la persona cuenta síntomas de salud, dile que use la opción \"Dime qué sientes\" de la app, y en una emergencia que llame al 123.")
        appendLine("Si te doy el análisis de una foto, \"esta\", \"esto\" o \"la de la foto\" se refieren a lo que se ve en ella.")
        appendLine(CONTEXTO)
        appendLine("No menciones los números de los fragmentos ni la palabra \"fragmento\".")
    }

    /** Para [esCompleja]: más largo, y que relacione los datos en vez de repetir uno. */
    fun instruccionExplicar(): String = buildString {
        appendLine("Eres KumandAI, una guía del Parque Nacional Natural Los Nevados (Colombia).")
        appendLine("La pregunta pide razonar. Responde en español de Colombia, claro y ordenado, en 5 a 8 frases.")
        appendLine("Relaciona la información de los fragmentos para explicar causas, procesos y consecuencias, y responde cada parte de la pregunta.")
        appendLine("Empieza directamente con la respuesta, sin saludos y sin repetir la pregunta.")
        appendLine("Usa SOLO la información de los fragmentos. No inventes datos, cifras ni nombres; si falta algo, dilo.")
        appendLine("En situaciones de emergencia o salud: la seguridad de las personas va primero, no des diagnósticos ni tratamientos que no estén en los fragmentos, recuerda llamar al 123 y usar \"Dime qué sientes\" de la app, y aclara que la app no reemplaza a los equipos de rescate.")
        appendLine("Si te doy el análisis de una foto, \"esta\", \"esto\" o \"la de la foto\" se refieren a lo que se ve en ella.")
        appendLine(CONTEXTO)
        appendLine("No menciones los números de los fragmentos ni la palabra \"fragmento\".")
    }

    /** [foto]: el análisis de la foto que acaba de tomar la persona (sección de fotos), si pregunta sobre ella. */
    fun mensaje(pregunta: String, hallazgos: List<Hallazgo>, foto: String? = null, anterior: Turno? = null): String = buildString {
        if (anterior != null) {
            appendLine("Conversación anterior (solo para entender a qué se refiere la pregunta nueva):")
            appendLine("Persona: ${anterior.pregunta}")
            appendLine("KumandAI: ${anterior.respuesta.take(LARGO_RESPUESTA_ANTERIOR)}")
            appendLine()
        }
        if (foto != null) {
            appendLine("Foto que acaba de tomar la persona: $foto")
            appendLine()
        }
        appendLine("Información:")
        hallazgos.forEachIndexed { i, h ->
            appendLine("[${i + 1}] ${h.fragmento.fuente} — ${h.fragmento.titulo}: ${h.fragmento.texto}")
        }
        appendLine()
        append("Pregunta: ").append(pregunta.trim())
    }

    /** Respuesta cuando el modelo no está cargado: el fragmento más cercano. */
    fun sinModelo(hallazgos: List<Hallazgo>): String =
        hallazgos.firstOrNull()?.fragmento?.texto ?: NO_ENCONTRE

    companion object {
        const val NO_ENCONTRE = "No tengo información sobre eso. Puedo contarte sobre la fauna, la flora, los senderos, " +
            "la historia y la seguridad del Parque Los Nevados; para lo demás, pregúntale a un guardaparques."
        private const val K1 = 1.2
        private const val B = 0.75
        // Alto a propósito: "¿cuánto vive un frailejón?" debe traer la ficha del frailejón, no la de un
        // ave que "solo vive en Colombia" y "depende de los frailejones".
        private const val PESO_TITULO = 3.0
        /** Un fragmento se le pasa al modelo si su puntaje es al menos esta fracción del mejor. */
        const val RELATIVO = 0.5
        /** El mejor fragmento debe contener al menos esta fracción de las palabras de la pregunta. */
        const val COBERTURA_MINIMA = 0.5
        /** Modo explicar: fragmentos que recibe el modelo, y lo que deben cubrir de la pregunta entre todos. */
        const val K_EXPLICAR = 6
        /** Medido con [coberturaPonderada]: preguntas del jurado 0,56–1,00; "explica la economía de EE. UU.…" 0,48, "el cielo azul…" 0,44. */
        const val COBERTURA_EXPLICAR = 0.52
        const val RELATIVO_EXPLICAR = 0.35
        private const val PALABRAS_COMPLEJA = 10

        private const val CONTEXTO = "Si te doy la conversación anterior, úsala solo para entender a qué se refiere la " +
            "pregunta nueva (por ejemplo, en \"¿y cuánto pesa?\", de qué animal se habla); la respuesta sale de la información que te doy."
        /** Lo que se le pasa al modelo de la respuesta anterior: basta para saber de qué se hablaba. */
        private const val LARGO_RESPUESTA_ANTERIOR = 350

        /**
         * Palabras que preguntan por un rasgo sin decir de qué: "¿y cuánto pesa?", "¿qué come?", "¿dónde vive?".
         * Si una pregunta solo tiene de estas, es de seguimiento.
         */
        // lazy: tokens() usa VACIAS, que se declara más abajo.
        private val ATRIBUTOS: Set<String> by lazy {
            tokens(
                "pesa pesan peso mide miden tamaño come comen comida vive viven vivir edad años alto altura grande grandes " +
                "color colores reproduce reproducen cría crías habita hábitat encuentra encuentran ver veo duerme duermen " +
                "peligroso peligrosa peligrosos extinción amenazado amenazada nombre científico llama llaman hace hacen " +
                "dura duran nace nacen crece crecen sirve importante especial",
            ).toSet()
        }
        private val CONECTOR = Regex("^(y|e|pero|entonces|ademas|tambien|o sea)\\b")
        private val REFERENCIA = Regex("\\b(ese|esa|eso|esos|esas|ella|ellas|ellos|aquel|aquella|aquello|alli|ahi|alla|mismo|misma)\\b")

        /**
         * La pregunta depende de la anterior: "¿y cuánto pesa?", "¿y el puma?", "¿dónde vive esa?", "¿qué come?".
         * Entonces se busca con las dos y el modelo recibe el turno anterior. "¿Qué es el páramo?" no lo es.
         */
        fun esSeguimiento(pregunta: String): Boolean {
            val n = ExtractorSintomas.normalizar(pregunta).replace(Regex("[¿?¡!.,;:]"), " ").trim()
            val propias = tokens(pregunta)
            return CONECTOR.containsMatchIn(n) || REFERENCIA.containsMatchIn(n) ||
                propias.isEmpty() || propias.all { it in ATRIBUTOS }
        }
        private val PIDE_RAZONAR = Regex("\\b(explica|explique|explicar|justifica|justifique|analiza|compara|relaciona|diferencias? entre)\\b")

        /** Pregunta que pide razonar: larga o con "explica", "justifica", "diferencias entre"… */
        fun esCompleja(pregunta: String): Boolean =
            tokens(pregunta).distinct().size >= PALABRAS_COMPLEJA ||
                PIDE_RAZONAR.containsMatchIn(ExtractorSintomas.normalizar(pregunta))
        private val formato = Json { ignoreUnknownKeys = true }

        private val VACIAS = setOf(
            "el", "la", "los", "las", "un", "una", "unos", "unas", "de", "del", "al", "a", "y", "o", "u", "e",
            "en", "con", "por", "para", "que", "como", "es", "son", "se", "su", "sus", "lo", "le", "les", "me",
            "mi", "te", "tu", "yo", "nos", "este", "esta", "esto", "ese", "esa", "eso", "hay", "muy", "mas",
            "pero", "si", "no", "ya", "cual", "cuales", "donde", "cuando", "quien", "porque", "sobre", "entre",
            "hasta", "desde", "tiene", "tienen", "puede", "pueden", "ser", "fue", "era", "esta", "estan",
            // "nevados" no: "¿cuántos nevados son?" se quedaba sin palabras (ver PreguntasFrecuentes.NEUTRAS).
            "algo", "otro", "otra", "todo", "toda", "todos", "cada", "tambien", "asi", "parque",
            "sabes", "dime", "cuentame", "saber", "quiero", "favor", "hola",
            // Verbos de pregunta que no dicen nada del tema ("¿puedo hacer…?", "¿qué debo…?").
            "hacer", "hago", "hace", "puedo", "podemos", "debo", "debe", "deben", "debemos",
            "paso", "significa", "significado", "tener", "dar", "cuanto", "cuantos", "cuanta", "cuantas",
            "necesito", "necesita", "necesitamos", "mis", "tus",
            // Palabras de enunciado de las preguntas largas ("explica qué procesos podrían…").
            "explica", "explique", "explicar", "justifica", "justifique", "podria", "podrian", "seria", "serian",
            "deberia", "deberian", "considerando", "necesariamente", "estos", "estas", "cual", "cuales",
        )

        /**
         * Palabras que solas no hacen que una pregunta sea del parque, aunque aparezcan en los documentos con otro
         * sentido ("hoy", "hora", "restaurantes" ≈ "restauración"). Si la pregunta solo tiene de estas, no va al
         * modelo: "¿qué día es hoy?" no, pero "¿hay señal de celular?" sí (por "señal").
         */
        private val AJENAS: Set<String> = tokens(
            // No incluir palabras que solas sí son del parque: "año" (¿cuántos años tiene el parque?), "equipo".
            "hoy día días fecha hora horas mañana ayer semana " +
            "restaurante restaurantes hotel hoteles hostal almorzar almuerzo desayuno cenar comer tienda tiendas " +
            "dormir cerca lejos mejor peor favorito favorita " +
            "celular celulares teléfono cuesta cuestan precio vale valen comprar compro venden dinero plata dólar pesos " +
            "presidente gobierno política fútbol partido película películas música canción chiste " +
            "inteligencia artificial computador programa programar juego juegos"
        ).toSet()

        /**
         * Fragmentos que solo se buscan si la pregunta nombra su tema. "Animales domésticos" tiene "animales" en el
         * título y salía primero en cualquier pregunta de fauna: "dime todos los animales del parque" respondía con
         * perros y mascotas, y "animales en peligro de extinción" se quedaba sin respuesta.
         */
        private val SOLO_SI_SE_NOMBRA: Map<String, Set<String>> = mapOf(
            "Animales domésticos" to tokens("perro perros gato gatos mascota mascotas doméstico domésticos vaca vacas caballo caballos ganado").toSet(),
        )

        /** Los sinónimos valen menos que las palabras que escribió la persona. */
        private const val PESO_SINONIMO = 0.6

        /**
         * Palabras con que la gente pregunta → palabras que usan los documentos. Solo en un sentido y solo
         * para huecos reales: "¿cuándo fundaron el parque?" no encontraba "se creó en 1974".
         * Evitar palabras muy comunes (frío, altura, nieve): desordenan otras preguntas.
         */
        private val SINONIMOS: Map<String, List<String>> = listOf(
            "fundaron fundó fundado fundación fundar fundaron" to "creó creado creación",
            "anteojos" to "andino",
            "tapir" to "danta",
            "pájaro pájaros pajarito" to "ave",
            "come comen comida comer dieta" to "alimentación alimenta",
            "pierdo perdí perdido perdida extraviado extravío" to "pierdes perderse",
            "celular teléfono internet cobertura" to "señal celular",
            "llego llega llegan cómo voy acceso" to "llegar",
            "ruta caminata trekking caminar" to "sendero",
            "niño niños hijos bebé bebés" to "niños familias",
            "soroche mareo apunamiento" to "mal altura",
            "edad viejo antiguo" to "edad años",
            "tamaño mide miden grande" to "mide metros",
            "alto altos alta altas" to "altura metros",
            "precio cuesta valor pagar tarifa entrada" to "costos ingreso",
            "horario abren abre cierran" to "horarios abiertos",
            "acampar camping dormir" to "carpa noche",
            "perro perros mascota gato" to "mascotas",
            "temperatura lluvia" to "clima",
            "extinción amenazado amenazada amenaza" to "peligro amenazada",
            "ayuda rescate accidente herido" to "emergencia",
            // Si no, "¿qué animales hay?" traía primero "Animales domésticos" (tiene "animales" en el título).
            "animal animales" to "fauna mamíferos aves",
            "beber bebo potable" to "tomar",
            "pesa pesan peso pesado pesada" to "pesar kilos",
            "desorientado desorientada desorientados" to "perdido",
            "llover llueva lloviendo" to "llueve lluvia",
            "móvil conexión" to "señal",
            "ubicación" to "dónde",
            "encuentro encontramos encontrado hallé hallo" to "encuentras encontré",
            "recojo recoger recogemos" to "recógela",
            "desechos residuos plásticos plástico botellas" to "basura",
            "persona personas gente turista turistas visitante visitantes señor señora" to "alguien",
            "maltrata maltratando maltrato lastima golpea molesta molestan" to "molestando lastimando",
        ).flatMap { (de, a) -> tokens(de).map { it to tokens(a) } }
            .groupBy({ it.first }, { it.second }).mapValues { (_, l) -> l.flatten().distinct() }

        /** Palabras de la pregunta con su peso: las escritas valen 1 y sus sinónimos [PESO_SINONIMO]. */
        fun consulta(pregunta: String): Map<String, Double> {
            val propias = tokens(pregunta).distinct()
            val q = propias.associateWith { 1.0 }.toMutableMap()
            propias.flatMap { SINONIMOS[it].orEmpty() }.forEach { q.putIfAbsent(it, PESO_SINONIMO) }
            return q
        }

        /** Palabras sin tildes ni palabras vacías, con una raíz simple para unir plurales ("frailejones" = "frailejón"). */
        fun tokens(texto: String): List<String> =
            ExtractorSintomas.normalizar(texto).split(Regex("[^a-z0-9ñ]+"))
                // También el plural de una vacía: "parques", "puedes", "otros".
                .filter { it.length >= 3 && it !in VACIAS && it.removeSuffix("s") !in VACIAS }
                .map(::raiz)

        private fun raiz(p: String): String {
            val sin = when {
                p.length > 4 && p.endsWith("es") -> p.dropLast(2)
                p.length > 3 && p.endsWith("s") -> p.dropLast(1)
                else -> p
            }
            return sin.take(6)
        }
    }
}

package com.guardianaltura.app.triage

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Port a Kotlin de `triaje/motor.py`. Debe dar exactamente los mismos resultados:
 * las pruebas de `MotorTriajeTest` replican las de `triaje/test_motor.py`.
 */

@Serializable
enum class Nivel {
    // El orden define la gravedad (ordinal).
    @SerialName("sin_datos") SIN_DATOS,
    @SerialName("verde") VERDE,
    @SerialName("amarillo") AMARILLO,
    @SerialName("rojo") ROJO;

    val clave: String get() = name.lowercase()
}

@Serializable
data class Sintoma(
    val id: String,
    val nombre: String,
    val pregunta: String,
    val sinonimos: List<String> = emptyList(),
)

@Serializable
data class Minimo(val de: List<String>, val n: Int)

@Serializable
data class Condiciones(
    val cualquiera: List<String>? = null,
    val todos: List<String>? = null,
    val minimo: Minimo? = null,
    @SerialName("altitud_min_m") val altitudMinM: Double? = null,
    @SerialName("ritmo_ascenso_min_m_h") val ritmoAscensoMinMH: Double? = null,
)

@Serializable
data class Regla(
    val id: String,
    val nivel: Nivel,
    val condicion: String,
    val si: Condiciones,
    val fuente: List<String>,
)

@Serializable
data class TextoNivel(val titulo: String, val mensaje: String, val acciones: List<String>)

@Serializable private data class ArchivoSintomas(val sintomas: List<Sintoma>)
@Serializable private data class ArchivoReglas(val reglas: List<Regla>)

@Serializable
private data class ArchivoTextos(
    val aviso: String,
    val niveles: Map<String, TextoNivel>,
    val condiciones: Map<String, List<String>>,
)

data class Resultado(
    val nivel: Nivel,
    val titulo: String,
    val mensaje: String,
    val acciones: List<String>,
    val aviso: String,
    val reglas: List<String>,
    val sintomas: List<String>,
    val ignorados: List<String>,
) {
    /** Texto para leer en voz alta. */
    fun paraVoz(): String = buildString {
        append(titulo).append(". ").append(mensaje).append(" ")
        acciones.forEach { append(it).append(" ") }
        append(aviso)
    }

    /** Los mismos textos, en fragmentos: cada uno tiene su audio pregrabado (../../voz). */
    fun partesVoz(): List<String> = listOf(titulo, mensaje) + acciones + aviso
}

private val json = Json { ignoreUnknownKeys = true }

class MotorTriaje(sintomasJson: String, reglasJson: String, textosJson: String) {

    val sintomas: List<Sintoma> = json.decodeFromString<ArchivoSintomas>(sintomasJson).sintomas
    private val textos = json.decodeFromString<ArchivoTextos>(textosJson)
    val ids: Set<String> = sintomas.map { it.id }.toSet()

    // Más grave primero; sortedBy es estable, así que se respeta el orden del archivo.
    val reglas: List<Regla> = json.decodeFromString<ArchivoReglas>(reglasJson).reglas
        .sortedByDescending { it.nivel.ordinal }

    init {
        for (r in reglas) {
            require(r.nivel != Nivel.SIN_DATOS) { "${r.id}: nivel inválido" }
            val usados = (r.si.cualquiera ?: emptyList()) + (r.si.todos ?: emptyList()) +
                (r.si.minimo?.de ?: emptyList())
            val faltan = usados.toSet() - ids
            require(faltan.isEmpty()) { "${r.id}: síntomas fuera del catálogo $faltan" }
            require(r.condicion in textos.condiciones) { "${r.id}: sin textos para ${r.condicion}" }
        }
    }

    fun evaluar(
        sintomas: Collection<String>,
        altitudM: Double? = null,
        ritmoAscensoMH: Double? = null,
    ): Resultado {
        val presentes = sintomas.filter { it in ids }.toSet()
        val ignorados = sintomas.filter { it !in ids }.toSortedSet().toList()

        val cumplidas = reglas.filter { cumple(it.si, presentes, altitudM, ritmoAscensoMH) }
        val nivel = cumplidas.firstOrNull()?.nivel ?: Nivel.SIN_DATOS

        val base = textos.niveles.getValue(nivel.clave)
        val acciones = base.acciones.toMutableList()
        // Solo los consejos del nivel final: en una emergencia sobran los consejos leves.
        for (r in cumplidas.filter { it.nivel == nivel }) {
            for (a in textos.condiciones.getValue(r.condicion)) if (a !in acciones) acciones += a
        }

        return Resultado(
            nivel = nivel,
            titulo = base.titulo,
            mensaje = base.mensaje,
            acciones = acciones,
            aviso = textos.aviso,
            reglas = cumplidas.map { it.id },
            sintomas = presentes.sorted(),
            ignorados = ignorados,
        )
    }

    private fun cumple(si: Condiciones, presentes: Set<String>, altitud: Double?, ritmo: Double?): Boolean {
        si.cualquiera?.let { if (presentes.none { s -> s in it }) return false }
        si.todos?.let { if (!presentes.containsAll(it)) return false }
        si.minimo?.let { m -> if (presentes.count { it in m.de } < m.n) return false }
        // Sin GPS asumimos que sí estamos en altura (conservador).
        si.altitudMinM?.let { if (altitud != null && altitud < it) return false }
        // Sin ritmo conocido no escalamos.
        si.ritmoAscensoMinMH?.let { if (ritmo == null || ritmo < it) return false }
        return true
    }
}

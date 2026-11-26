package com.guardianaltura.app.visit

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime

/**
 * Visita registrada en la estación. Llega por el QR del check-in, con este formato
 * (ver estacion/backend/main.py):
 *   {"v":1,"codigo":"K7P2QX","sendero":"Valle de las Tumbas","regreso":"2026-11-26T14:00:00-05:00"}
 */
@Serializable
data class Visita(
    val codigo: String,
    val sendero: String,
    val regresoEpochMs: Long,
) {
    val regreso: Instant get() = Instant.ofEpochMilli(regresoEpochMs)

    companion object {
        private val CODIGO = Regex("^[2-9A-HJKMNP-Z]{6}$")

        /** Devuelve la visita o null si el QR no es de la estación. */
        fun desdeQr(texto: String): Visita? = try {
            val o = Json.parseToJsonElement(texto.trim()).jsonObject
            require(o.getValue("v").jsonPrimitive.int == 1)
            val codigo = o.getValue("codigo").jsonPrimitive.content.uppercase()
            require(CODIGO.matches(codigo))
            val sendero = o.getValue("sendero").jsonPrimitive.content
            val regreso = OffsetDateTime.parse(o.getValue("regreso").jsonPrimitive.content).toInstant()
            Visita(codigo, sendero, regreso.toEpochMilli())
        } catch (e: Exception) {
            null
        }
    }
}

enum class TipoRecordatorio(val titulo: String, val texto: String) {
    EMPEZAR_A_BAJAR(
        "Empieza a bajar",
        "Falta 1 hora para tu hora de regreso. Calcula el tiempo de bajada y no subas más.",
    ),
    HORA_DE_REGRESO(
        "Ya es tu hora de regreso",
        "Si ya saliste, haz el check-out en la estación. Si no, avisa a tu guía: el guardaparques recibirá una alerta.",
    ),
}

object Recordatorios {
    val ANTICIPACION: Duration = Duration.ofHours(1)

    /** Recordatorios que aún no han pasado, en orden. */
    fun pendientes(v: Visita, ahora: Instant): List<Pair<TipoRecordatorio, Instant>> =
        listOf(
            TipoRecordatorio.EMPEZAR_A_BAJAR to v.regreso.minus(ANTICIPACION),
            TipoRecordatorio.HORA_DE_REGRESO to v.regreso,
        ).filter { it.second.isAfter(ahora) }

    /** "en 2 h 10 min", "hace 15 min" */
    fun tiempoRestante(v: Visita, ahora: Instant): String {
        val d = Duration.between(ahora, v.regreso)
        val min = Math.abs(d.toMinutes())
        val txt = if (min >= 60) "${min / 60} h ${min % 60} min" else "$min min"
        return if (d.isNegative) "hace $txt" else "en $txt"
    }
}

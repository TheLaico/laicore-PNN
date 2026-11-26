package com.guardianaltura.app.location

import kotlinx.serialization.Serializable

@Serializable
data class Muestra(val tiempoMs: Long, val altitudM: Double)

/**
 * Altitud actual y ritmo de ascenso a partir de lecturas del GPS.
 *
 * - Altitud actual: mediana de las últimas [suavizado] lecturas (el GPS mide la altura con ±10–30 m de error).
 * - Ritmo (m/h): ganancia desde la lectura más antigua de la ventana ([ventanaMs], 3 h por defecto)
 *   dividida por el tiempo transcurrido. Si hay menos de [spanMinimoMs] (15 min) de historia, es null:
 *   con poco tiempo, el error del GPS se vuelve un ritmo falso.
 *
 * En el Nevado del Ruiz mucha gente sube en carro de ~2.100 m a más de 4.000 m en un par de horas:
 * ese es justamente el ascenso rápido que interesa detectar.
 */
class CalculadoraAscenso(
    private val ventanaMs: Long = 3 * HORA,
    private val spanMinimoMs: Long = 15 * MINUTO,
    private val suavizado: Int = 3,
) {
    private val muestras = ArrayDeque<Muestra>()

    val historial: List<Muestra> get() = muestras.toList()

    fun agregar(m: Muestra) {
        // Ignorar lecturas fuera de orden (p. ej. restauradas de un historial viejo).
        if (muestras.isNotEmpty() && m.tiempoMs <= muestras.last().tiempoMs) return
        muestras.addLast(m)
        podar(m.tiempoMs)
    }

    fun limpiar() = muestras.clear()

    fun altitudActual(): Double? {
        if (muestras.isEmpty()) return null
        val ultimas = muestras.takeLast(suavizado).map { it.altitudM }.sorted()
        return ultimas[ultimas.size / 2]
    }

    fun ritmoMH(ahoraMs: Long): Double? {
        podar(ahoraMs)
        if (muestras.size < 2 || muestras.last().tiempoMs - muestras.first().tiempoMs < spanMinimoMs) return null
        // Mediana del grupo inicial vs. mediana del grupo final, cada una con su propio tiempo:
        // suaviza el ruido sin el retraso que sesgaría el ritmo hacia abajo.
        val k = minOf(suavizado, muestras.size / 2)
        val (t0, a0) = mediana(muestras.take(k))
        val (t1, a1) = mediana(muestras.takeLast(k))
        return (a1 - a0) / ((t1 - t0) / HORA)
    }

    private fun mediana(grupo: List<Muestra>): Pair<Double, Double> {
        fun med(v: List<Double>): Double {
            val s = v.sorted()
            return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
        }
        return med(grupo.map { it.tiempoMs.toDouble() }) to med(grupo.map { it.altitudM })
    }

    private fun podar(ahoraMs: Long) {
        while (muestras.isNotEmpty() && ahoraMs - muestras.first().tiempoMs > ventanaMs) muestras.removeFirst()
    }

    companion object {
        const val MINUTO = 60_000L
        const val HORA = 60 * MINUTO
    }
}

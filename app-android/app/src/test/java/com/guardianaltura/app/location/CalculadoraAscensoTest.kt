package com.guardianaltura.app.location

import com.guardianaltura.app.location.CalculadoraAscenso.Companion.HORA
import com.guardianaltura.app.location.CalculadoraAscenso.Companion.MINUTO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalculadoraAscensoTest {

    @Test fun sinLecturasNoHayDatos() {
        val c = CalculadoraAscenso()
        assertNull(c.altitudActual())
        assertNull(c.ritmoMH(0))
    }

    @Test fun altitudEsLaMedianaDeLasUltimasLecturas() {
        val c = CalculadoraAscenso()
        c.agregar(Muestra(0, 4000.0))
        c.agregar(Muestra(MINUTO, 4300.0)) // salto falso del GPS
        c.agregar(Muestra(2 * MINUTO, 4010.0))
        assertEquals(4010.0, c.altitudActual()!!, 0.1)
    }

    @Test fun pocoTiempoDeHistoriaNoDaRitmo() {
        val c = CalculadoraAscenso()
        c.agregar(Muestra(0, 4000.0))
        c.agregar(Muestra(10 * MINUTO, 4100.0))
        assertNull(c.ritmoMH(10 * MINUTO))
    }

    @Test fun subidaEnCarroEsRapida() {
        // Manizales (2.150 m) → Valle de las Tumbas (4.250 m) en 2 horas.
        val c = CalculadoraAscenso()
        for (i in 0..8) c.agregar(Muestra(i * 15 * MINUTO, 2150.0 + i * 262.5))
        assertEquals(1050.0, c.ritmoMH(2 * HORA)!!, 1.0)
    }

    @Test fun caminataLentaEsLenta() {
        val c = CalculadoraAscenso()
        for (i in 0..4) c.agregar(Muestra(i * 15 * MINUTO, 4000.0 + i * 50.0))
        assertEquals(200.0, c.ritmoMH(HORA)!!, 1.0)
    }

    @Test fun bajarDaRitmoNegativo() {
        val c = CalculadoraAscenso()
        c.agregar(Muestra(0, 4500.0))
        c.agregar(Muestra(HORA, 4000.0))
        assertEquals(-500.0, c.ritmoMH(HORA)!!, 1.0)
    }

    @Test fun lecturasViejasSalenDeLaVentana() {
        val c = CalculadoraAscenso()
        c.agregar(Muestra(0, 2000.0))           // hace más de 3 h: no cuenta
        c.agregar(Muestra(4 * HORA, 4000.0))
        c.agregar(Muestra(5 * HORA, 4100.0))
        assertEquals(100.0, c.ritmoMH(5 * HORA)!!, 1.0)
    }

    @Test fun lecturasFueraDeOrdenSeIgnoran() {
        val c = CalculadoraAscenso()
        c.agregar(Muestra(HORA, 4000.0))
        c.agregar(Muestra(0, 1000.0))
        assertEquals(1, c.historial.size)
    }
}

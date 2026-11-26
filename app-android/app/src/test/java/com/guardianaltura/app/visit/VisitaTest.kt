package com.guardianaltura.app.visit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class VisitaTest {

    // Copiado del QR que genera la estación (estacion/README.md).
    private val qr = """{"v":1,"codigo":"K7P2QX","sendero":"Valle de las Tumbas","regreso":"2026-11-26T14:00:00-05:00"}"""
    private val regresoUtc = Instant.parse("2026-11-26T19:00:00Z")

    @Test fun leeElQrDeLaEstacion() {
        val v = Visita.desdeQr(qr)!!
        assertEquals("K7P2QX", v.codigo)
        assertEquals("Valle de las Tumbas", v.sendero)
        assertEquals(regresoUtc, v.regreso)
    }

    @Test fun rechazaQrAjenos() {
        assertNull(Visita.desdeQr("https://ejemplo.com"))
        assertNull(Visita.desdeQr("""{"v":2,"codigo":"K7P2QX","sendero":"x","regreso":"2026-11-26T14:00:00-05:00"}"""))
        assertNull(Visita.desdeQr("""{"v":1,"codigo":"K7P2Q0","sendero":"x","regreso":"2026-11-26T14:00:00-05:00"}"""))
        assertNull(Visita.desdeQr("""{"v":1,"codigo":"K7P2QX","sendero":"x","regreso":"mañana"}"""))
    }

    @Test fun codigoEnMinusculasSeAcepta() = assertNotNull(Visita.desdeQr(qr.replace("K7P2QX", "k7p2qx")))

    @Test fun recordatoriosAntesDeLaHora() {
        val v = Visita.desdeQr(qr)!!
        val r = Recordatorios.pendientes(v, Instant.parse("2026-11-26T13:00:00Z"))
        assertEquals(listOf(TipoRecordatorio.EMPEZAR_A_BAJAR, TipoRecordatorio.HORA_DE_REGRESO), r.map { it.first })
        assertEquals(Instant.parse("2026-11-26T18:00:00Z"), r[0].second)
    }

    @Test fun soloQuedaElDeRegresoEnLaUltimaHora() {
        val v = Visita.desdeQr(qr)!!
        val r = Recordatorios.pendientes(v, Instant.parse("2026-11-26T18:30:00Z"))
        assertEquals(listOf(TipoRecordatorio.HORA_DE_REGRESO), r.map { it.first })
    }

    @Test fun tiempoRestante() {
        val v = Visita.desdeQr(qr)!!
        assertEquals("en 2 h 10 min", Recordatorios.tiempoRestante(v, Instant.parse("2026-11-26T16:50:00Z")))
        assertEquals("hace 15 min", Recordatorios.tiempoRestante(v, Instant.parse("2026-11-26T19:15:00Z")))
    }
}

package com.oficial.gemini.ui

import com.oficial.gemini.companion.Puente
import com.oficial.gemini.companion.RemoteWatchSettings
import com.oficial.gemini.puente.Activacion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModeloTest {
    private val listo = Estado(reloj = Reloj.LISTO, puente = Puente.ACTIVO, gemini = true, duet = true, vinculado = true)

    @Test fun elTitularDiceLoPrimeroQueFalta() {
        assertEquals("Todo listo", titular(listo).titulo)
        assertEquals(Remedio.ACTIVAR, titular(listo.copy(puente = Puente.APAGADO)).remedio)
        assertEquals(Remedio.ACTIVAR, titular(listo.copy(puente = Puente.OTRA_VERSION)).remedio)
        assertEquals("sin reloj, activar el puente no sirve todavía", Remedio.BUSCAR, titular(listo.copy(reloj = Reloj.LEJOS, puente = Puente.APAGADO)).remedio)
        for (reloj in listOf(Reloj.SIN_RESPUESTA, Reloj.SIN_WEAR)) assertEquals(Remedio.BUSCAR, titular(listo.copy(reloj = reloj)).remedio)
    }

    @Test fun elPuenteSiempreDiceQueLeFalta() {
        val apagado = listo.copy(puente = Puente.APAGADO)
        assertEquals(Remedio.VINCULAR, titular(apagado.copy(vinculado = false)).remedio)
        assertEquals("con la clave olvidada, repetir no sirve", Remedio.VINCULAR, titular(apagado.copy(falloPuente = Activacion.RECHAZADA)).remedio)
        assertEquals(Remedio.NINGUNO, titular(apagado.copy(activando = true)).remedio)
        for (f in Activacion.entries - Activacion.ACTIVO) { assertTrue(f.name, explicar(f).isNotBlank()); assertTrue(f.name, f.reloj.isNotBlank()) }
        for (f in Activacion.entries.filter { it != Activacion.ACTIVO && it != Activacion.RECHAZADA }) assertEquals(explicar(f), titular(apagado.copy(falloPuente = f)).detalle)
        assertEquals("se ve aunque falte el reloj", "Apagado", textoPuente(apagado.copy(reloj = Reloj.LEJOS)))
    }

    @Test fun noDiceQueEstaListoSinHaberloComprobado() {
        for (e in listOf(Estado(), listo.copy(puente = Puente.COMPROBANDO), listo.copy(reloj = Reloj.COMPROBANDO))) assertEquals("Comprobando…", titular(e).titulo)
    }

    @Test fun soloNombraLosAsistentesInstalados() {
        assertTrue("desliza hasta Duet y habla" in titular(listo.copy(gemini = false)).detalle)
        assertEquals("Falta un asistente", titular(listo.copy(gemini = false, duet = false)).titulo)
    }

    @Test fun nombresDeModelo() {
        assertEquals("3.5 Flash-Lite", nombreModelo("gemini-3.5-flash-lite")); assertEquals("3.8 Flash", nombreModelo("gemini-3.8-flash"))
        assertEquals("gemini-exp-1206", nombreModelo("gemini-exp-1206")); assertEquals("gemini-3.8-pro-preview-09", nombreModelo("gemini-3.8-pro-preview-09"))
        assertEquals("3.5 Flash-Lite y, si falla, 3.1", cadenaAutomatica(listOf("gemini-3.5-flash-lite", "gemini-3.1-flash-lite")))
        assertEquals("3.5 Flash-Lite", cadenaAutomatica(listOf("gemini-3.5-flash-lite")))
        assertEquals("3.5 Flash-Lite y, si falla, 3.1 Flash", cadenaAutomatica(listOf("gemini-3.5-flash-lite", "gemini-3.1-flash")))
    }

    @Test fun elMesDelConsumoSaleDelReloj() {
        val c = Consumo("2026-11  ·  ≈ USD 0.0312\n3.4 min Live  ·  12,345 tokens  ·  0 rondas sin tarifa")
        assertEquals("Consumo de noviembre", c.titulo)
        assertEquals(listOf("≈ USD 0.0312", "3.4 min Live", "12,345 tokens", "0 rondas sin tarifa"), c.datos)
        assertEquals("Consumo", Consumo("").titulo); assertTrue(Consumo("").datos.isEmpty())
        assertEquals("un formato nuevo se enseña tal cual", listOf("Sin uso"), Consumo("Sin uso").datos)
    }

    @Test fun vozYClave() {
        val a = RemoteWatchSettings(availableVoices = listOf("uno", "dos"))
        assertEquals("La del sistema", textoVoz(a)); assertEquals("Voz 2 del reloj", textoVoz(a.copy(voiceName = "dos"))); assertEquals("tres", textoVoz(a.copy(voiceName = "tres")))
        assertEquals("sin noticias del reloj no se afirma nada de él", "Guardada en el teléfono", textoClave(true, null))
        assertEquals("Sin configurar", textoClave(false, false)); assertEquals("1,25×", textoVelocidad(1.25f)); assertEquals("10 %", textoVolumen(.1f))
    }
}

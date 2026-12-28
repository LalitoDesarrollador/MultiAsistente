package com.oficial.gemini.ui

import com.oficial.gemini.companion.Puente
import com.oficial.gemini.companion.RemoteWatchSettings
import com.oficial.gemini.core.idioma.Idioma
import com.oficial.gemini.core.idioma.traducir
import com.oficial.gemini.puente.Activacion
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModeloTest {
    private val listo = Estado(reloj = Reloj.LISTO, puente = Puente.ACTIVO, gemini = true, duet = true, vinculado = true)

    @After fun volver() = Idioma.poner(Idioma.ES)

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
        for (f in Activacion.entries - setOf(Activacion.ACTIVO, Activacion.OCUPADO)) { assertTrue(f.name, explicar(f).isNotBlank()); assertTrue(f.name, f.reloj.isNotBlank()) }
        for (f in Activacion.entries.filter { it != Activacion.ACTIVO && it != Activacion.OCUPADO && it != Activacion.RECHAZADA }) assertEquals(explicar(f), titular(apagado.copy(falloPuente = f)).detalle)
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

    /** Lo que decide en español tiene que verse entero en inglés, sea cual sea el estado. */
    @Test fun enInglesNoQuedaNadaEnEspanol() {
        Idioma.poner(Idioma.EN)
        val estados = Reloj.entries.flatMap { reloj -> Puente.entries.flatMap { puente -> (Activacion.entries + null).flatMap { fallo -> listOf(true, false).flatMap { vinculado ->
            listOf(true, false).flatMap { activando -> listOf(true, false).map { gemini -> listo.copy(reloj = reloj, puente = puente, falloPuente = fallo, vinculado = vinculado, activando = activando, gemini = gemini) } }
        } } } }
        val claves = listOf(true, false).flatMap { t -> listOf(true, false, null).map { textoClave(t, it) } }
        val textos = estados.flatMap { e -> titular(e).let { listOf(it.titulo, it.detalle) } + textoPuente(e) } + Activacion.entries.flatMap { listOf(it.reloj, explicar(it)) } +
            claves + claves.map { it.replace("Guardada", "Guardada y cifrada") } + estados.filter { !it.gemini }.map { titular(it.copy(duet = false)).titulo }
        for (es in textos.toSet() - "") assertTrue(es, traducir(es) != es)
        assertEquals("On the watch, swipe to Gemini or Duet and talk.", traducir(titular(listo).detalle))
        val c = Consumo("2026-11  ·  ≈ USD 0.0312\n3.4 min Live  ·  12,345 tokens  ·  2 rondas sin tarifa")
        assertEquals("Usage in November", c.titulo); assertEquals("2 rounds without a price", traducir(c.datos.last()))
        assertEquals("1.25×", textoVelocidad(1.25f))
        assertEquals("3.5 Flash-Lite and, if it fails, 3.1", cadenaAutomatica(listOf("gemini-3.5-flash-lite", "gemini-3.1-flash-lite")))
    }
}

package com.oficial.gemini.core.dibujo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PulsoTest {
    private fun Pulso.durante(modo: Modo, voz: Float, segundos: Float): Boolean {
        var vivo = true
        repeat((segundos * 30).toInt()) { vivo = avanzar(modo, voz, 1 / 30f) }
        return vivo
    }

    @Test fun enPausaLosHilosSeJuntanYDejanDeMoverse() {
        val p = Pulso(Modo.ESCUCHA)
        assertFalse("en pausa no debe seguir pidiendo cuadros", p.durante(Modo.PAUSA, 1f, 3f))
        assertEquals(Modo.PAUSA.tension, p.tension, .01f)
        assertEquals("la voz no cuenta en pausa", 0f, p.nivel, .01f)
        val t = p.t; p.avanzar(Modo.PAUSA, 1f, 1f); assertEquals(t, p.t, .03f)
    }

    @Test fun elErrorSeQuedaQuieto() {
        val p = Pulso(Modo.CONECTANDO)
        assertFalse(p.durante(Modo.ERROR, 0f, 3f))
        assertTrue(p.error); assertEquals(1f, p.trazo, 0f)
    }

    @Test fun siguePidiendoCuadrosMientrasHayAlgoVivo() {
        for (m in Modo.entries) if (m.vel > 0) assertTrue(m.name, Pulso().durante(m, .5f, 5f))
    }

    @Test fun laVozAbreRapidoYSeApagaDespacio() {
        val p = Pulso(Modo.ESCUCHA)
        p.avanzar(Modo.ESCUCHA, 1f, .04f); val sube = p.nivel
        repeat(60) { p.avanzar(Modo.ESCUCHA, 1f, .04f) }
        p.avanzar(Modo.ESCUCHA, 0f, .04f); val baja = 1f - p.nivel
        assertTrue("sube $sube, baja $baja", sube > baja * 1.8f)
        assertTrue(p.nivel in 0f..1f)
    }

    @Test fun unCuadroMuyLargoNoSeDesborda() {
        val p = Pulso(Modo.REPOSO); p.avanzar(Modo.RESPONDE, 5f, 10f)
        assertTrue(p.nivel in 0f..1f && p.tension in 0f..1f && p.luz in 0f..1f && p.trazo in 0f..1f)
    }

    @Test fun solosReconectandoSeCortaElHilo() = Modo.entries.forEach { m ->
        val p = Pulso(); p.avanzar(m, 0f, .1f); assertEquals(m.name, m == Modo.RECONECTANDO, p.corte)
    }
}

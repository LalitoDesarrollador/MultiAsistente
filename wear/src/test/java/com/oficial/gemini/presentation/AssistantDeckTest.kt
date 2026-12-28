package com.oficial.gemini.presentation

import org.junit.Assert.assertEquals
import org.junit.Test

class AssistantDeckTest {
    private fun suelta(posicion: Float, velocidad: Float = 0f) = paginaAlSoltar(posicion, velocidad, 800f, 3)

    @Test fun unToqueQueResbalaNoCambiaDeEsfera() {
        assertEquals(1, suelta(1.05f)); assertEquals(1, suelta(.95f, 300f)); assertEquals(0, suelta(.02f, -300f)); assertEquals(2, suelta(1.95f, 799f))
    }

    @Test fun unGestoRapidoPasaSoloALaSiguiente() {
        assertEquals(2, suelta(1.2f, -900f)); assertEquals(0, suelta(.8f, 900f))
        assertEquals("aunque ya pasara de la mitad", 2, suelta(1.7f, -900f)); assertEquals(1, suelta(1.7f, 900f))
        assertEquals("no hay más esferas", 2, suelta(2f, -5000f)); assertEquals(0, suelta(0f, 5000f))
    }

    @Test fun unGestoLentoVaALaMasCercana() { assertEquals(2, suelta(1.6f)); assertEquals(1, suelta(1.4f)); assertEquals(0, suelta(.4f)) }
}

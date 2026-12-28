package com.oficial.gemini.proxy

import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherDescriptionTest {
    @Test
    fun mapsRepresentativeWmoCodes() {
        assertEquals("cielo despejado", weatherDescription(0))
        assertEquals("niebla", weatherDescription(45))
        assertEquals("lluvia", weatherDescription(63))
        assertEquals("tormenta eléctrica", weatherDescription(95))
        assertEquals("condiciones variables", weatherDescription(-1))
    }
}

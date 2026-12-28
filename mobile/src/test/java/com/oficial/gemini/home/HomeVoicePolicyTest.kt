package com.oficial.gemini.home

import org.junit.Assert.*
import org.junit.Test

class HomeVoicePolicyTest {
    private val devices = listOf(HomeTarget("1", "Sala", "light"), HomeTarget("2", "Cocina", "plug"), HomeTarget("3", "Pantalla", "tv"))
    @Test fun genericTypeSelectsCorrectDevice() {
        assertEquals("1", selectHomeTargets("la luz", "on", devices).single().id)
        assertEquals("3", selectHomeTargets("televisión", "volume", devices).single().id)
        assertEquals("2", selectHomeTargets("enchufe", "off", devices).single().id)
    }
    @Test fun duplicateDevicesRemainAmbiguous() {
        val two = devices + HomeTarget("4", "Sala", "light")
        assertEquals(2, selectHomeTargets("luz", "on", two).size)
        assertEquals(2, selectHomeTargets("Sala", "on", two).size)
    }
    @Test fun preciseNamesAndAccentsWork() {
        assertEquals("1", selectHomeTargets("luz de la SALA", "color", devices).single().id)
        assertEquals("3", selectHomeTargets("televisión Pantalla", "on", devices).single().id)
    }
    @Test fun noFuzzyMatchOrWrongDeviceType() {
        listOf("tv cocina", "luz Cocina", "Sal", "luz de la sala y cocina").forEach {
            assertTrue(it, selectHomeTargets(it, "on", devices).isEmpty())
        }
        assertTrue(selectHomeTargets("Sala", "volume", devices).isEmpty())
        assertTrue(selectHomeTargets("Pantalla", "brightness", devices).isEmpty())
    }
    @Test fun percentagesRespectActualCapabilityRange() {
        assertEquals(127, homePercentToLevel(50, 0, 254))
        assertEquals(50, homePercentToLevel(50, 0, 100))
        assertEquals(229, homePercentToLevel(90, 1, 254))
        assertEquals(1, homePercentToLevel(0, 1, 254))
        assertEquals(254, homePercentToLevel(100, 1, 254))
    }
    @Test fun invalidPercentagesAndRangesFail() {
        assertThrows(IllegalArgumentException::class.java) { homePercentToLevel(101, 0, 254) }
        assertThrows(IllegalArgumentException::class.java) { homePercentToLevel(50, 100, 10) }
    }
    @Test fun supportedColorsHaveValidRgbAndHue() {
        (com.oficial.gemini.core.proxy.HomeVoiceRouter.colors - com.oficial.gemini.core.proxy.HomeVoiceRouter.whiteKelvins.keys).forEach {
            val color = homeColor(it)!!
            assertTrue(color.red in 0..255 && color.green in 0..255 && color.blue in 0..255)
            assertTrue(color.hue in 0..254 && color.saturation in 0..254)
        }
        assertNull(homeColor("blanco"))
        assertNull(homeColor("inexistente"))
    }
    @Test fun whitesUseTemperatureNotRgbAndRespectBounds() {
        assertEquals(370, whiteMireds("blanco cálido", null, null))
        assertEquals(250, whiteMireds("blanco", null, null))
        assertEquals(154, whiteMireds("blanco frío", null, null))
        assertEquals(300, whiteMireds("blanco cálido", 200, 300))
        assertNull(whiteMireds("rosa", null, null))
        assertThrows(IllegalArgumentException::class.java) { whiteMireds("blanco", 400, 200) }
    }

    @Test fun entiendeElTipoEnIngles() {
        val casa = listOf(HomeTarget("a", "Kitchen", "light"), HomeTarget("b", "Kitchen", "plug"), HomeTarget("c", "Bedroom", "tv"))
        assertEquals("a", selectHomeTargets("the light", "on", casa).single().id); assertEquals("a", selectHomeTargets("kitchen light", "on", casa).single().id)
        assertEquals("a", selectHomeTargets("light in the kitchen", "on", casa).single().id); assertEquals("b", selectHomeTargets("outlet", "off", casa).single().id)
        assertEquals("c", selectHomeTargets("bedroom TV", "volume", casa).single().id); assertTrue(selectHomeTargets("garage light", "on", casa).isEmpty())
    }
}

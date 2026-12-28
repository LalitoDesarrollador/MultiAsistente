package com.oficial.gemini.home

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeDeviceInventoryTest {
    private fun device(id: String, name: String = "Mismo nombre") =
        HomeDeviceSummary(id, name, "Dispositivo de Google Home", "Conexión desconocida")

    @Test fun devicesWithoutToolsAreNeverDiscarded() {
        val all = listOf(device("light"), device("plug"), device("tv"))
        assertEquals(listOf("plug", "tv"), devicesWithoutLightControls(all, setOf("light")).map { it.id })
    }
    @Test fun duplicateNamesRemainSeparateDevices() {
        val all = listOf(device("a"), device("b"))
        assertEquals(all, devicesWithoutLightControls(all, emptySet()))
    }
    @Test fun delayedOrUnavailableLightControlsStillShowAllDevices() {
        val all = listOf(device("a"), device("b"), device("c"))
        assertEquals(all, devicesWithoutLightControls(all, emptySet()))
    }
    @Test fun revokedOrEmptyInventoryHasNoStaleDevices() {
        assertEquals(emptyList<HomeDeviceSummary>(), devicesWithoutLightControls(emptyList(), setOf("old")))
    }
}

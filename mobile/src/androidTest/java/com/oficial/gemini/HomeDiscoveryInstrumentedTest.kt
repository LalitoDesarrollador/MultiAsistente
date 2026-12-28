package com.oficial.gemini

import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import com.google.home.PermissionsState
import com.oficial.gemini.home.GoogleHomeRepository
import com.oficial.gemini.home.summarizeHomeDevice
import com.oficial.gemini.home.devicesWithoutLightControls
import com.oficial.gemini.home.HomeVoiceExecutor
import org.junit.Assert.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Test

/** Read-only diagnosis: no device names, IDs, tokens or commands in the output. */
class HomeDiscoveryInstrumentedTest {
    @Test fun summarizeAuthorizedDeviceTypesWithoutSendingCommands() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        fun report(text: String) = instrumentation.sendStatus(0, Bundle().apply {
            putString("stream", "HOME_DISCOVERY $text\n")
        })
        val home = GoogleHomeRepository.client(instrumentation.targetContext)
        val permission = withTimeout(20_000) {
            home.hasPermissions().first { it != PermissionsState.PERMISSIONS_STATE_UNINITIALIZED }
        }
        report("permission=$permission")
        if (permission != PermissionsState.GRANTED) return@runBlocking
        val devices = withTimeout(20_000) { home.devices().first { it.isNotEmpty() } }
        report("devices=${devices.size}")
        val inventory = devices.map(::summarizeHomeDevice)
        val endpoints = withTimeout(20_000) { HomeVoiceExecutor.endpoints(devices) }
        endpoints.forEach { endpoint ->
            report("temperatureMinMireds=${endpoint.color?.colorTempPhysicalMinMireds} temperatureMaxMireds=${endpoint.color?.colorTempPhysicalMaxMireds}")
            report("colorCapabilities temperature=${endpoint.color?.supports(com.google.home.matter.standard.ColorControl.Command.MoveToColorTemperature)} " +
                "hueSat=${endpoint.color?.supports(com.google.home.matter.standard.ColorControl.Command.MoveToHueAndSaturation)} " +
                "rgb=${endpoint.rgb?.supports(com.google.home.google.ExtendedColorControl.Command.MoveToColorRgb)} " +
                "hsv=${endpoint.rgb?.supports(com.google.home.google.ExtendedColorControl.Command.MoveToColorHsv)}")
            report("kind=${endpoint.kind} supported=${listOf("on", "off", "brightness", "color", "volume").filter(endpoint::supports)} " +
                "levelMin=${endpoint.level?.minLevel} levelMax=${endpoint.level?.maxLevel}")
        }
        report("inventory=${inventory.size} categories=${inventory.map { it.category }.sorted()}")
        for ((index, device) in devices.withIndex()) {
            val types = withTimeoutOrNull(5_000) { device.types().first() }
            report("deviceIndex=$index types=${types?.map { it.javaClass.simpleName }?.sorted()} " +
                "parts=${types?.map { it.metadata.partId }?.distinct()?.size} " +
                "primaryTypes=${types?.count { it.metadata.isPrimaryType }}")
            types?.forEach { type ->
                report("type=${type.javaClass.simpleName} traits=${type.traits().map { it.javaClass.simpleName }}")
                type.traits().filterIsInstance<com.google.home.matter.standard.LevelControl>().forEach { level ->
                    report("levelCommands move=${level.supports(com.google.home.matter.standard.LevelControl.Command.MoveToLevel)} " +
                        "moveWithOnOff=${level.supports(com.google.home.matter.standard.LevelControl.Command.MoveToLevelWithOnOff)}")
                }
            }
        }
        val expectedLight = inventory.any { it.category == "Luz" }
        val visible = withTimeoutOrNull(10_000) {
            GoogleHomeRepository.lights(devices).first { !expectedLight || it.isNotEmpty() }
        }
        report("visibleLights=${visible?.size}")
        requireNotNull(visible) { "Light discovery timed out" }
        val otherDevices = devicesWithoutLightControls(inventory, visible.map { it.deviceId }.toSet())
        report("otherVisibleDevices=${otherDevices.size}")
        assertEquals(devices.size, otherDevices.size + visible.map { it.deviceId }.distinct().size)
    }
}

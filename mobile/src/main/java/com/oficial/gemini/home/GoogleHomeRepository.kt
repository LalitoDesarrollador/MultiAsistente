package com.oficial.gemini.home

import android.content.Context
import com.google.home.FactoryRegistry
import com.google.home.Home
import com.google.home.HomeClient
import com.google.home.HomeConfig
import com.google.home.HomeDevice
import com.google.home.PermissionsState
import com.google.home.matter.standard.ColorTemperatureLightDevice
import com.google.home.matter.standard.DimmableLightDevice
import com.google.home.matter.standard.ExtendedColorLightDevice
import com.google.home.matter.standard.OnOff
import com.google.home.matter.standard.OnOffLightDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.CancellationException

/** Lazy singleton used only by the Home screen and explicit Home voice commands. */
internal object GoogleHomeRepository {
    private var instance: HomeClient? = null

    @Synchronized
    fun client(context: Context): HomeClient = instance ?: Home.getClient(
        context.applicationContext,
        HomeConfig(
            coroutineContext = Dispatchers.IO,
            factoryRegistry = FactoryRegistry(
                traits = listOf(OnOff, com.google.home.matter.standard.LevelControl,
                    com.google.home.matter.standard.ColorControl, com.google.home.google.ExtendedColorControl,
                    com.google.home.google.Volume),
                types = listOf(OnOffLightDevice, DimmableLightDevice,
                    ColorTemperatureLightDevice, ExtendedColorLightDevice,
                    com.google.home.google.GoogleTVDevice, com.google.home.matter.standard.OnOffPluginUnitDevice,
                    com.google.home.matter.standard.DimmablePlugInUnitDevice),
            ),
        ),
    ).also { instance = it }

    fun lights(devices: Set<HomeDevice>): Flow<List<HomeLight>> {
        val flows = devices.filter { device ->
            device.has(OnOffLightDevice) || device.has(DimmableLightDevice) ||
                device.has(ColorTemperatureLightDevice) || device.has(ExtendedColorLightDevice)
        }.map { device ->
            device.types().map { types ->
                val candidates = types.mapNotNull { type ->
                    val controlAndPriority = when (type) {
                        is OnOffLightDevice -> type.standardTraits.onOff?.let { it to 0 }
                        is DimmableLightDevice -> type.standardTraits.onOff?.let { it to 1 }
                        is ColorTemperatureLightDevice -> type.standardTraits.onOff?.let { it to 2 }
                        is ExtendedColorLightDevice -> type.standardTraits.onOff?.let { it to 3 }
                        else -> null
                    } ?: return@mapNotNull null
                    val (control, priority) = controlAndPriority
                    val partId = lightEndpointKey(type.metadata.partId, type.metadata.isPrimaryType)
                        ?: return@mapNotNull null
                    LightEndpoint(partId, priority, HomeLight(
                        id = "${device.id}:${partId.length}:$partId",
                        deviceId = device.id.toString(),
                        name = if (type.metadata.isPrimaryType) device.name
                            else type.metadata.name.ifBlank { device.name },
                        isOn = control.onOff,
                        canTurnOn = control.supports(OnOff.Command.On),
                        canTurnOff = control.supports(OnOff.Command.Off),
                        control = control,
                    ))
                }
                selectLightEndpoints(candidates)
            }.onStart {
                emit(emptyList())
            }.catch { error ->
                if (error is CancellationException) throw error
                // Keep the remaining devices visible if one device cannot expose its controls.
                emit(emptyList())
            }
        }
        return if (flows.isEmpty()) kotlinx.coroutines.flow.flowOf(emptyList())
        else combine(flows) { values -> values.flatMap { it }.sortedBy { it.name.lowercase() } }
    }

    suspend fun setPower(client: HomeClient, light: HomeLight, on: Boolean): HomeCommandResult =
        executeHomeCommand(
            authorized = {
                client.hasPermissions().first {
                    it != PermissionsState.PERMISSIONS_STATE_UNINITIALIZED
                } == PermissionsState.GRANTED
            },
            supported = if (on) light.canTurnOn else light.canTurnOff,
            send = { if (on) light.control.on() else light.control.off() },
        )
}

internal data class HomeLight(
    val id: String,
    val deviceId: String,
    val name: String,
    val isOn: Boolean?,
    val canTurnOn: Boolean,
    val canTurnOff: Boolean,
    val control: OnOff,
)

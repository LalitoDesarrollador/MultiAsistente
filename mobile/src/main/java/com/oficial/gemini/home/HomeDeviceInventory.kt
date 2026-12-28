package com.oficial.gemini.home

import com.google.home.HomeDevice
import com.google.home.ConnectivityState
import com.google.home.google.GoogleDisplayDevice
import com.google.home.google.GoogleTVDevice
import com.google.home.google.GoogleStreamingBoxDevice
import com.google.home.google.GoogleStreamingStickDevice
import com.google.home.google.GoogleSpeakerGroupDevice
import com.google.home.google.GoogleSpeakerPairDevice
import com.google.home.matter.standard.*
import com.oficial.gemini.core.idioma.tr

/** Inventory is independent from control support: never hide a device for lacking a tool. */
internal data class HomeDeviceSummary(
    val id: String,
    val name: String,
    val category: String,
    val connection: String,
)

internal fun summarizeHomeDevice(device: HomeDevice): HomeDeviceSummary = HomeDeviceSummary(
    id = device.id.toString(),
    name = device.name.ifBlank { tr("Dispositivo sin nombre") },
    category = when {
        device.has(OnOffLightDevice) || device.has(DimmableLightDevice) ||
            device.has(ColorTemperatureLightDevice) || device.has(ExtendedColorLightDevice) -> "Luz"
        device.has(GoogleTVDevice) -> "Televisión"
        device.has(GoogleDisplayDevice) -> "Pantalla inteligente"
        device.has(GoogleSpeakerGroupDevice) -> "Grupo de bocinas"
        device.has(GoogleSpeakerPairDevice) -> "Par de bocinas"
        device.has(SpeakerDevice) -> "Bocina"
        device.has(GoogleStreamingBoxDevice) || device.has(GoogleStreamingStickDevice) ||
            device.has(CastingVideoPlayerDevice) || device.has(BasicVideoPlayerDevice) -> "Reproductor multimedia"
        device.has(OnOffPluginUnitDevice) || device.has(DimmablePlugInUnitDevice) -> "Enchufe"
        device.has(GenericSwitchDevice) || device.has(OnOffLightSwitchDevice) -> "Interruptor"
        device.has(ThermostatDevice) -> "Termostato"
        device.has(FanDevice) -> "Ventilador"
        device.has(RoomAirConditionerDevice) -> "Aire acondicionado"
        device.has(RoboticVacuumCleanerDevice) -> "Robot aspirador"
        else -> "Dispositivo de Google Home"
    },
    connection = when (device.sourceConnectivity.connectivityState) {
        ConnectivityState.ONLINE -> "En línea"
        ConnectivityState.PARTIALLY_ONLINE -> "Conectividad parcial"
        ConnectivityState.OFFLINE -> "Sin conexión"
        else -> "Conexión desconocida"
    },
)

internal fun devicesWithoutLightControls(
    devices: List<HomeDeviceSummary>, controlledDeviceIds: Set<String>,
): List<HomeDeviceSummary> = devices.filterNot { it.id in controlledDeviceIds }

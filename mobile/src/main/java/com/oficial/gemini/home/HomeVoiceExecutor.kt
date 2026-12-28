package com.oficial.gemini.home

import android.content.Context
import com.google.home.HomeDevice
import com.google.home.PermissionsState
import com.google.home.google.GoogleTVDevice
import com.google.home.google.ExtendedColorControl
import com.google.home.google.Volume
import com.google.home.matter.standard.*
import com.oficial.gemini.core.proxy.HomeVoiceCommand
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

internal data class HomeEndpoint(
    val id: String, val name: String, val kind: String,
    val power: OnOff?, val level: LevelControl?, val color: ColorControl?, val rgb: ExtendedColorControl?, val volume: Volume?,
) {
    fun supports(action: String): Boolean = when (action) {
        "on" -> power?.supports(OnOff.Command.On) == true
        "off" -> power?.supports(OnOff.Command.Off) == true
        "brightness" -> kind == "light" && (level?.supports(LevelControl.Command.MoveToLevel) == true ||
            level?.supports(LevelControl.Command.MoveToLevelWithOnOff) == true)
        "volume" -> kind == "tv" && (volume?.supports(Volume.Command.MoveToVolume) == true ||
            level?.supports(LevelControl.Command.MoveToLevel) == true)
        "color" -> kind == "light" && (color?.supports(ColorControl.Command.MoveToColorTemperature) == true ||
            color?.supports(ColorControl.Command.MoveToHueAndSaturation) == true)
        else -> false
    }
}

internal object HomeVoiceExecutor {
    suspend fun endpoints(devices: Set<HomeDevice>): List<HomeEndpoint> = coroutineScope {
        devices.filter { device ->
            device.has(OnOffLightDevice) || device.has(DimmableLightDevice) ||
                device.has(ColorTemperatureLightDevice) || device.has(ExtendedColorLightDevice) ||
                device.has(GoogleTVDevice) || device.has(OnOffPluginUnitDevice) || device.has(DimmablePlugInUnitDevice)
        }.map { device -> async {
            val types = device.types().first { it.isNotEmpty() }
            selectLightEndpoints(types.mapNotNull { type ->
                val kindAndPriority = when (type) {
                    is ExtendedColorLightDevice -> "light" to 3
                    is ColorTemperatureLightDevice -> "light" to 2
                    is DimmableLightDevice -> "light" to 1
                    is OnOffLightDevice -> "light" to 0
                    is GoogleTVDevice -> "tv" to 0
                    is OnOffPluginUnitDevice, is DimmablePlugInUnitDevice -> "plug" to 0
                    else -> return@mapNotNull null
                }
                val (kind, priority) = kindAndPriority
                val part = lightEndpointKey(type.metadata.partId, type.metadata.isPrimaryType) ?: return@mapNotNull null
                val traits = type.traits()
                LightEndpoint("$kind:$part", priority, HomeEndpoint("${device.id}:$kind:$part",
                    if (type.metadata.isPrimaryType) device.name else type.metadata.name.ifBlank { device.name }, kind,
                    traits.filterIsInstance<OnOff>().singleOrNull(), traits.filterIsInstance<LevelControl>().singleOrNull(),
                    traits.filterIsInstance<ColorControl>().singleOrNull(), traits.filterIsInstance<ExtendedColorControl>().singleOrNull(),
                    traits.filterIsInstance<Volume>().singleOrNull()))
            })
        } }.awaitAll().flatten()
    }

    suspend fun execute(context: Context, args: JSONObject, issuedAt: Long): JSONObject {
        val command = runCatching { HomeVoiceCommand.fromJson(args) }.getOrNull()
            ?: return result("error", "Indica un dispositivo y un color o porcentaje válido de 0 a 100.")
        val remaining = (issuedAt + 9_000 - System.currentTimeMillis()).coerceAtMost(8_000)
        if (remaining <= 0) return result("error", "La orden llegó tarde; no la envié al dispositivo.")
        var sending = false
        var phase = "permissions"
        var operation = "none"
        var outcome = "cancelled"
        var failure: Throwable? = null
        val started = android.os.SystemClock.elapsedRealtime()
        suspend fun dispatch(name: String, send: suspend () -> Unit) {
            operation = name
            phase = "dispatch"
            sending = true
            send()
        }
        return try {
            withTimeoutOrNull(remaining) {
                val home = GoogleHomeRepository.client(context)
                if (home.hasPermissions().first { it != PermissionsState.PERMISSIONS_STATE_UNINITIALIZED } != PermissionsState.GRANTED)
                    return@withTimeoutOrNull result("error", "Conecta Google Home desde la app del teléfono primero.")
                phase = "discovery"
                val available = endpoints(home.devices().first { it.isNotEmpty() })
                phase = "selection"
                val matches = selectHomeTargets(command.target, command.action, available.map { HomeTarget(it.id, it.name, it.kind) })
                if (matches.size != 1) return@withTimeoutOrNull result("error", if (matches.isEmpty())
                    "No encuentro ese dispositivo autorizado en Google Home." else
                    "Hay varios dispositivos posibles. Di el nombre exacto: ${matches.take(4).joinToString { it.name }}.")
                val endpoint = available.single { it.id == matches.single().id }
                phase = "capability"
                if (!endpoint.supports(command.action)) return@withTimeoutOrNull result("error",
                    "Google Home no ofrece esa función para ${endpoint.name} a nuestra app.")
                val white = command.action == "color" && command.color in com.oficial.gemini.core.proxy.HomeVoiceRouter.whiteKelvins
                if (white && endpoint.color?.supports(ColorControl.Command.MoveToColorTemperature) != true)
                    return@withTimeoutOrNull result("error", "Google Home no permite ajustar el blanco de esta luz; no lo sustituí por un color RGB.")
                // Revalidate immediately before the only command; never retry after entering send.
                phase = "recheck_permission"
                if (home.hasPermissions().first { it != PermissionsState.PERMISSIONS_STATE_UNINITIALIZED } != PermissionsState.GRANTED)
                    return@withTimeoutOrNull result("error", "El permiso de Google Home ya no está disponible.")
                phase = "prepare"
                when (command.action) {
                    "on" -> dispatch("on") { endpoint.power!!.on() }
                    "off" -> dispatch("off") { endpoint.power!!.off() }
                    "brightness", "volume" -> {
                        if (command.action == "volume" && endpoint.volume?.supports(Volume.Command.MoveToVolume) == true) {
                            dispatch("move_to_volume") { endpoint.volume.moveToVolume(command.value!!.toUByte()) }
                        } else {
                            val level = endpoint.level!!
                            val withPower = command.action == "brightness" && level.supports(LevelControl.Command.MoveToLevelWithOnOff)
                            val value = if (withPower && command.value == 0) 0 else
                                homePercentToLevel(command.value!!, level.minLevel?.toInt() ?: 0, level.maxLevel?.toInt() ?: 254)
                            val options = LevelControlTrait.OptionsBitmap(executeIfOff = true)
                            if (withPower) dispatch("move_to_level_with_on_off") { level.moveToLevelWithOnOff(value.toUByte(), 0u.toUShort(), options, options) }
                            else dispatch("move_to_level") { level.moveToLevel(value.toUByte(), 0u.toUShort(), options, options) }
                        }
                    }
                    "color" -> {
                        if (white) {
                            val color = endpoint.color!!
                            val temperature = whiteMireds(command.color!!, color.colorTempPhysicalMinMireds?.toInt(), color.colorTempPhysicalMaxMireds?.toInt())!!
                            dispatch("move_to_color_temperature") {
                                color.moveToColorTemperature(temperature.toUShort(), 0u.toUShort(),
                                    ColorControlTrait.OptionsBitmap(), ColorControlTrait.OptionsBitmap())
                            }
                        } else {
                            val shade = homeColor(command.color!!)!!
                            if (endpoint.color?.supports(ColorControl.Command.MoveToHueAndSaturation) == true) {
                            dispatch("move_to_hue_saturation") {
                                endpoint.color!!.moveToHueAndSaturation(shade.hue.toUByte(), shade.saturation.toUByte(),
                                    0u.toUShort(), ColorControlTrait.OptionsBitmap(), ColorControlTrait.OptionsBitmap())
                            }
                            } else return@withTimeoutOrNull result("error", "Google Home no permite ajustar ese color sin recurrir a RGB; no cambié la luz.")
                        }
                    }
                }
                result("ok", "Google Home aceptó la orden para ${endpoint.name}.")
            }?.also { outcome = if (it.optString("status") == "ok") "accepted" else "rejected" }
                ?: result("error", if (sending) "No llegó confirmación de Google Home. El dispositivo podría haber cambiado; no repetí la orden."
                else "Google Home tardó demasiado en responder. No envié la orden al dispositivo.")
                    .also { outcome = "timeout" }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) {
            failure = error
            outcome = "exception"
            result("error", if (sending)
            "No pude confirmar la orden. Comprueba el dispositivo; no la repetí."
            else "No pude consultar Google Home. No envié la orden al dispositivo.")
        } finally {
            // Diagnostics must never change the action's result or leak SDK error messages.
            runCatching {
                val metadata = mapOf("action" to command.action, "phase" to phase,
                    "operation" to operation, "outcome" to outcome, "sendAttempted" to sending,
                    "durationMs" to (android.os.SystemClock.elapsedRealtime() - started)) + homeFailureMetadata(failure)
                com.oficial.gemini.companion.PhoneDiagnosticStore(context).record("home_voice_result", metadata)
                android.util.Log.i("GeminiHomeVoice", JSONObject(metadata).toString())
            }
        }
    }
    private fun result(status: String, message: String) = JSONObject().put("status", status).put("message", message)
}

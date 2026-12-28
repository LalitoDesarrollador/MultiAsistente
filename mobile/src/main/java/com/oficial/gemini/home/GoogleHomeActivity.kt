package com.oficial.gemini.home

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.google.home.HomeClient
import com.google.home.PermissionsResultStatus
import com.google.home.PermissionsState
import com.oficial.gemini.bordeABorde
import com.oficial.gemini.core.idioma.tr
import com.oficial.gemini.ui.TemaApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class GoogleHomeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bordeABorde()
        val home = runCatching {
            GoogleHomeRepository.client(applicationContext).also {
                it.registerActivityResultCallerForPermissions(this)
            }
        }.getOrNull()
        setContent {
            TemaApp { GoogleHomeScreen(home, onBack = ::finish) }
        }
    }
}

@Composable
private fun GoogleHomeScreen(home: HomeClient?, onBack: () -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var permission by remember { mutableStateOf(PermissionsState.PERMISSIONS_STATE_UNINITIALIZED) }
    var lights by remember { mutableStateOf(emptyList<HomeLight>()) }
    var inventory by remember { mutableStateOf(emptyList<HomeDeviceSummary>()) }
    var message by remember { mutableStateOf("Conecta Google Home para consultar tus luces.") }
    var actionMessage by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var pending by remember { mutableStateOf<Pair<HomeLight, Boolean>?>(null) }

    LaunchedEffect(home, lifecycleOwner, refresh) {
        if (home == null) {
            message = "No se pudo iniciar Google Home. Comprueba que Google Play Services esté actualizado."
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                home.hasPermissions().collectLatest { state ->
                    permission = state
                    lights = emptyList()
                    inventory = emptyList()
                    pending = null
                    if (state == PermissionsState.GRANTED) {
                        message = "Buscando dispositivos autorizados…"
                        home.devices().collectLatest { devices ->
                            inventory = devices.map(::summarizeHomeDevice).sortedBy { it.name.lowercase() }
                            lights = emptyList()
                            message = "${devices.size} dispositivos recibidos. Consultando controles…"
                            GoogleHomeRepository.lights(devices).collect { found ->
                                lights = found
                                message = if (found.isEmpty())
                                    "Google Home comparte ${devices.size} dispositivos. No hay controles de luces disponibles; puedes ver los dispositivos debajo."
                                else "Google Home comparte ${devices.size} dispositivos: ${found.size} luces disponibles. El estado mostrado es el reportado por Google Home."
                            }
                        }
                    } else if (state == PermissionsState.NOT_GRANTED) {
                        message = "Google Home aún no está autorizado."
                    } else if (state == PermissionsState.PERMISSIONS_STATE_UNAVAILABLE) {
                        message = "Google Home no está disponible. Revisa la conexión y Google Play Services."
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                lights = emptyList()
                pending = null
                message = "No se pudieron actualizar los dispositivos. Revisa la conexión y pulsa Actualizar."
            } finally {
                lights = emptyList()
                inventory = emptyList()
                pending = null
            }
        }
    }

    val nombres = lights.groupingBy { it.name }.eachCount()
    fun vista(luz: HomeLight) = LuzVista(luz.id, luz.name.ifBlank { tr("Luz sin nombre") }, luz.isOn, luz.canTurnOn, luz.canTurnOff, (nombres[luz.name] ?: 0) > 1)
    PantallaGoogleHome(
        EstadoGoogleHome(home != null, permission == PermissionsState.GRANTED, busy, message, actionMessage, lights.map(::vista),
            devicesWithoutLightControls(inventory, lights.map { it.deviceId }.toSet()), pending?.let { vista(it.first) to it.second }),
        alVolver = onBack,
        alConectar = {
            busy = true
            scope.launch {
                try {
                    val result = home!!.requestPermissions()
                    message = when (result.status) {
                        PermissionsResultStatus.SUCCESS -> "Permiso recibido. Consultando luces…"
                        PermissionsResultStatus.CANCELLED -> "Conexión cancelada; no se ha enviado ninguna orden."
                        else -> "No se pudo autorizar Google Home. Revisa el cliente OAuth y la cuenta de prueba."
                    }
                    refresh++
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    message = "No se pudo abrir la autorización de Google Home. Revisa Google Play Services y OAuth."
                } finally { busy = false }
            }
        },
        alActualizar = { refresh++ },
        alPedir = { luz, encender -> pending = lights.singleOrNull { it.id == luz.id }?.let { it to encender } },
        alConfirmar = {
            // La lista puede haber cambiado mientras se confirmaba: se manda solo si la luz sigue ahí.
            val turnOn = pending?.second; val current = lights.singleOrNull { it.id == pending?.first?.id }
            pending = null
            if (turnOn != null && current != null && home != null && !busy) {
                busy = true
                scope.launch {
                    try {
                        actionMessage = when (GoogleHomeRepository.setPower(home, current, turnOn)) {
                            HomeCommandResult.ACCEPTED -> "Google Home aceptó la orden. Comprueba la luz; el estado se actualizará cuando llegue."
                            HomeCommandResult.NOT_AUTHORIZED -> "Permiso revocado. Vuelve a conectar Google Home."
                            HomeCommandResult.NOT_SUPPORTED -> "Google Home no permite esa orden en esta luz."
                            HomeCommandResult.NOT_SENT -> "No se pudo preparar la orden. No se envió a la luz."
                            HomeCommandResult.UNKNOWN -> "No llegó confirmación: la luz podría haber cambiado. Comprueba su estado antes de repetir."
                        }
                    } finally { busy = false }
                }
            }
        },
        alCancelar = { pending = null })
}

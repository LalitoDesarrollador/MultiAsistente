package com.oficial.gemini.companion

import android.content.Context
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import com.oficial.gemini.core.proxy.CompanionProtocol
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/** Lo que se le pide al reloj en el momento, por mensaje: si no está, falla. Los ajustes van aparte, en [EnlaceAjustes]. */
class WatchCompanionClient(context: Context) {
    private val applicationContext = context.applicationContext
    private val messageClient = Wearable.getMessageClient(applicationContext)
    private val nodeClient = Wearable.getNodeClient(applicationContext)
    private val diagnostics = PhoneDiagnosticStore(applicationContext)

    /** Hay un reloj al que [request] podría escribir. Lanza un error si el teléfono no tiene Wear OS. */
    suspend fun hayReloj(): Boolean = withTimeoutOrNull(REQUEST_TIMEOUT_MILLIS) { nodeClient.connectedNodes.await().isNotEmpty() } ?: false

    /** Los ajustes tal como los manda el reloj: las claves que falten dicen que su app es antigua. */
    suspend fun loadSettings(): JSONObject {
        val response = request(
            CompanionProtocol.SETTINGS_REQUEST_PATH,
            CompanionProtocol.SETTINGS_RESPONSE_PATH,
            JSONObject()
        )
        diagnostics.record("watch_settings_loaded")
        return response.getJSONObject(CompanionProtocol.FIELD_SETTINGS)
    }

    suspend fun updateWatchApiKey(apiKey: String?, clear: Boolean): JSONObject {
        val payload = JSONObject().put(CompanionProtocol.FIELD_CLEAR, clear)
        if (!clear) payload.put(CompanionProtocol.FIELD_API_KEY, apiKey.orEmpty())
        val response = request(
            CompanionProtocol.API_KEY_UPDATE_PATH,
            CompanionProtocol.API_KEY_UPDATE_RESPONSE_PATH,
            payload
        )
        diagnostics.record(if (clear) "watch_api_key_cleared" else "watch_api_key_updated")
        return response.getJSONObject(CompanionProtocol.FIELD_SETTINGS)
    }

    suspend fun maximizeWatchVolume() {
        request(
            CompanionProtocol.COMMAND_PATH,
            CompanionProtocol.COMMAND_RESPONSE_PATH,
            JSONObject().put(
                CompanionProtocol.FIELD_COMMAND,
                CompanionProtocol.COMMAND_MAXIMIZE_VOLUME
            )
        )
        diagnostics.record("watch_volume_maximized")
    }

    suspend fun previewWatchVoice() {
        request(
            CompanionProtocol.COMMAND_PATH,
            CompanionProtocol.COMMAND_RESPONSE_PATH,
            JSONObject().put(
                CompanionProtocol.FIELD_COMMAND,
                CompanionProtocol.COMMAND_PREVIEW_VOICE
            )
        )
        diagnostics.record("watch_voice_preview_requested")
    }

    suspend fun loadDiagnostics(): JSONObject {
        val response = request(
            CompanionProtocol.DIAGNOSTICS_REQUEST_PATH,
            CompanionProtocol.DIAGNOSTICS_RESPONSE_PATH,
            JSONObject()
        )
        diagnostics.record("watch_diagnostics_loaded")
        return response.getJSONObject(CompanionProtocol.FIELD_DIAGNOSTICS)
    }

    private suspend fun request(
        requestPath: String,
        responsePath: String,
        body: JSONObject
    ): JSONObject = try {
        withTimeout(REQUEST_TIMEOUT_MILLIS) {
            val nodes = nodeClient.connectedNodes.await()
            val node = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull()
                ?: error("El reloj no está conectado. Acércalo y prueba otra vez.")
            val requestId = UUID.randomUUID().toString()
            body.put(CompanionProtocol.FIELD_REQUEST_ID, requestId)
            val bytes = body.toString().toByteArray(StandardCharsets.UTF_8)

            suspendCancellableCoroutine { continuation ->
                val completed = AtomicBoolean(false)
                lateinit var listener: MessageClient.OnMessageReceivedListener

                fun finish(block: () -> Unit) {
                    if (completed.compareAndSet(false, true)) {
                        messageClient.removeListener(listener)
                        block()
                    }
                }

                listener = MessageClient.OnMessageReceivedListener { event ->
                    if (event.path != responsePath) return@OnMessageReceivedListener
                    val response = runCatching {
                        JSONObject(String(event.data, StandardCharsets.UTF_8))
                    }.getOrNull() ?: return@OnMessageReceivedListener
                    if (response.optString(CompanionProtocol.FIELD_REQUEST_ID) != requestId) {
                        return@OnMessageReceivedListener
                    }
                    finish {
                        if (response.optBoolean(CompanionProtocol.FIELD_OK, false)) {
                            continuation.resume(response)
                        } else {
                            continuation.resumeWithException(
                                IllegalStateException(
                                    response.optString(
                                        CompanionProtocol.FIELD_ERROR,
                                        "El reloj rechazó la solicitud."
                                    )
                                )
                            )
                        }
                    }
                }

                messageClient.addListener(listener)
                    .addOnSuccessListener {
                        messageClient.sendMessage(node.id, requestPath, bytes)
                            .addOnFailureListener { error ->
                                finish { continuation.resumeWithException(error) }
                            }
                    }
                    .addOnFailureListener { error ->
                        finish { continuation.resumeWithException(error) }
                    }

                continuation.invokeOnCancellation {
                    if (completed.compareAndSet(false, true)) messageClient.removeListener(listener)
                }
            }
        }
    } catch (error: TimeoutCancellationException) {
        diagnostics.record("watch_request_timeout", mapOf("path" to requestPath))
        throw IllegalStateException("El reloj tardó demasiado en responder.", error)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        diagnostics.record(
            "watch_request_failed",
            mapOf("path" to requestPath, "type" to error.javaClass.simpleName)
        )
        throw error
    }

    private companion object {
        const val REQUEST_TIMEOUT_MILLIS = 6_000L
    }
}

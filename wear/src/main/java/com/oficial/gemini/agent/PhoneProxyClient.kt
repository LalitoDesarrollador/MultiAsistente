package com.oficial.gemini.agent

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import com.oficial.gemini.core.network.GeminiProtocol
import com.oficial.gemini.core.proxy.ProxyProtocol
import java.nio.charset.StandardCharsets
import java.io.DataOutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject

class PhoneProxyClient(context: Context) {
    private val applicationContext = context.applicationContext
    private val messageClient = Wearable.getMessageClient(applicationContext)
    private val channelClient = Wearable.getChannelClient(applicationContext)
    private val capabilityClient = Wearable.getCapabilityClient(applicationContext)

    suspend fun transcribe(wavAudio: ByteArray): String = try {
        withTimeout(TRANSCRIPTION_TIMEOUT_MS) {
            val body = JSONObject()
                .put("contents", JSONArray().put(GeminiProtocol.userAudioContent(wavAudio)))
                .toString()
            generate(ProxyProtocol.TRANSCRIPTION_ONLY_MODEL, body).transcript
                ?.trim()
                ?.takeIf(String::isNotBlank)
                ?: throw PhoneProxyException(
                    ProxyProtocol.ERROR_TRANSCRIPTION_UNAVAILABLE,
                    "El teléfono no pudo transcribir la instrucción."
                )
        }
    } catch (error: PhoneProxyException) {
        throw error
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        throw PhoneProxyException(
            ProxyProtocol.ERROR_TRANSCRIPTION_UNAVAILABLE,
            "El teléfono no pudo transcribir la instrucción a tiempo.",
            cause = error
        )
    }

    suspend fun generate(modelName: String, requestBody: String): ProxyGenerationResult =
        try {
            withTimeout(PROXY_TIMEOUT_MS) {
            val nodeId = findReachableProxyNode()
                ?: throw PhoneProxyException("phone_unavailable", "El teléfono no está disponible.")
            val requestId = UUID.randomUUID().toString()
            val payload = JSONObject()
                .put(ProxyProtocol.FIELD_REQUEST_ID, requestId)
                .put(ProxyProtocol.FIELD_MODEL, modelName)
                .put(ProxyProtocol.FIELD_BODY, requestBody)
                .toString()
                .toByteArray(StandardCharsets.UTF_8)

            if (payload.size > MAX_MESSAGE_PAYLOAD_BYTES) {
                Log.i(LOG_TAG, "proxy request=$requestId transport=channel bytes=${payload.size}")
                return@withTimeout generateOverChannel(nodeId, requestId, payload)
            }
            Log.i(LOG_TAG, "proxy request=$requestId transport=message bytes=${payload.size}")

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
                    if (event.path != ProxyProtocol.RESPONSE_PATH) return@OnMessageReceivedListener
                    if (event.sourceNodeId != nodeId) return@OnMessageReceivedListener
                    val response = runCatching {
                        JSONObject(String(event.data, StandardCharsets.UTF_8))
                    }.getOrNull() ?: return@OnMessageReceivedListener
                    if (response.optString(ProxyProtocol.FIELD_REQUEST_ID) != requestId) {
                        return@OnMessageReceivedListener
                    }

                    finish {
                        if (response.optBoolean(ProxyProtocol.FIELD_OK)) {
                            continuation.resume(
                                ProxyGenerationResult(
                                    body = response.optString(ProxyProtocol.FIELD_BODY),
                                    transcript = response.optString(ProxyProtocol.FIELD_TRANSCRIPT)
                                        .takeIf(String::isNotBlank)
                                )
                            )
                        } else {
                            continuation.resumeWithException(proxyException(response))
                        }
                    }
                }

                messageClient.addListener(listener)
                    .addOnSuccessListener {
                        if (!continuation.isActive) {
                            messageClient.removeListener(listener)
                            return@addOnSuccessListener
                        }
                        messageClient.sendMessage(
                            nodeId,
                            ProxyProtocol.REQUEST_PATH,
                            payload
                        ).addOnFailureListener { error ->
                            finish {
                                continuation.resumeWithException(
                                    PhoneProxyException(
                                        "phone_unavailable",
                                        "No se pudo enviar la solicitud al teléfono.",
                                        cause = error
                                    )
                                )
                            }
                        }
                    }
                    .addOnFailureListener { error ->
                        finish {
                            continuation.resumeWithException(
                                PhoneProxyException(
                                    "phone_unavailable",
                                    "No se pudo conectar con el teléfono.",
                                    cause = error
                                )
                            )
                        }
                    }

                continuation.invokeOnCancellation {
                    if (completed.compareAndSet(false, true)) {
                        messageClient.removeListener(listener)
                    }
                }
            }
            }
        } catch (error: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            throw PhoneProxyException(
                "phone_timeout",
                "El teléfono tardó demasiado en responder. No se repetirá la solicitud desde el reloj.",
                cause = error
            )
        } catch (error: PhoneProxyException) {
            currentCoroutineContext().ensureActive()
            throw error
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            throw PhoneProxyException(
                "phone_transport_error",
                "Falló la comunicación con el teléfono. No se repetirá la solicitud desde el reloj.",
                cause = error
            )
        }

    private suspend fun generateOverChannel(
        nodeId: String,
        requestId: String,
        payload: ByteArray
    ): ProxyGenerationResult {
        if (payload.size > MAX_CHANNEL_PAYLOAD_BYTES) {
            throw PhoneProxyException("request_too_large", "La solicitud de voz es demasiado grande.")
        }

        val deferredResponse = CompletableDeferred<ProxyGenerationResult>()
        val listener = MessageClient.OnMessageReceivedListener { event ->
            if (event.path != ProxyProtocol.RESPONSE_PATH) return@OnMessageReceivedListener
            if (event.sourceNodeId != nodeId) return@OnMessageReceivedListener
            val response = runCatching {
                JSONObject(String(event.data, StandardCharsets.UTF_8))
            }.getOrNull() ?: return@OnMessageReceivedListener
            if (response.optString(ProxyProtocol.FIELD_REQUEST_ID) != requestId) {
                return@OnMessageReceivedListener
            }
            runCatching { parseResponse(response) }
                .onSuccess(deferredResponse::complete)
                .onFailure(deferredResponse::completeExceptionally)
        }

        try {
            try {
                messageClient.addListener(listener).awaitTask()
            } catch (error: Exception) {
                Log.w(LOG_TAG, "proxy request=$requestId stage=response-listener", error)
                throw PhoneProxyException(
                    "phone_unavailable",
                    "No se pudo preparar la comunicación con el teléfono.",
                    cause = error
                )
            }

            val channel = try {
                channelClient.openChannel(
                    nodeId,
                    "$CHANNEL_PATH_PREFIX/$requestId"
                ).awaitTask()
            } catch (error: Exception) {
                Log.w(LOG_TAG, "proxy request=$requestId stage=channel-open", error)
                throw PhoneProxyException(
                    "phone_unavailable",
                    "No se pudo abrir el canal con el teléfono.",
                    cause = error
                )
            }

            try {
                try {
                    DataOutputStream(channelClient.getOutputStream(channel).awaitTask()).use { output ->
                        output.writeInt(payload.size)
                        output.write(payload)
                        output.flush()
                    }
                    Log.i(LOG_TAG, "proxy request=$requestId stage=request-delivered")
                } catch (error: Exception) {
                    Log.w(LOG_TAG, "proxy request=$requestId stage=channel-write", error)
                    throw PhoneProxyException(
                        "phone_transport_error",
                        "La solicitud pudo haber llegado al teléfono, pero se interrumpió la comunicación. No se repetirá desde el reloj.",
                        cause = error
                    )
                }
                return deferredResponse.await()
            } finally {
                runCatching { channelClient.close(channel).awaitTask() }
            }
        } finally {
            messageClient.removeListener(listener)
        }
    }

    private fun parseResponse(response: JSONObject): ProxyGenerationResult {
        if (response.optBoolean(ProxyProtocol.FIELD_OK)) {
            return ProxyGenerationResult(
                body = response.optString(ProxyProtocol.FIELD_BODY),
                transcript = response.optString(ProxyProtocol.FIELD_TRANSCRIPT)
                    .takeIf(String::isNotBlank)
            )
        }
        throw proxyException(response)
    }

    private fun proxyException(response: JSONObject): PhoneProxyException =
        PhoneProxyException(
            code = response.optString(
                ProxyProtocol.FIELD_ERROR_CODE,
                ProxyProtocol.ERROR_NETWORK
            ),
            message = response.optString(
                ProxyProtocol.FIELD_ERROR,
                "El teléfono no pudo consultar Gemini."
            ),
            httpStatus = response.optInt(ProxyProtocol.FIELD_HTTP_STATUS)
                .takeIf { response.has(ProxyProtocol.FIELD_HTTP_STATUS) },
            retryAfterMillis = response.optLong(ProxyProtocol.FIELD_RETRY_AFTER_MILLIS)
                .takeIf { response.has(ProxyProtocol.FIELD_RETRY_AFTER_MILLIS) }
        )

    private suspend fun <T> com.google.android.gms.tasks.Task<T>.awaitTask(): T =
        suspendCancellableCoroutine { continuation ->
            addOnSuccessListener { result ->
                if (continuation.isActive) continuation.resume(result)
            }
            addOnFailureListener { error ->
                if (continuation.isActive) continuation.resumeWithException(error)
            }
        }

    private suspend fun findReachableProxyNode(): String? {
        // Resolve on demand, with a small budget. A node from a prior connection
        // must never outlive its reachability or the companion's installation.
        return withTimeoutOrNull(NODE_DISCOVERY_TIMEOUT_MS) {
            val capability = capabilityClient.getCapability(
                PHONE_PROXY_CAPABILITY,
                CapabilityClient.FILTER_REACHABLE
            ).awaitTask()
            (capability.nodes.firstOrNull { it.isNearby } ?: capability.nodes.firstOrNull())?.id
        }
    }

    companion object {
        private const val LOG_TAG = "GeminiPhoneProxy"
        const val PHONE_PROXY_CAPABILITY = "gemini_phone_proxy"
        const val PROXY_TIMEOUT_MS = 12_000L
        private const val NODE_DISCOVERY_TIMEOUT_MS = 1_500L
        const val TRANSCRIPTION_TIMEOUT_MS = 8_000L
        const val CHANNEL_PATH_PREFIX = "/gemini/proxy/channel"
        const val MAX_MESSAGE_PAYLOAD_BYTES = 80 * 1024
        const val MAX_CHANNEL_PAYLOAD_BYTES = 4 * 1024 * 1024
    }
}

class PhoneProxyException(
    val code: String,
    override val message: String,
    val httpStatus: Int? = null,
    val retryAfterMillis: Long? = null,
    cause: Throwable? = null
) : Exception(message, cause)

data class ProxyGenerationResult(
    val body: String,
    val transcript: String?
)

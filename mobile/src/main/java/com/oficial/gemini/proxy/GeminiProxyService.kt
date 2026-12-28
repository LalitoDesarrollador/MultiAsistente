package com.oficial.gemini.proxy

import android.util.Log
import android.os.SystemClock
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.oficial.gemini.core.network.GeminiApiException
import com.oficial.gemini.core.network.GeminiHttpTransport
import com.oficial.gemini.core.network.GeminiProtocol
import com.oficial.gemini.core.proxy.ProxyProtocol
import com.oficial.gemini.core.security.ApiKeyStore
import com.oficial.gemini.companion.PhoneDiagnosticStore
import java.nio.charset.StandardCharsets
import java.io.DataInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject

class GeminiProxyService : WearableListenerService() {
    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path == ProxyProtocol.ACTION_PATH) {
            parseRequest(messageEvent.data)?.let {
                val action = it.optString(ProxyProtocol.FIELD_ACTION)
                PhoneDiagnosticStore(this).record(
                    "phone_action_received",
                    mapOf("action" to action, "requestId" to it.optString(ProxyProtocol.FIELD_REQUEST_ID))
                )
                Log.i(LOG_TAG, "action request received action=$action")
                runBlocking(Dispatchers.IO) {
                    val actionStartedAt = SystemClock.elapsedRealtime()
                    val result = if (action == "home_control") {
                        if (com.oficial.gemini.home.HomeRequestGuard.claim(this@GeminiProxyService,
                                messageEvent.sourceNodeId, it.optString(ProxyProtocol.FIELD_REQUEST_ID), it.optLong("issuedAt"))) {
                            com.oficial.gemini.home.HomeVoiceExecutor.execute(this@GeminiProxyService,
                                it.optJSONObject(ProxyProtocol.FIELD_ARGUMENTS) ?: JSONObject(), it.optLong("issuedAt"))
                        } else JSONObject().put("status", "error").put("message",
                            EXPIRED)
                    } else if (action in setOf("control_media", "poweramp_playlist") &&
                        !com.oficial.gemini.home.HomeRequestGuard.claim(this@GeminiProxyService,
                            messageEvent.sourceNodeId, it.optString(ProxyProtocol.FIELD_REQUEST_ID), it.optLong("issuedAt"))) {
                        JSONObject().put("status", "error").put("message", EXPIRED)
                    } else PhoneActionExecutor.execute(this@GeminiProxyService, it)
                    val requestId = it.optString(ProxyProtocol.FIELD_REQUEST_ID)
                    PhoneDiagnosticStore(this@GeminiProxyService).record("phone_action_result",
                        mapOf("requestId" to requestId, "action" to action, "status" to result.optString("status"),
                            "elapsedMs" to (SystemClock.elapsedRealtime() - actionStartedAt)))
                    if (requestId.isNotBlank()) {
                        val response = JSONObject()
                            .put(ProxyProtocol.FIELD_REQUEST_ID, requestId)
                            .put(ProxyProtocol.FIELD_BODY, result)
                        awaitTask(
                            Wearable.getMessageClient(this@GeminiProxyService).sendMessage(
                                messageEvent.sourceNodeId,
                                ProxyProtocol.ACTION_RESPONSE_PATH,
                                response.toString().toByteArray(StandardCharsets.UTF_8)
                            )
                        )
                        Log.i(
                            LOG_TAG,
                            "action response sent action=$action status=${result.optString("status")}"
                        )
                    }
                }
            }
            return
        }
        if (messageEvent.path != ProxyProtocol.REQUEST_PATH) return

        val request = parseRequest(messageEvent.data) ?: return
        PhoneDiagnosticStore(this).record(
            "gemini_proxy_request_received",
            mapOf("transport" to "message", "bytes" to messageEvent.data.size)
        )
        Log.i(LOG_TAG, "message request received bytes=${messageEvent.data.size}")
        runBlocking(Dispatchers.IO) {
            val response = processRequest(request)
            awaitTask(
                Wearable.getMessageClient(this@GeminiProxyService).sendMessage(
                    messageEvent.sourceNodeId,
                    ProxyProtocol.RESPONSE_PATH,
                    response.toString().toByteArray(StandardCharsets.UTF_8)
                )
            )
        }
    }

    override fun onChannelOpened(channel: ChannelClient.Channel) {
        if (!channel.path.startsWith(CHANNEL_PATH_PREFIX)) return
        runBlocking(Dispatchers.IO) {
            val channelClient = Wearable.getChannelClient(this@GeminiProxyService)
            try {
                val input = DataInputStream(awaitTask(channelClient.getInputStream(channel)))
                val requestSize = input.readInt()
                if (requestSize !in 1..MAX_CHANNEL_PAYLOAD_BYTES) return@runBlocking
                val requestBytes = ByteArray(requestSize)
                input.readFully(requestBytes)
                Log.i(LOG_TAG, "channel request received bytes=$requestSize")
                PhoneDiagnosticStore(this@GeminiProxyService).record(
                    "gemini_proxy_request_received",
                    mapOf("transport" to "channel", "bytes" to requestSize)
                )
                val request = parseRequest(requestBytes) ?: return@runBlocking
                val responseBytes = processRequest(request)
                    .toString()
                    .toByteArray(StandardCharsets.UTF_8)
                awaitTask(
                    Wearable.getMessageClient(this@GeminiProxyService).sendMessage(
                        channel.nodeId,
                        ProxyProtocol.RESPONSE_PATH,
                        responseBytes
                    )
                )
                Log.i(LOG_TAG, "channel response sent bytes=${responseBytes.size}")
            } catch (error: Exception) {
                Log.w(LOG_TAG, "channel request failed", error)
            } finally {
                runCatching { awaitTask(channelClient.close(channel)) }
            }
        }
    }

    private fun parseRequest(data: ByteArray): JSONObject? = runCatching {
        JSONObject(String(data, StandardCharsets.UTF_8))
    }.getOrNull()

    private suspend fun processRequest(request: JSONObject): JSONObject {
        val requestStartedAt = SystemClock.elapsedRealtime()
        val requestId = request.optString(ProxyProtocol.FIELD_REQUEST_ID)
        val model = request.optString(ProxyProtocol.FIELD_MODEL)
        val body = request.optString(ProxyProtocol.FIELD_BODY)
        if (requestId.isBlank() || model.isBlank() || body.isBlank()) {
            return errorResponse(
                requestId.ifBlank { "unknown" },
                "invalid_request",
                "La solicitud está incompleta."
            )
        }

        if (model == ProxyProtocol.TRANSCRIPTION_ONLY_MODEL) {
            val transcription = runCatching {
                PhoneSpeechTranscriber.transcribeAndReplace(this@GeminiProxyService, body)
            }.onFailure { error ->
                Log.w(LOG_TAG, "transcription-only request crashed", error)
            }.getOrNull()
            return if (transcription == null) {
                errorResponse(
                    requestId,
                    ProxyProtocol.ERROR_TRANSCRIPTION_UNAVAILABLE,
                    "El teléfono no pudo transcribir la instrucción."
                )
            } else {
                JSONObject()
                    .put(ProxyProtocol.FIELD_REQUEST_ID, requestId)
                    .put(ProxyProtocol.FIELD_OK, true)
                    .put(ProxyProtocol.FIELD_BODY, "")
                    .put(ProxyProtocol.FIELD_TRANSCRIPT, transcription.transcript)
            }
        }

        val keyStore = ApiKeyStore(this@GeminiProxyService)
        val key = keyStore.load()
        return if (key.isNullOrBlank()) {
                errorResponse(
                    requestId,
                    ProxyProtocol.ERROR_KEY_MISSING,
                    if (keyStore.hasKey()) "No pude abrir la API key guardada. Desbloquea el teléfono y vuelve a intentarlo; no se borró tu clave."
                    else "Configura tu API key en la app Gemini Assistant del teléfono."
                )
        } else {
                val containsAudio = GeminiProtocol.containsAudio(body)
                val localTranscription = runCatching {
                    if (containsAudio) PhoneSpeechTranscriber.transcribeAndReplace(
                        this@GeminiProxyService,
                        body
                    ) else null
                }.onFailure { error ->
                    Log.w(LOG_TAG, "local transcription crashed", error)
                }.getOrNull()
                if (containsAudio && localTranscription == null) {
                    Log.i(LOG_TAG, "local transcription unavailable; forwarding original audio")
                }
                val localTranscript = localTranscription?.transcript
                val preparationMillis = SystemClock.elapsedRealtime() - requestStartedAt
                runCatching {
                    GeminiHttpTransport().generate(
                        model,
                        key,
                        localTranscription?.requestBody ?: body,
                        // Leave time for discovery and delivery inside the watch's 12s budget.
                        callBudgetMillis = 9_500L - preparationMillis
                    )
                }.fold(
                    onSuccess = { rawBody ->
                        PhoneDiagnosticStore(this@GeminiProxyService).record(
                            "gemini_proxy_request_succeeded",
                            mapOf("model" to model, "audio" to containsAudio,
                                "transcribed" to (localTranscript != null),
                                "preparationMs" to preparationMillis,
                                "totalMs" to (SystemClock.elapsedRealtime() - requestStartedAt))
                        )
                        JSONObject()
                            .put(ProxyProtocol.FIELD_REQUEST_ID, requestId)
                            .put(ProxyProtocol.FIELD_OK, true)
                            .put(ProxyProtocol.FIELD_BODY, rawBody)
                            .apply {
                                localTranscript?.let {
                                    put(ProxyProtocol.FIELD_TRANSCRIPT, it)
                                }
                            }
                    },
                    onFailure = { error ->
                        val apiError = error as? GeminiApiException
                        PhoneDiagnosticStore(this@GeminiProxyService).record(
                            "gemini_proxy_request_failed",
                            mapOf(
                                "model" to model,
                                "type" to error.javaClass.simpleName,
                                "status" to apiError?.statusCode
                            )
                        )
                        Log.w(
                            LOG_TAG,
                            "Gemini request failed type=${error.javaClass.simpleName} " +
                                "status=${apiError?.statusCode ?: "none"} " +
                                "cause=${error.cause?.javaClass?.simpleName ?: "none"}"
                        )
                        errorResponse(
                            requestId,
                            if (apiError == null) {
                                ProxyProtocol.ERROR_NETWORK
                            } else {
                                ProxyProtocol.ERROR_GEMINI_API
                            },
                            apiError?.userMessage ?: "El teléfono no pudo consultar Gemini.",
                            apiError?.statusCode,
                            apiError?.retryAfterMillis
                        )
                    }
                )
        }
    }

    private suspend fun <T> awaitTask(task: com.google.android.gms.tasks.Task<T>): T =
        kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
            task.addOnSuccessListener { result ->
                if (continuation.isActive) continuation.resume(result) { _, _, _ -> }
            }
            task.addOnFailureListener { error ->
                if (continuation.isActive) continuation.resumeWith(Result.failure(error))
            }
        }

    private fun errorResponse(
        requestId: String,
        code: String,
        message: String,
        httpStatus: Int? = null,
        retryAfterMillis: Long? = null
    ): JSONObject =
        JSONObject()
            .put(ProxyProtocol.FIELD_REQUEST_ID, requestId)
            .put(ProxyProtocol.FIELD_OK, false)
            .put(ProxyProtocol.FIELD_ERROR_CODE, code)
            .put(ProxyProtocol.FIELD_ERROR, message)
            .apply {
                httpStatus?.let { put(ProxyProtocol.FIELD_HTTP_STATUS, it) }
                retryAfterMillis?.let { put(ProxyProtocol.FIELD_RETRY_AFTER_MILLIS, it) }
            }

    private companion object {
        const val LOG_TAG = "GeminiProxyService"
        const val EXPIRED = "La orden llegó vencida o repetida y no la ejecuté. Si pasa siempre, revisa que el reloj y el teléfono tengan la misma hora."
        const val CHANNEL_PATH_PREFIX = "/gemini/proxy/channel"
        const val MAX_CHANNEL_PAYLOAD_BYTES = 4 * 1024 * 1024
    }
}

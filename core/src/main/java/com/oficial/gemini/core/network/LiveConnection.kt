package com.oficial.gemini.core.network

import android.util.Base64
import com.oficial.gemini.core.idioma.Idioma
import kotlinx.coroutines.CompletableDeferred
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.util.concurrent.TimeUnit

interface LiveConnection : Closeable {
    val ready: CompletableDeferred<Unit>
    val transcript: CompletableDeferred<String>
    fun audio(pcm: ByteArray)
    fun endAudio()
}

class LiveFailure(val kind: String, message: String) : Exception(message)

/** No retry and no logging of socket exceptions: request URLs contain credentials. */
class GeminiLiveConnection(key: String, private val language: String = Idioma.actual, preview: (String) -> Unit = {}) : LiveConnection {
    override val ready = CompletableDeferred<Unit>()
    @Volatile override var transcript = CompletableDeferred<String>()
        private set
    private val sameKey = key
    @Volatile private var callback = preview
    private var finalSegments = LiveTranscriptBuffer()
    @Volatile private var reusable = false
    @Volatile private var failed = false
    @Synchronized fun nextTurn(key: String, preview: (String) -> Unit): Boolean {
        if (failed || !reusable || key != sameKey || language != Idioma.actual || !transcript.isCompleted || transcript.isCancelled) return false
        reusable = false
        callback = preview
        finalSegments = LiveTranscriptBuffer()
        transcript = CompletableDeferred()
        return socket.send("{\"realtimeInput\":{\"activityStart\":{}}}")
    }
    fun detachPreview() { callback = {} }
    @Synchronized private fun fail(kind: String, message: String) {
        failed = true
        val error = LiveFailure(kind, message)
        ready.completeExceptionally(error)
        transcript.completeExceptionally(error)
    }
    private val socket = client.newWebSocket(Request.Builder().url(
        "https://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
            .toHttpUrl().newBuilder().addQueryParameter("key", key).build()).build(), object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) { webSocket.send(setup(language).toString()) }
        override fun onMessage(webSocket: WebSocket, text: String) {
            try {
                val event = JSONObject(text)
                if (event.has("error")) {
                    val code = event.optJSONObject("error")?.optInt("code") ?: 0
                    fail(failureKind(code), "Live rechazó la sesión (código $code). Revisa el acceso al modelo o la cuota.")
                    return
                }
                if (event.has("setupComplete")) {
                    webSocket.send("{\"realtimeInput\":{\"activityStart\":{}}}")
                    ready.complete(Unit)
                }
                synchronized(this@GeminiLiveConnection) {
                val content = event.optJSONObject("serverContent") ?: return
                content.optJSONObject("interimInputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }
                    ?.let { callback(finalSegments.preview(it)) }
                finalTranscript(event)?.let { part ->
                    finalSegments.accept(part)?.let(transcript::complete) ?: callback(finalSegments.preview(""))
                }
                if (content.optBoolean("turnComplete") && finalSegments.completed() != null) {
                    finalSegments.completed()?.let(transcript::complete)
                    reusable = true
                }
                }
            } catch (_: Exception) { fail("protocol", "Live devolvió una respuesta no válida.") }
        }
        override fun onMessage(webSocket: WebSocket, bytes: ByteString) = onMessage(webSocket, bytes.utf8())
        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            fail(failureKind(response?.code ?: 0), "No se pudo conectar con Live${response?.code?.let { " (HTTP $it)" } ?: ""}.")
        }
        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(code, null)
            failed = true
            if (!transcript.isCompleted) fail("connection", "Live cerró la conexión sin transcripción (código $code).")
        }
        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            failed = true
            if (!transcript.isCompleted) fail("connection", "Live cerró la conexión sin transcripción (código $code).")
        }
    })
    override fun audio(pcm: ByteArray) = send(JSONObject().put("realtimeInput", JSONObject().put("audio",
        JSONObject().put("mimeType", "audio/pcm;rate=16000").put("data", Base64.encodeToString(pcm, Base64.NO_WRAP)))).toString())
    override fun endAudio() {
        finalSegments.endAudio()
        send("{\"realtimeInput\":{\"activityEnd\":{}}}")
    }
    private fun send(text: String) {
        if (socket.queueSize() > 384_000 || !socket.send(text))
            throw LiveFailure("connection", "La conexión no puede seguir el audio. No envié ninguna orden.")
    }
    override fun close() { failed = true; detachPreview(); socket.cancel() }
    companion object {
        private val client by lazy { OkHttpClient.Builder().connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.SECONDS).retryOnConnectionFailure(false).build() }
        fun failureKind(code: Int): String = when(code) {
            401, 403 -> "credentials"
            429 -> "quota"
            in 500..599 -> "service"
            400, 404 -> "protocol"
            else -> "connection"
        }
        fun setup(language: String = Idioma.actual): JSONObject = JSONObject().put("setup", JSONObject()
            .put("model", "models/gemini-transcribe-live-1")
            .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("TEXT")))
            .put("realtimeInputConfig", JSONObject().put("automaticActivityDetection", JSONObject().put("disabled", true)))
            .put("inputAudioTranscription", JSONObject().put("languageCodes", JSONArray().put(if (language == Idioma.EN) "en-US" else "es-419"))))
        fun finalTranscript(event: JSONObject): String? = event.optJSONObject("serverContent")
            ?.optJSONObject("inputTranscription")?.let {
                if (it.has("finished") && !it.optBoolean("finished")) null
                else it.optString("text").trim().takeIf(String::isNotEmpty)
            }
    }
}

/** Earlier committed segments are retained, but can never dispatch while the microphone is open. */
class LiveTranscriptBuffer {
    private val segments = mutableListOf<String>()
    private var ended = false
    @Synchronized fun preview(tail: String) = (segments + tail).joinToString(" ").trim().takeLast(180)
    @Synchronized fun completed() = if (ended) segments.joinToString(" ").trim().takeIf(String::isNotEmpty) else null
    @Synchronized fun endAudio() { ended = true }
    @Synchronized fun accept(text: String): String? {
        require(segments.sumOf { it.length } + text.length <= 8_000) { "Live transcript too long" }
        segments.add(text)
        return if (ended) segments.joinToString(" ").trim().takeIf(String::isNotEmpty) else null
    }
}

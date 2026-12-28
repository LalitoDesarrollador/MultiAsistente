package com.oficial.gemini.companion

import android.content.Context
import android.media.AudioManager
import android.media.AudioAttributes
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.oficial.gemini.core.idioma.Idioma
import com.oficial.gemini.core.idioma.tr
import com.oficial.gemini.core.proxy.CompanionProtocol
import com.oficial.gemini.core.proxy.PendingSettings
import com.oficial.gemini.core.security.ApiKeyStore
import com.oficial.gemini.presentation.ConversationStore
import com.oficial.gemini.presentation.DiagnosticStore
import com.oficial.gemini.presentation.WatchSettingsStore
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject

class WatchCompanionService : WearableListenerService() {
    /** Cambios de ajustes hechos en el teléfono, quizá mientras el reloj estaba lejos. Se confirman para que el teléfono deje de guardarlos. */
    override fun onDataChanged(events: DataEventBuffer) {
        val raw = events.lastOrNull { it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.path == CompanionProtocol.SETTINGS_PENDING_PATH }
            ?.dataItem?.data?.toString(StandardCharsets.UTF_8) ?: return
        val pending = PendingSettings.fromJson(raw)
        if (pending.isEmpty) return
        val applied = JSONObject().put(CompanionProtocol.FIELD_ID, pending.id)
        runCatching { WatchSettingsStore(this).applyJson(JSONObject(pending.changes)) }
            .onSuccess { DiagnosticStore(this).record("settings_updated_from_phone") }
            .onFailure { applied.put(CompanionProtocol.FIELD_ERROR, it.localizedMessage ?: "El reloj no pudo guardar los ajustes.") }
        val request = PutDataRequest.create(CompanionProtocol.SETTINGS_APPLIED_PATH).setData(applied.toString().toByteArray()).setUrgent()
        runCatching { Tasks.await(Wearable.getDataClient(this).putDataItem(request), 10, TimeUnit.SECONDS) }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        val responsePath = responsePathFor(messageEvent.path) ?: return
        val request = runCatching {
            JSONObject(String(messageEvent.data, StandardCharsets.UTF_8))
        }.getOrElse { JSONObject() }
        val requestId = request.optString(CompanionProtocol.FIELD_REQUEST_ID, "unknown")

        runBlocking(Dispatchers.IO) {
            val response = runCatching { handle(messageEvent.path, request) }
                .fold(
                    onSuccess = { body ->
                        body.put(CompanionProtocol.FIELD_REQUEST_ID, requestId)
                            .put(CompanionProtocol.FIELD_OK, true)
                    },
                    onFailure = { error ->
                        JSONObject()
                            .put(CompanionProtocol.FIELD_REQUEST_ID, requestId)
                            .put(CompanionProtocol.FIELD_OK, false)
                            .put(
                                CompanionProtocol.FIELD_ERROR,
                                error.localizedMessage ?: "El reloj no pudo completar la solicitud."
                            )
                    }
                )
            // Si el teléfono se fue, no hay a quién contestar. Una excepción aquí cerraría la app entera, también en plena llamada.
            runCatching {
                awaitTask(
                    Wearable.getMessageClient(this@WatchCompanionService).sendMessage(
                        messageEvent.sourceNodeId,
                        responsePath,
                        response.toString().toByteArray(StandardCharsets.UTF_8)
                    )
                )
            }.onFailure { DiagnosticStore(this@WatchCompanionService).record("companion_reply_failed", mapOf("type" to it.javaClass.simpleName)) }
        }
    }

    private fun handle(path: String, request: JSONObject): JSONObject = when (path) {
        CompanionProtocol.SETTINGS_REQUEST_PATH -> settingsResponse()
        CompanionProtocol.SETTINGS_UPDATE_PATH -> {
            val settings = request.optJSONObject(CompanionProtocol.FIELD_SETTINGS)
                ?: error("La configuración está vacía.")
            WatchSettingsStore(this).applyJson(settings)
            DiagnosticStore(this).record("settings_updated_from_phone")
            settingsResponse()
        }
        CompanionProtocol.API_KEY_UPDATE_PATH -> {
            val keyStore = ApiKeyStore(this)
            if (request.optBoolean(CompanionProtocol.FIELD_CLEAR, false)) {
                keyStore.clear()
                DiagnosticStore(this).record("watch_api_key_cleared_from_phone")
            } else {
                val key = request.optString(CompanionProtocol.FIELD_API_KEY).trim()
                require(key.isNotEmpty()) { "La API key está vacía." }
                keyStore.save(key)
                DiagnosticStore(this).record("watch_api_key_updated_from_phone")
            }
            settingsResponse()
        }
        CompanionProtocol.DIAGNOSTICS_REQUEST_PATH -> diagnosticsResponse()
        CompanionProtocol.COMMAND_PATH -> {
            when (request.optString(CompanionProtocol.FIELD_COMMAND)) {
                CompanionProtocol.COMMAND_MAXIMIZE_VOLUME -> maximizeVolume()
                CompanionProtocol.COMMAND_PREVIEW_VOICE -> previewVoice()
                else -> error("Comando auxiliar desconocido.")
            }
            JSONObject()
        }
        else -> error("Ruta auxiliar desconocida.")
    }

    private fun settingsResponse(): JSONObject = JSONObject().put(
        CompanionProtocol.FIELD_SETTINGS,
        WatchSettingsStore(this).toJson(ApiKeyStore(this).hasKey())
            .put("usage", com.oficial.gemini.presentation.UsageMeter(this).label())
    )

    private fun diagnosticsResponse(): JSONObject {
        val conversation = ConversationStore(this).load()
        val packageInfo = packageManager.getPackageInfo(packageName, 0)
        val diagnostics = JSONObject()
            .put("generatedAt", isoTime(System.currentTimeMillis()))
            .put("manufacturer", Build.MANUFACTURER)
            .put("model", Build.MODEL)
            .put("sdk", Build.VERSION.SDK_INT)
            .put("appVersion", packageInfo.versionName)
            .put("hasApiKey", ApiKeyStore(this).hasKey())
            .put("conversationModelItems", conversation.modelHistory.size)
            .put("conversationUiMessages", conversation.chatMessages.size)
            .put("settings", WatchSettingsStore(this).toJson(ApiKeyStore(this).hasKey()))
            .put("events", DiagnosticStore(this).entries())
        return JSONObject().put(CompanionProtocol.FIELD_DIAGNOSTICS, diagnostics)
    }

    private fun maximizeVolume() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.setStreamVolume(
            AudioManager.STREAM_MUSIC,
            audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
            0
        )
        DiagnosticStore(this).record("system_volume_maximized_from_phone")
    }

    private fun previewVoice() {
        val settings = WatchSettingsStore(this).load()
        lateinit var engine: TextToSpeech
        // El motor puede tardar segundos en contestar, y este aviso llega en el hilo de la pantalla.
        fun decir(status: Int) {
            if (status != TextToSpeech.SUCCESS) {
                engine.shutdown()
                return
            }
            engine.language = Idioma.locale
            engine.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            engine.voices?.firstOrNull { it.name == settings.voiceName && it.locale.language == Idioma.locale.language }?.let { engine.voice = it }
            engine.setSpeechRate(settings.speechRate)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) = engine.shutdown()
                @Deprecated("Deprecated by Android")
                override fun onError(utteranceId: String?) = engine.shutdown()
            })
            val pedido = engine.speak(
                tr("Así sonará mi voz al leer tus respuestas."),
                TextToSpeech.QUEUE_FLUSH,
                Bundle().apply {
                    putFloat(
                        TextToSpeech.Engine.KEY_PARAM_VOLUME,
                        settings.speechVolume.coerceIn(0f, 1f)
                    )
                },
                "companion_voice_preview"
            )
            if (pedido != TextToSpeech.SUCCESS) engine.shutdown()
        }
        // Este servicio dura lo que tarda en atender el aviso, y la frase suena después.
        engine = TextToSpeech(applicationContext) { status -> thread(name = "voz") { decir(status) } }
        DiagnosticStore(this).record("voice_preview_requested_from_phone")
    }

    private fun responsePathFor(path: String): String? = when (path) {
        CompanionProtocol.SETTINGS_REQUEST_PATH -> CompanionProtocol.SETTINGS_RESPONSE_PATH
        CompanionProtocol.SETTINGS_UPDATE_PATH -> CompanionProtocol.SETTINGS_UPDATE_RESPONSE_PATH
        CompanionProtocol.API_KEY_UPDATE_PATH -> CompanionProtocol.API_KEY_UPDATE_RESPONSE_PATH
        CompanionProtocol.DIAGNOSTICS_REQUEST_PATH -> CompanionProtocol.DIAGNOSTICS_RESPONSE_PATH
        CompanionProtocol.COMMAND_PATH -> CompanionProtocol.COMMAND_RESPONSE_PATH
        else -> null
    }

    private fun isoTime(timeMillis: Long): String = SimpleDateFormat(
        "yyyy-MM-dd'T'HH:mm:ss.SSSZ",
        Locale.US
    ).format(Date(timeMillis))

    private suspend fun <T> awaitTask(task: com.google.android.gms.tasks.Task<T>): T =
        suspendCancellableCoroutine { continuation ->
            task.addOnSuccessListener { result ->
                if (continuation.isActive) continuation.resume(result) { _, _, _ -> }
            }
            task.addOnFailureListener { error ->
                if (continuation.isActive) continuation.resumeWith(Result.failure(error))
            }
        }
}

package com.oficial.gemini.presentation

import android.content.Context
import android.os.SystemClock
import com.oficial.gemini.core.security.ApiKeyStore
import com.oficial.gemini.core.network.*
import kotlinx.coroutines.*
import org.json.JSONObject

/** A bounded foreground session, with the same capture/dispatch behavior on either route. */
internal object LiveTranscriber {
    suspend fun transcribe(context: Context, onStage: (String, Long) -> Unit, onLevel: (Float) -> Unit,
        probeOnly: Boolean = false, phoneNode: String? = null, preview: (String) -> Unit = {}, lease: LiveLease? = null): String {
        val started = SystemClock.elapsedRealtime()
        var connection: LiveConnection? = null
        try {
            return withTimeout(25_000) { withContext(Dispatchers.IO) session@{
                val frames = kotlinx.coroutines.channels.Channel<ByteArray>(150) // 7.5 s, 240 KB max
                if (!probeOnly) launch(Dispatchers.IO) {
                    if (context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                        throw VoiceCaptureException("Se necesita permiso de micrófono para escuchar la instrucción.")
                    VoiceRecorder.captureUntilSilence(onPcm = {
                        if (!frames.trySend(it).isSuccess) throw LiveFailure("connection", "La conexión no sigue el dictado.")
                    }, retainWav = false, onReady = {
                        onStage("microphone_ready", SystemClock.elapsedRealtime() - started)
                    }, onLevel = onLevel)
                    onStage("live_capture_complete", SystemClock.elapsedRealtime() - started)
                    frames.close()
                }
                val live = withTimeout(7_000) {
                    val opened = if (phoneNode != null) PhoneLiveConnection.open(context, phoneNode).also { it.preview = preview }
                    else {
                        val key = ApiKeyStore(context).load()?.takeIf(String::isNotBlank)
                            ?: throw LiveFailure("credentials", "Live necesita tu API key guardada en el reloj.")
                        lease?.take(key, preview)?.also { onStage("live_reused", SystemClock.elapsedRealtime() - started) }
                            ?: GeminiLiveConnection(key, preview = preview)
                    }
                    connection = opened
                    opened.ready.await()
                    opened
                }
                onStage("live_connection_ready", SystemClock.elapsedRealtime() - started)
                if (probeOnly) return@session "ready"
                val sender = launch(Dispatchers.IO) {
                    var bytes = 0L
                    for (pcm in frames) {
                        ensureActive()
                        live.audio(pcm)
                        bytes += pcm.size
                    }
                    live.endAudio()
                    onStage("live_audio_ms", bytes / 32)
                    val sentAt = SystemClock.elapsedRealtime()
                    if (withTimeoutOrNull(4_000) { live.transcript.await() } == null) {
                        onStage("live_finalization_timeout", SystemClock.elapsedRealtime() - sentAt)
                        throw LiveFailure("timeout", "Live no devolvió el texto final a tiempo. No envié ninguna orden.")
                    }
                    onStage("live_finalization_wait", SystemClock.elapsedRealtime() - sentAt)
                }
                live.transcript.await().also {
                    sender.join()
                    ensureActive()
                    if (live is GeminiLiveConnection && lease != null) { lease.hold(live); connection = null }
                    onStage("live_final_text", SystemClock.elapsedRealtime() - started)
                }
            } }
        } catch (_: SecurityException) {
            throw VoiceCaptureException("El reloj no permitió acceder al micrófono. Revisa su permiso.")
        } catch (_: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            throw LiveFailure("timeout", "Live tardó demasiado. No envié ninguna orden.")
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { connection?.close() }
            onStage("live_session_closed", SystemClock.elapsedRealtime() - started)
        }
    }
}

internal fun liveSetup(): JSONObject = GeminiLiveConnection.setup()
internal fun liveFinalTranscript(event: JSONObject): String? = GeminiLiveConnection.finalTranscript(event)

package com.oficial.gemini.proxy

import com.google.android.gms.wearable.*
import com.oficial.gemini.core.idioma.Idioma
import com.oficial.gemini.core.network.*
import com.oficial.gemini.core.proxy.LiveBridgeProtocol as Protocol
import com.oficial.gemini.core.security.ApiKeyStore
import com.oficial.gemini.companion.PhoneDiagnosticStore
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/** Woken by the paired app only. No permanent service, polling, phone microphone or stored audio. */
class PhoneLiveService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != Protocol.HEALTH) return
        PhoneDiagnosticStore(this).record("phone_live_health_received")
        val id = event.data.toString(Charsets.UTF_8).take(80)
        val reply = JSONObject().put("id", id).put("internet", hasValidatedInternet(this))
            .put("key", runCatching { ApiKeyStore(this).hasKey() }.getOrDefault(false)).put("live", true)
        Wearable.getMessageClient(this).sendMessage(event.sourceNodeId, Protocol.HEALTH_REPLY, reply.toString().toByteArray())
    }

    override fun onChannelOpened(channel: ChannelClient.Channel) {
        if (!channel.path.startsWith(Protocol.CHANNEL)) return
        val channels = Wearable.getChannelClient(this)
        if (!active.compareAndSet(false, true)) { channels.close(channel); return }
        runBlocking(Dispatchers.IO) {
            val handler = android.os.Handler(android.os.Looper.getMainLooper())
            val deadline = Runnable { channels.close(channel) }
            handler.postDelayed(deadline, 25_000) // Also unblocks channel I/O if its peer stops reading.
            val workers = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            var input: DataInputStream? = null
            var output: DataOutputStream? = null
            var live: GeminiLiveConnection? = null
            val started = android.os.SystemClock.elapsedRealtime()
            val diagnostics = PhoneDiagnosticStore(this@PhoneLiveService)
            diagnostics.record("phone_live_open", mapOf("session" to channel.path.substringAfterLast('/')))
            try {
                withTimeout(25_000) {
                    output = DataOutputStream(channels.getOutputStream(channel).await())
                    input = DataInputStream(channels.getInputStream(channel).await())
                    if (!hasValidatedInternet(this@PhoneLiveService)) throw LiveFailure("connection", "El teléfono no tiene internet validado.")
                    val key = ApiKeyStore(this@PhoneLiveService).load()?.takeIf(String::isNotBlank)
                        ?: throw LiveFailure("credentials", "El teléfono no tiene API key guardada.")
                    val previews = kotlinx.coroutines.channels.Channel<String>(kotlinx.coroutines.channels.Channel.CONFLATED)
                    val connection = GeminiLiveConnection(key, Protocol.language(channel.path) ?: Idioma.actual) { previews.trySend(it) }.also { live = it }
                    withTimeout(7_000) { connection.ready.await() }
                    Protocol.write(output!!, JSONObject().put("ready", true).toString().toByteArray())
                    val previewWorker = workers.launch {
                        for (part in previews) {
                            runCatching { Protocol.write(output!!, JSONObject().put("preview", part).toString().toByteArray()) }
                            delay(160)
                        }
                    }
                    workers.launch {
                        try {
                            var total = 0
                            while (isActive) {
                                val pcm = Protocol.read(input!!)
                                if (pcm.isEmpty()) { connection.endAudio(); break }
                                total += pcm.size
                                require(total <= Protocol.MAX_PCM_BYTES && pcm.size % 2 == 0)
                                connection.audio(pcm)
                            }
                        } catch (_: Exception) {
                            connection.transcript.completeExceptionally(LiveFailure("connection", "Se interrumpió el audio del reloj."))
                        }
                    }
                    val text = connection.transcript.await()
                    previewWorker.cancelAndJoin()
                    Protocol.write(output!!, JSONObject().put("text", text).toString().toByteArray())
                }
            } catch (error: Exception) {
                val kind = (error as? LiveFailure)?.kind ?: "connection"
                runCatching { output?.let { Protocol.write(it, JSONObject().put("error", kind)
                    .put("message", (error as? LiveFailure)?.message ?: "La sesión Live del teléfono se interrumpió.").toString().toByteArray()) } }
                diagnostics.record("phone_live_error", mapOf("kind" to kind))
            } finally {
                handler.removeCallbacks(deadline)
                live?.close()
                channels.close(channel)
                runCatching { input?.close() }
                runCatching { output?.close() }
                workers.cancel()
                active.set(false)
                diagnostics.record("phone_live_closed", mapOf("elapsedMs" to (android.os.SystemClock.elapsedRealtime() - started)))
            }
        }
    }
    companion object { private val active = AtomicBoolean(false) }
}

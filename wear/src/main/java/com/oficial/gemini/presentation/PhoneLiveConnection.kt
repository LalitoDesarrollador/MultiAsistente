package com.oficial.gemini.presentation

import android.content.Context
import com.google.android.gms.wearable.*
import com.oficial.gemini.core.idioma.Idioma
import com.oficial.gemini.core.network.LiveConnection
import com.oficial.gemini.core.network.LiveFailure
import com.oficial.gemini.core.proxy.LiveBridgeProtocol as Protocol
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.UUID

internal data class PhoneInternet(val node: String? = null, val online: Boolean = false,
    val hasKey: Boolean = false, val live: Boolean = false)

internal suspend fun probePhoneInternet(context: Context): PhoneInternet = withTimeoutOrNull(2_000) {
    val messages = Wearable.getMessageClient(context)
    val nodes = Wearable.getCapabilityClient(context).getCapability("gemini_phone_proxy", CapabilityClient.FILTER_REACHABLE).await().nodes
    val node = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull()
        ?: return@withTimeoutOrNull PhoneInternet()
    val id = UUID.randomUUID().toString()
    val result = CompletableDeferred<PhoneInternet>()
    val listener = MessageClient.OnMessageReceivedListener { event ->
        if (event.sourceNodeId == node.id && event.path == Protocol.HEALTH_REPLY) {
            val json = runCatching { JSONObject(event.data.toString(Charsets.UTF_8)) }.getOrNull()
            if (json?.optString("id") == id) result.complete(PhoneInternet(node.id,
                json.optBoolean("internet"), json.optBoolean("key"), json.optBoolean("live")))
        }
    }
    try {
        messages.addListener(listener).await()
        messages.sendMessage(node.id, Protocol.HEALTH, id.toByteArray()).await()
        result.await()
    } finally { messages.removeListener(listener) }
} ?: PhoneInternet()

/** Raw PCM over one ordered Bluetooth channel; bounded queues, never persisted audio. */
internal class PhoneLiveConnection private constructor(
    private val channels: ChannelClient, private val channel: ChannelClient.Channel,
    private val input: DataInputStream, private val output: DataOutputStream
) : LiveConnection {
    override val ready = CompletableDeferred<Unit>()
    override val transcript = CompletableDeferred<String>()
    @Volatile var preview: (String) -> Unit = {}
    private val workers = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queue = Channel<ByteArray>(150)
    private fun fail(error: LiveFailure) {
        ready.completeExceptionally(error)
        transcript.completeExceptionally(error)
    }
    init {
        workers.launch {
            try { for (bytes in queue) Protocol.write(output, bytes) }
            catch (_: Exception) { fail(LiveFailure("connection", "Se perdió la conexión de audio con el teléfono.")) }
        }
        workers.launch {
            try {
                while (isActive) {
                    val event = JSONObject(Protocol.read(input).toString(Charsets.UTF_8))
                    if (event.has("error")) {
                        fail(LiveFailure(event.optString("error"), event.optString("message", "Falló Live en el teléfono.")))
                        break
                    }
                    if (event.optBoolean("ready")) ready.complete(Unit)
                    if (event.has("preview")) preview(event.optString("preview"))
                    event.optString("text").trim().takeIf(String::isNotEmpty)?.let { transcript.complete(it) }
                    if (transcript.isCompleted) break
                }
            } catch (_: Exception) { fail(LiveFailure("connection", "Se perdió la respuesta Live del teléfono.")) }
        }
    }
    override fun audio(pcm: ByteArray) {
        if (!queue.trySend(pcm).isSuccess) throw LiveFailure("connection", "Bluetooth no puede seguir el audio; no envié la orden.")
    }
    override fun endAudio() = audio(ByteArray(0))
    override fun close() {
        queue.close()
        channels.close(channel)
        runCatching { input.close() }
        runCatching { output.close() }
        workers.cancel()
    }
    companion object {
        suspend fun open(context: Context, node: String): PhoneLiveConnection {
            val channels = Wearable.getChannelClient(context)
            val opening = channels.openChannel(node, Protocol.channel(Idioma.actual, UUID.randomUUID().toString()))
            val channel = try { opening.await() }
                catch (error: Exception) { opening.addOnSuccessListener { channels.close(it) }; throw error } // Si se abre tarde, que no ocupe el teléfono.
            try {
                return PhoneLiveConnection(channels, channel, DataInputStream(channels.getInputStream(channel).await()),
                    DataOutputStream(channels.getOutputStream(channel).await()))
            } catch (error: Exception) { channels.close(channel); throw error }
        }
    }
}

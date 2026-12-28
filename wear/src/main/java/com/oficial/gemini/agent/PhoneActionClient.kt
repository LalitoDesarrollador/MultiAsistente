package com.oficial.gemini.agent

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import com.oficial.gemini.core.proxy.ProxyProtocol
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import org.json.JSONObject

class PhoneActionClient(context: Context) {
    private val appContext = context.applicationContext
    private val messageClient = Wearable.getMessageClient(appContext)

    fun execute(action: String, arguments: JSONObject): JSONObject {
        var sendAttempted = false
        return runCatching {
        val homeAction = action == "home_control"
        val started = android.os.SystemClock.elapsedRealtime()
        val diagnostics = com.oficial.gemini.presentation.DiagnosticStore(appContext)
        diagnostics.record("phone_action_started", mapOf("action" to action))
        fun timeoutMillis(): Long = if (homeAction)
            (12_000 - (android.os.SystemClock.elapsedRealtime() - started)).coerceAtLeast(1) else 5_000
        val capability = Tasks.await(
            Wearable.getCapabilityClient(appContext).getCapability(
                PhoneProxyClient.PHONE_PROXY_CAPABILITY,
                CapabilityClient.FILTER_REACHABLE
            ),
            if (homeAction) 2_000 else timeoutMillis(),
            TimeUnit.MILLISECONDS
        )
        val node = capability.nodes.firstOrNull { it.isNearby }
            ?: capability.nodes.firstOrNull()
            ?: error("El teléfono no está conectado.")
        val requestId = UUID.randomUUID().toString()
        diagnostics.record("phone_discovered", mapOf("elapsedMs" to (android.os.SystemClock.elapsedRealtime() - started), "requestId" to requestId))
        val responseFuture = CompletableFuture<JSONObject>()
        val listener = MessageClient.OnMessageReceivedListener { event ->
            if (event.path != ProxyProtocol.ACTION_RESPONSE_PATH || event.sourceNodeId != node.id) return@OnMessageReceivedListener
            val response = runCatching {
                JSONObject(String(event.data, StandardCharsets.UTF_8))
            }.getOrNull() ?: return@OnMessageReceivedListener
            if (response.optString(ProxyProtocol.FIELD_REQUEST_ID) == requestId) {
                responseFuture.complete(response)
            }
        }

        try {
            messageClient.addListener(listener).let { Tasks.await(it, if (homeAction) 1_000 else timeoutMillis(), TimeUnit.MILLISECONDS) }
            if (homeAction && timeoutMillis() < 9_000) error("El teléfono tardó demasiado en conectarse.")
            val payload = JSONObject()
                .put(ProxyProtocol.FIELD_REQUEST_ID, requestId)
                .put(ProxyProtocol.FIELD_ACTION, action)
                .put(ProxyProtocol.FIELD_ARGUMENTS, JSONObject(arguments.toString()))
                .put("issuedAt", System.currentTimeMillis())
                .toString()
                .toByteArray(StandardCharsets.UTF_8)
            sendAttempted = true
            Tasks.await(
                messageClient.sendMessage(node.id, ProxyProtocol.ACTION_PATH, payload),
                timeoutMillis(),
                TimeUnit.MILLISECONDS
            )
            diagnostics.record("phone_action_sent", mapOf("requestId" to requestId, "elapsedMs" to (android.os.SystemClock.elapsedRealtime() - started)))
            responseFuture.get(timeoutMillis(), TimeUnit.MILLISECONDS)
                .optJSONObject(ProxyProtocol.FIELD_BODY)
                ?: error("El teléfono devolvió una respuesta inválida.")
        } finally {
            diagnostics.record("phone_action_finished", mapOf("requestId" to requestId, "elapsedMs" to (android.os.SystemClock.elapsedRealtime() - started)))
            messageClient.removeListener(listener)
        }
    }.getOrElse {
        JSONObject().put("status", "error").put(
            "message",
            if (action == "home_control" && !sendAttempted) "El teléfono no está disponible; no envié la orden."
            else if (action == "home_control") "No llegó confirmación del teléfono. Comprueba el dispositivo; no repetí la orden."
            else if (action in setOf("control_media", "poweramp_playlist") && sendAttempted)
                "No llegó confirmación del teléfono. Comprueba la reproducción; no repetí la orden."
            else if (sendAttempted) "No llegó confirmación del teléfono. Míralo ahí: no repetí la orden."
            else "El teléfono no está disponible; no envié la orden."
        )
    }

    }
}

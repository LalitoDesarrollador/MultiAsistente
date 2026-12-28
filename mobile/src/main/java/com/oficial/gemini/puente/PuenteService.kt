package com.oficial.gemini.puente

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.oficial.gemini.companion.EstadoTelefono
import com.oficial.gemini.companion.Puente
import com.oficial.gemini.core.puente.Canal
import com.oficial.gemini.core.puente.PuenteProtocolo
import org.json.JSONObject
import java.net.Inet4Address
import java.util.concurrent.TimeUnit

/** Dice al reloj emparejado cómo llegar al ayudante y le pasa su canal de voz. Solo despierta cuando el reloj lo pide. */
class PuenteService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != PuenteProtocolo.PEDIR) return
        val saved = PuenteProvider.preferences(this)
        val reply = JSONObject().put("id", event.data.toString(Charsets.UTF_8).take(80))
        val fallo = if (EstadoTelefono.puente(this) == Puente.ACTIVO) null else activar(event)
        val key = saved.getString(PuenteProvider.KEY, null)
        val port = saved.getInt(PuenteProvider.PORT, 0)
        when {
            fallo != null -> reply.put("error", fallo.reloj)
            // Sin Wi-Fi en el teléfono no hay «host»: el reloj solo usa el canal.
            else -> reply.put("version", Canal.VERSION).put("host", wifiAddress()).put("puerto", port).put("clave", key)
        }
        // Este método ya corre fuera del hilo principal; se espera para que el servicio no muera antes de responder.
        runCatching {
            Tasks.await(Wearable.getMessageClient(this).sendMessage(event.sourceNodeId, PuenteProtocolo.DATOS, reply.toString().toByteArray()), 5, TimeUnit.SECONDS)
        }
    }

    override fun onChannelOpened(channel: ChannelClient.Channel) {
        if (channel.path == PuenteProtocolo.AUDIO) PuenteRele.unir(applicationContext, channel)
    }

    /** Lo activa mientras el reloj espera. Devuelve por qué no se pudo, o null si ya funciona. */
    private fun activar(event: MessageEvent): Activacion? {
        Activador.falloReciente()?.let { return it }
        if (!Activador.vinculado(this)) return Activacion.SIN_VINCULAR
        Wearable.getMessageClient(this).sendMessage(event.sourceNodeId, PuenteProtocolo.ESPERA, event.data)
        val intento = Activador.activar(this)
        ActivarJob.acompanar(this)
        return runCatching { intento.get(Activador.PLAZO_S, TimeUnit.SECONDS) }.getOrDefault(Activacion.FALLO).takeIf { it != Activacion.ACTIVO && it != Activacion.OCUPADO }
    }

    @Suppress("DEPRECATION") // La Wi-Fi puede no ser la red activa, p. ej. con una VPN encima.
    private fun wifiAddress(): String? {
        val manager = getSystemService(ConnectivityManager::class.java)
        return manager.allNetworks.filter { network ->
            manager.getNetworkCapabilities(network)?.let {
                it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            } == true
        }.flatMap { manager.getLinkProperties(it)?.linkAddresses.orEmpty() }
            .map { it.address }.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
    }
}

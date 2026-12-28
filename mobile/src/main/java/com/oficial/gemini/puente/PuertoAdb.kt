package com.oficial.gemini.puente

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.SystemClock
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.concurrent.CompletableFuture
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** La depuración inalámbrica usa un puerto distinto cada vez y lo anuncia por la red local, igual que la del reloj y la de otros equipos. */
internal object PuertoAdb {
    /** El puerto de este teléfono, o null si no lo anuncia dentro de [plazoMs]. Bloquea. */
    @Suppress("DEPRECATION") // resolveService es la única que hay en Android 11.
    fun buscar(context: Context, plazoMs: Long): Int? {
        val nsd = context.getSystemService(NsdManager::class.java) ?: return null
        val limite = SystemClock.elapsedRealtime() + plazoMs
        val vistos = LinkedBlockingQueue<NsdServiceInfo>()
        val busqueda = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(servicio: NsdServiceInfo) { vistos += servicio }
            override fun onServiceLost(servicio: NsdServiceInfo) {}
            override fun onDiscoveryStarted(tipo: String) {}
            override fun onDiscoveryStopped(tipo: String) {}
            override fun onStartDiscoveryFailed(tipo: String, error: Int) {}
            override fun onStopDiscoveryFailed(tipo: String, error: Int) {}
        }
        nsd.discoverServices(TIPO, NsdManager.PROTOCOL_DNS_SD, busqueda)
        try {
            while (true) {
                val queda = limite - SystemClock.elapsedRealtime()
                val servicio = (if (queda > 0) vistos.poll(queda, TimeUnit.MILLISECONDS) else null) ?: return null
                val hallado = CompletableFuture<NsdServiceInfo?>()
                nsd.resolveService(servicio, object : NsdManager.ResolveListener {
                    override fun onServiceResolved(info: NsdServiceInfo) { hallado.complete(info) }
                    override fun onResolveFailed(info: NsdServiceInfo, error: Int) { hallado.complete(null) }
                })
                val info = runCatching { hallado.get(2, TimeUnit.SECONDS) }.getOrNull()
                val ajeno = info?.host?.let { !esMia(it) } ?: false
                if (info != null && !ajeno && abierto(info.port)) return info.port
                // Recién encendida, la red puede recordar aún el puerto anterior: se vuelve a preguntar.
                if (!ajeno) { Thread.sleep(400); vistos += servicio }
            }
        } finally { runCatching { nsd.stopServiceDiscovery(busqueda) } }
    }

    private fun esMia(ip: InetAddress) = NetworkInterface.getNetworkInterfaces().asSequence().flatMap { it.inetAddresses.asSequence() }.any { it.address.contentEquals(ip.address) }
    private fun abierto(puerto: Int) = runCatching { Socket().use { it.connect(InetSocketAddress("127.0.0.1", puerto), 500) } }.isSuccess
    private const val TIPO = "_adb-tls-connect._tcp"
}

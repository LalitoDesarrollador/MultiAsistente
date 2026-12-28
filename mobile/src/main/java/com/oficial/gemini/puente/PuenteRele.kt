package com.oficial.gemini.puente

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.Wearable
import com.oficial.gemini.core.idioma.tr
import java.io.Closeable
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Une el canal del reloj con el [Ayudante], que corre en este mismo teléfono pero no puede usar el enlace del reloj.
 * Pasa bytes ya cifrados de un lado a otro: ni los entiende ni los guarda.
 */
internal object PuenteRele {
    private const val TAG = "Puente"
    private const val CIERRE_S = 5L
    private var activos = 0
    private var servicio: Service? = null

    /** Bloquea hasta que el ayudante contesta, para que Android no dé por terminado el aviso del reloj antes de tiempo. */
    fun unir(context: Context, channel: ChannelClient.Channel) {
        val client = Wearable.getChannelClient(context)
        try {
            val entrada = Tasks.await(client.getInputStream(channel), 3, TimeUnit.SECONDS)
            val salida = Tasks.await(client.getOutputStream(channel), 3, TimeUnit.SECONDS)
            unir(entrada, salida, { client.close(channel); runCatching { entrada.close() }; runCatching { salida.close() } },
                PuenteProvider.preferences(context).getInt(PuenteProvider.PORT, 0)) { PuenteProvider.ofrecer() }
        } catch (error: Exception) {
            Log.w(TAG, "relé: ${error.javaClass.simpleName} ${error.message}")
            client.close(channel)
        }
    }

    private class Extremo(val entrada: InputStream, val salida: OutputStream, val cierre: Closeable, val alContestar: () -> Unit = {})

    private fun porRed(puerto: Int): Extremo {
        val socket = Socket()
        try {
            socket.tcpNoDelay = true
            socket.connect(InetSocketAddress("127.0.0.1", puerto), 500) // dentro del teléfono tarda 1 ms, o está cortado
            return Extremo(socket.getInputStream(), socket.getOutputStream(), socket)
        } catch (error: Exception) { socket.close(); throw error }
    }

    private fun sinRed(oferta: PuenteProvider.Companion.Oferta): Extremo {
        val canal = oferta.mio
        return Extremo(FileInputStream(canal.fileDescriptor), FileOutputStream(canal.fileDescriptor), {
            // shutdown despierta a quien esté leyendo en los dos lados; close, no.
            synchronized(canal) { if (canal.fileDescriptor.valid()) { runCatching { Os.shutdown(canal.fileDescriptor, OsConstants.SHUT_RDWR) }; canal.close(); oferta.suyo.close() } }
        }, { oferta.suyo.close() })
    }

    fun unir(entrada: InputStream, salida: OutputStream, cierre: Closeable, puerto: Int, ofrecer: () -> PuenteProvider.Companion.Oferta? = { null }) {
        val ayudante = try { porRed(puerto) } catch (error: Exception) {
            // Si lo rechaza, el ayudante no está; si no contesta, es Android quien corta el paso.
            val canal = if (error is ConnectException) null else runCatching(ofrecer).getOrNull()
            if (canal == null) { cierre.close(); throw error }
            Log.i(TAG, "relé sin red: ${error.javaClass.simpleName}")
            sinRed(canal)
        }
        synchronized(this) { activos++ }
        val contesta = CountDownLatch(1)
        val cae = CountDownLatch(1); val fin = CountDownLatch(2)
        fun pasar(nombre: String, de: InputStream, a: OutputStream, alPasar: () -> Unit = {}) = thread(name = nombre, isDaemon = true) {
            var total = 0L
            val motivo = try {
                val bloque = ByteArray(4_096)
                while (true) {
                    val n = de.read(bloque)
                    if (n < 0) break
                    a.write(bloque, 0, n); a.flush()
                    total += n; alPasar()
                }
                "fin"
            } catch (error: Exception) { "${error.javaClass.simpleName} ${error.message}" }
            // Si cae un lado, cae el otro: quien espera se entera enseguida y vuelve a conectar.
            ayudante.cierre.close(); cierre.close()
            Log.i(TAG, "relé $nombre: $total bytes, $motivo")
            contesta.countDown(); cae.countDown(); fin.countDown()
        }
        pasar("del reloj", entrada, ayudante.salida)
        pasar("al reloj", ayudante.entrada, salida) { ayudante.alContestar(); contesta.countDown() }
        thread(name = "relé", isDaemon = true) {
            // Con un lado cerrado la llamada acabó, aunque el otro lector no despierte: sin plazo, el aviso se quedaría para siempre.
            cae.await(); fin.await(CIERRE_S, TimeUnit.SECONDS)
            synchronized(this) { if (--activos == 0) { servicio?.stopSelf(); servicio = null } }
        }
        contesta.await(5, TimeUnit.SECONDS)
    }

    /** El servicio ya arrancó. Si la llamada terminó antes, no hace falta. */
    @Synchronized internal fun sostener(service: Service) { if (activos > 0) servicio = service else service.stopSelf() }
    @Synchronized internal fun soltar(service: Service) { if (servicio === service) servicio = null }
}

/** Mantiene despierta la app mientras dura la llamada del reloj. Lo arranca el ayudante: a una app en segundo plano Android no se lo permite. */
class PuenteAudioService : Service() {
    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CANAL, tr("Llamadas desde el reloj"), NotificationManager.IMPORTANCE_MIN))
        startForeground(1, Notification.Builder(this, CANAL).setSmallIcon(com.oficial.gemini.core.R.drawable.icono_aviso)
            .setContentTitle(tr("Hablando desde el reloj")).build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        PuenteRele.sostener(this)
        return START_NOT_STICKY
    }

    override fun onDestroy() = PuenteRele.soltar(this)

    private companion object { const val CANAL = "puente" }
}

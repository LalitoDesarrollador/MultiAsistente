package com.oficial.gemini.puente

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import com.oficial.gemini.companion.EstadoTelefono
import com.oficial.gemini.companion.Puente

/**
 * Activa el puente cuando nadie mira: al arrancar el teléfono, al actualizar la app o cuando el reloj lo pide. Mientras un trabajo corre,
 * Android deja a la app usar la red aunque esté en segundo plano o con ahorro de batería, y espera él solo a que haya Wi-Fi.
 */
class ActivarJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val reiniciar = params.extras.getInt(REINICIAR) == 1
        Activador.activar(this, reiniciar).thenAccept { fin ->
            val intento = params.extras.getInt(INTENTO)
            if (intento < INTENTOS && repetir(fin, reiniciar, EstadoTelefono.puente(this) == Puente.ACTIVO)) programar(this, reiniciar, espera = 30_000L shl intento, intento = intento + 1)
            jobFinished(params, false)
        }
        return true
    }

    override fun onNetworkChanged(params: JobParameters) {} // el intento ya se las arregla si la red cambia

    /** El intento sigue su curso en su hilo; si Android corta antes, se repite más tarde. */
    override fun onStopJob(params: JobParameters) = params.jobId == ACTIVAR

    companion object {
        private const val ACTIVAR = 41; private const val AHORA = 43
        private const val INTENTO = "intento"; private const val REINICIAR = "reiniciar"
        private const val INTENTOS = 4 // 30 s, 1, 2 y 4 min

        /** Al actualizar la app, que el puente funcione no basta: puede ser el ayudante de la versión anterior, que sigue vivo. */
        internal fun repetir(fin: Activacion, reiniciar: Boolean, activo: Boolean) = fin.pasajero && (reiniciar || !activo)

        private fun wifi() = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build()
        private fun trabajo(context: Context, id: Int) = JobInfo.Builder(id, ComponentName(context, ActivarJob::class.java)).setRequiredNetwork(wifi())

        /** Con ahorro de batería, o si hace días que no se abre la app, Android no da red a los trabajos normales; a estos sí. */
        private fun JobInfo.Builder.urgente() = apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setExpedited(true) }

        /** Sustituye al que hubiera pendiente. No hace nada si la app no está vinculada. */
        fun programar(context: Context, reiniciar: Boolean = false, espera: Long = 0, intento: Int = 0) {
            if (!Activador.vinculado(context)) return
            val extras = android.os.PersistableBundle().apply { putInt(INTENTO, intento); putInt(REINICIAR, if (reiniciar) 1 else 0) }
            context.getSystemService(JobScheduler::class.java).schedule(trabajo(context, ACTIVAR).setExtras(extras).apply { if (espera > 0) setMinimumLatency(espera) else urgente() }.build())
        }

        /** Acompaña a un intento que ya empezó, para que tenga red mientras dura. */
        fun acompanar(context: Context) {
            val aviso = trabajo(context, AHORA).urgente().build()
            runCatching { context.getSystemService(JobScheduler::class.java).schedule(aviso) }
        }
    }
}

/** El teléfono acaba de arrancar o la app se acaba de actualizar. */
class ArranqueReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val actualizada = intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        if (!actualizada && intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val datos = PuenteProvider.preferences(context); val arranque = PuenteProvider.arranque(context)
        // El ayudante de antes de reiniciar ya no existe, y otra app puede tener ahora su puerto. Tampoco se sabe ya quién encendió la depuración.
        if (!actualizada && reinicio(datos.getInt(PuenteProvider.ARRANQUE, -1), arranque))
            datos.edit().remove(PuenteProvider.KEY).remove(Activador.ENCENDIDA).putInt(PuenteProvider.ARRANQUE, arranque).apply()
        ActivarJob.programar(context, reiniciar = actualizada)
    }

    companion object {
        /** Android repite el aviso de arranque al abrir una app que se forzó a detener: el teléfono no se reinició y el ayudante sigue vivo. */
        internal fun reinicio(visto: Int, actual: Int) = actual < 0 || visto != actual
    }
}

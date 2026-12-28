package com.oficial.gemini.puente

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.Process
import android.provider.Settings
import android.system.Os
import android.system.OsConstants
import android.system.StructTimeval
import com.oficial.gemini.core.puente.Canal
import java.net.SocketTimeoutException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Recibe del [Ayudante] el puerto y la clave de esta ejecución, y le entrega canales sin red. También le pide a la app que se vincule a ADB. Solo acepta a ADB (uid de shell). */
class PuenteProvider : ContentProvider() {
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        if (Binder.getCallingUid() != Process.SHELL_UID || method !in setOf("publicar", "recoger", "vincular", "desvincular", "activar")) throw SecurityException("Solo ADB")
        if (method == "recoger") return Bundle().apply { esperarOferta()?.let { putParcelable("canal", it.suyo); it.recogido.countDown() } }
        if (method == "vincular") return Bundle().apply {
            val fallo = runCatching { Activador.vincular(requireNotNull(context), requireNotNull(arg).toInt()) }.exceptionOrNull()
            putBoolean("listo", fallo == null); if (fallo != null) putString("causa", if (fallo is SocketTimeoutException) "nadie acepto el aviso" else fallo.toString())
        }
        if (method == "desvincular") return Bundle().apply { Activador.desvincular(requireNotNull(context)); putBoolean("listo", true) }
        // La primera vez Android pregunta también por la red Wi-Fi: se da tiempo a contestar.
        if (method == "activar") return Bundle().apply { putString("resultado", Activador.activar(requireNotNull(context), reiniciar = true, esperaRed = 60_000).get().name) }
        val port = extras?.getInt("puerto") ?: 0
        val key = extras?.getString("clave").orEmpty()
        require(port in 1..65535 && key.length == 64) { "Datos inválidos" }
        val saved = preferences(requireNotNull(context)).edit().putInt(PORT, port).putString(KEY, key)
            .putInt(VERSION, extras?.getInt("version") ?: 0).putInt(ARRANQUE, arranque(requireNotNull(context))).commit()
        return Bundle().apply { putBoolean("listo", saved) }
    }

    override fun onCreate() = true
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?) = null
    override fun getType(uri: Uri) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0

    companion object {
        const val PORT = "puerto"
        const val KEY = "clave"
        const val VERSION = "version"
        const val ARRANQUE = "arranque"
        /** [suyo] se cierra aquí cuando el ayudante ya contestó: mientras quede abierta esta copia, su muerte no se notaría en [mio]. */
        class Oferta(val mio: ParcelFileDescriptor, val suyo: ParcelFileDescriptor) { internal val recogido = CountDownLatch(1) }
        private val ofertas = java.util.ArrayDeque<Oferta>()
        private val llave = Object()
        private var turno = 0

        /** El ayudante espera aquí, sin gastar nada, a que haya un canal para él. Si llega otro ayudante, el anterior ya no existe y cede el turno. */
        private fun esperarOferta(): Oferta? = synchronized(llave) {
            val mio = ++turno
            llave.notifyAll()
            while (mio == turno && ofertas.isEmpty()) llave.wait()
            if (mio == turno) ofertas.poll() else null
        }

        /**
         * Otra vía hacia el ayudante, sin red: con el ahorro de batería o la app inactiva, Android le corta hasta 127.0.0.1.
         * El ayudante está esperando en [call] y recoge un extremo de un par de sockets. Devuelve los dos, o null si no viene a por él.
         */
        fun ofrecer(): Oferta? {
            val (mio, suyo) = ParcelFileDescriptor.createSocketPair()
            Os.setsockoptTimeval(suyo.fileDescriptor, OsConstants.SOL_SOCKET, OsConstants.SO_RCVTIMEO, StructTimeval.fromMillis(Canal.LECTURA_MS.toLong()))
            val esta = Oferta(mio, suyo)
            synchronized(llave) { ofertas.add(esta); llave.notifyAll() }
            val recogido = esta.recogido.await(2, TimeUnit.SECONDS)
            if (recogido || synchronized(llave) { !ofertas.remove(esta) }) return esta
            suyo.close(); mio.close()
            return null
        }

        /** Cuántas veces ha arrancado el teléfono, o -1 si no se puede saber. */
        fun arranque(context: Context) = runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1) }.getOrDefault(-1)

        fun preferences(context: Context) = context.getSharedPreferences("puente", Context.MODE_PRIVATE)
    }
}

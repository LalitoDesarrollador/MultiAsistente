package com.oficial.gemini.presentation

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import com.oficial.gemini.core.puente.Camino
import com.oficial.gemini.core.puente.Canal
import com.oficial.gemini.core.puente.Enlace
import com.oficial.gemini.core.puente.PuenteProtocolo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.random.Random

internal enum class FaseLlamada { REPOSO, ABRIENDO, LISTA, COLGANDO, TERMINADA, FALLO;
    val enCurso get() = this == ABRIENDO || this == LISTA || this == COLGANDO
}

internal data class EstadoLlamada(
    val fase: FaseLlamada = FaseLlamada.REPOSO,
    val texto: String = "",
    val microfono: Boolean = true,
    val responde: Boolean = false,
    val camino: String = "",
    val sinRed: Boolean = false
)

/**
 * Una llamada con la app oficial del teléfono (Gemini Live o Duet) usando el micrófono y el altavoz del reloj.
 * Independiente de Órbita. Cada objeto sirve para una sola llamada; no guarda audio.
 */
internal class LlamadaPuente(context: Context, private val app: Byte, private val vista: Int = 0) {
    private val context = context.applicationContext
    private val connectivity = this.context.getSystemService(ConnectivityManager::class.java)
    private val _estado = MutableStateFlow(EstadoLlamada(FaseLlamada.ABRIENDO, "Buscando el teléfono…"))
    val estado: StateFlow<EstadoLlamada> = _estado.asStateFlow()

    private val cola = Canal.Cola(10, 300, 10)
    private val compuerta = Canal.Compuerta()
    private val enlace = Enlace(listOf(Via("Bluetooth", ::porBluetooth), Via(WIFI, ::porWifi)), cola, Oidor(), NOTAS)
    @Volatile private var destino: Destino? = null
    @Volatile private var caducado = false   // el ayudante no reconoció la clave: quizá se reinició con otra
    @Volatile private var saliendo = false   // la esfera ya no está: solo falta que el teléfono cuelgue
    @Volatile private var colgando = false   // hay que colgar: desde aquí ya no se vuelve a pedir la llamada
    @Volatile private var pedida = false     // la petición de llamar pudo llegar al teléfono
    @Volatile private var confirmada = false // el teléfono contestó sobre esta llamada
    @Volatile private var acabada = false
    @Volatile private var cortar = false
    @Volatile private var corte = 0L         // desde cuándo no hay conexión; 0 si la hay
    /** Volumen de lo que se oye o se dice ahora, solo para dibujarlo. */
    @Volatile var nivel = 0
        private set
    private var hilo: Thread? = null
    private val id = Random.nextInt()        // distingue esta llamada de la anterior con la misma app

    /** [contestado]: lo dijo el teléfono, así que se llega a él. */
    private class Fallo(message: String, val contestado: Boolean = false) : Exception(message)
    private class Destino(val nodo: String, val host: String?, val puerto: Int, val clave: ByteArray)

    fun iniciar() { if (hilo == null) hilo = thread(name = "llamada", isDaemon = true) { correr() } }

    /** Cuelga y deja de escuchar. Se puede llamar varias veces y desde cualquier hilo. */
    fun cerrar() {
        if (saliendo) return
        saliendo = true
        pedirCierre()
    }

    /** Cuelga desde el botón: la esfera sigue a la vista hasta que el teléfono confirma. Con el candado, la petición de llamar no se cuela en medio. */
    @Synchronized fun colgar() {
        if (colgando) return
        if (pedida) _estado.update { if (it.fase.enCurso) it.copy(fase = FaseLlamada.COLGANDO, texto = "Colgando…", responde = false) else it }
        else terminar(FaseLlamada.TERMINADA, "Llamada terminada")
        pedirCierre()
    }

    /** Mientras responde, lo interrumpe; si no, pausa o reanuda el micrófono. */
    fun tocar() {
        val e = _estado.value
        if (e.fase != FaseLlamada.LISTA) return
        if (e.responde) { cortar = true; _estado.update { it.copy(microfono = true) } }
        else _estado.update { it.copy(microfono = !it.microfono) }
    }

    @Synchronized private fun pedirCierre() {
        if (colgando) return
        colgando = true
        if (!pedida) { hilo?.interrupt(); return }
        thread(name = "cierre", isDaemon = true) {
            // Si ahora no hay conexión, lo envía la siguiente. Sin reloj, el teléfono cuelga por su cuenta.
            enlace.enviar(Canal.CERRAR, Canal.entero(id))
            val limite = SystemClock.elapsedRealtime() + CIERRE_MS
            while (!acabada && SystemClock.elapsedRealtime() < limite) SystemClock.sleep(200)
            terminar(FaseLlamada.FALLO, "No confirmé el cuelgue: revisa el teléfono")
        }
    }

    @Synchronized private fun terminar(fase: FaseLlamada, texto: String) {
        if (acabada) return
        acabada = true
        NOTAS.poner("fin: $fase $texto")
        enlace.terminar()
        _estado.value = EstadoLlamada(fase, texto)
        // La esfera ya no está a la vista: que una llamada quizá abierta no pase inadvertida.
        if (fase == FaseLlamada.FALLO && saliendo && pedida) ContextCompat.getMainExecutor(context).execute {
            context.getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createOneShot(300, VibrationEffect.DEFAULT_AMPLITUDE))
            Toast.makeText(context, com.oficial.gemini.core.idioma.traducir(texto), Toast.LENGTH_LONG).show()
        }
    }

    private fun correr() {
        try {
            destino = pedirDestino(BUSQUEDA_MS)
            thread(name = "microfono", isDaemon = true) { microfono() }
            thread(name = "altavoz", isDaemon = true) { altavoz() }
            enlace.correr()
        } catch (_: InterruptedException) {
            // La esfera se cerró antes de conectar.
        } catch (error: Enlace.SinEnlace) {
            if (colgando) terminar(FaseLlamada.TERMINADA, "Sin conexión: el teléfono cuelga solo")
            else terminar(FaseLlamada.FALLO, if (error.hubo) "Se perdió la conexión: el teléfono cuelga solo"
                else (error.cause as? Fallo)?.message ?: "No alcanzo el teléfono: acércalo al reloj")
        } catch (error: Exception) {
            NOTAS.poner("fallo: ${error.javaClass.simpleName} ${error.message}")
            terminar(FaseLlamada.FALLO, (error as? Fallo)?.message ?: "No pude conectar con el teléfono")
        } finally {
            terminar(FaseLlamada.TERMINADA, "Llamada terminada")
        }
    }

    /** Pregunta a la app del teléfono cómo llegar al ayudante, por el enlace normal del reloj. */
    private fun pedirDestino(plazo: Long): Destino {
        val limite = SystemClock.elapsedRealtime() + plazo
        val messages = Wearable.getMessageClient(context)
        val nodes = Tasks.await(Wearable.getCapabilityClient(context)
            .getCapability("gemini_phone_proxy", CapabilityClient.FILTER_REACHABLE), 5, TimeUnit.SECONDS).nodes
        val node = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull() ?: throw Fallo("El teléfono no está conectado al reloj")
        val id = UUID.randomUUID().toString()
        val respuesta = CompletableFuture<JSONObject>()
        val activando = AtomicBoolean()
        val listener = MessageClient.OnMessageReceivedListener { event ->
            if (event.sourceNodeId == node.id && event.path == PuenteProtocolo.ESPERA && event.data.toString(Charsets.UTF_8) == id) {
                activando.set(true); avanzar(FaseLlamada.ABRIENDO, ACTIVANDO)
            }
            if (event.sourceNodeId == node.id && event.path == PuenteProtocolo.DATOS) {
                runCatching { JSONObject(event.data.toString(Charsets.UTF_8)) }.getOrNull()
                    ?.takeIf { it.optString("id") == id }?.let(respuesta::complete)
            }
        }
        val json = try {
            Tasks.await(messages.addListener(listener), 5, TimeUnit.SECONDS)
            var j: JSONObject? = null
            while (j == null) {
                // Un mensaje se puede perder: se repite, y vale cualquiera de las respuestas.
                try {
                    Tasks.await(messages.sendMessage(node.id, PuenteProtocolo.PEDIR, id.toByteArray()), 3, TimeUnit.SECONDS)
                    j = try { respuesta.get(3, TimeUnit.SECONDS) } catch (e: TimeoutException) { if (!activando.get()) throw e; respuesta.get(ACTIVAR_MS, TimeUnit.MILLISECONDS) }
                } catch (e: InterruptedException) { throw e } catch (_: Exception) {
                    if (SystemClock.elapsedRealtime() > limite) throw Fallo("El teléfono no respondió")
                    Thread.sleep(300)
                }
            }
            j
        } finally { messages.removeListener(listener) }
        if (json.has("error")) throw Fallo(json.optString("error"), contestado = true)
        if (json.optInt("version") != Canal.VERSION) throw Fallo("Actualiza la app del teléfono", contestado = true)
        return Destino(node.id, json.optString("host").ifEmpty { null }, json.getInt("puerto"), Canal.hex(json.getString("clave")))
    }

    private inner class Via(override val nombre: String, private val conectar: (Destino) -> Canal) : Camino {
        override fun abrir(): Canal {
            if (caducado) try { destino = pedirDestino(0); caducado = false } catch (e: Exception) {
                // Sin Bluetooth no hay a quién preguntar, pero lo que se sabía quizá valga: la Wi-Fi lo intenta con eso.
                if (e is InterruptedException || (e as? Fallo)?.contestado == true || nombre != WIFI || destino?.host == null) throw e
            }
            return conectar(checkNotNull(destino))
        }
    }

    private fun saludar(entrada: InputStream, salida: OutputStream, cierre: Closeable, clave: ByteArray): Canal =
        try { Canal.abrir(entrada, salida, cierre, clave, false) } catch (e: Exception) { caducado = true; throw e }

    /** Por el enlace que ya mantienen el reloj y el teléfono, que Wear OS lleva por Bluetooth si puede. La app del teléfono lo une al ayudante. */
    private fun porBluetooth(d: Destino): Canal {
        val client = Wearable.getChannelClient(context)
        val apertura = client.openChannel(d.nodo, PuenteProtocolo.AUDIO)
        val channel = try { Tasks.await(apertura, 6, TimeUnit.SECONDS) }
            catch (e: Exception) { apertura.addOnSuccessListener { client.close(it) }; throw e } // si se abre tarde, que no quede suelto
        try {
            val entrada = Tasks.await(client.getInputStream(channel), 3, TimeUnit.SECONDS)
            val salida = Tasks.await(client.getOutputStream(channel), 3, TimeUnit.SECONDS)
            return saludar(entrada, salida, { client.close(channel); runCatching { entrada.close() }; runCatching { salida.close() } }, d.clave)
        } catch (e: Exception) { client.close(channel); throw e }
    }

    /** De respaldo: directo al ayudante por la red de casa. Con el teléfono cerca, Wear OS apaga la Wi-Fi, así que se pide de forma expresa. */
    private fun porWifi(d: Destino): Canal {
        val host = d.host ?: run { caducado = true; throw IOException("el teléfono no tiene Wi-Fi") }
        val red = CompletableFuture<Network>()
        val callback = object : ConnectivityManager.NetworkCallback() { override fun onAvailable(network: Network) { red.complete(network) } }
        connectivity.requestNetwork(NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), callback)
        var socket: Socket? = null
        val cierre = Closeable { runCatching { connectivity.unregisterNetworkCallback(callback) }; socket?.close() }
        try {
            val network = try { red.get(WIFI_MS, TimeUnit.MILLISECONDS) } catch (_: TimeoutException) { throw IOException("el reloj no tiene Wi-Fi") }
            val s = network.socketFactory.createSocket().also { socket = it }
            try { s.connect(InetSocketAddress(host, d.puerto), 3_000) } catch (e: ConnectException) { caducado = true; throw e }
            s.tcpNoDelay = true
            s.soTimeout = Canal.LECTURA_MS
            return saludar(s.getInputStream(), s.getOutputStream(), cierre, d.clave)
        } catch (e: Exception) { cierre.close(); throw e }
    }

    private inner class Oidor : Enlace.Oyente {
        // Si la esfera se cerró mientras conectaba, no se llega a pedir la llamada.
        override fun pedido(): ByteArray? = synchronized(this@LlamadaPuente) {
            if (colgando && !pedida) return null
            pedida = true
            Canal.pedido(app, (if (confirmada || colgando) Canal.REANUDAR.toInt() else 0) or vista, id)
        }
        override fun unido(camino: String) {
            corte = 0
            _estado.update { it.copy(camino = camino) }
            if (colgando) enlace.enviar(Canal.CERRAR, Canal.entero(id)) // se pulsó «Colgar» mientras no había conexión
        }
        override fun cortado() { corte = SystemClock.elapsedRealtime() }
        override fun recibida(trama: Canal.Trama) {
            if (trama.tipo != Canal.ESTADO || trama.datos.size < 6 || Canal.id(trama.datos) != id) return
            confirmada = true
            val texto = Canal.texto(trama.datos)
            when (trama.datos[0]) {
                Canal.ESPERA -> avanzar(FaseLlamada.ABRIENDO, texto)
                Canal.LISTA -> avanzar(FaseLlamada.LISTA, "")
                Canal.COLGANDO -> avanzar(FaseLlamada.COLGANDO, texto)
                Canal.FIN -> terminar(FaseLlamada.TERMINADA, texto)
                Canal.FALLO -> terminar(FaseLlamada.FALLO, texto)
            }
        }
    }

    private fun avanzar(fase: FaseLlamada, texto: String) = _estado.update {
        // Un estado que llega tarde no hace volver atrás, ni tras pulsar «Colgar» ni desde el final.
        if (!it.fase.enCurso || fase < it.fase) it else it.copy(fase = fase, texto = texto)
    }

    private fun escuchando() = !colgando && _estado.value.let { it.fase == FaseLlamada.LISTA && it.microfono }
    /** Mientras suena la respuesta, o si se ha quedado a medias por un atasco, el reloj se oiría a sí mismo. */
    private fun cerrada() = compuerta.cerrada(SystemClock.elapsedRealtime(), enlace.recepcion.abierto() || cola.tam() > 0)

    /** Dura lo que la llamada: si la conexión se corta, lo que se dice mientras tanto se envía al recuperarla. */
    @SuppressLint("MissingPermission") // La esfera solo crea la llamada con el permiso concedido.
    private fun microfono() {
        var grabadora: AudioRecord? = null
        var eco: AcousticEchoCanceler? = null
        val bloque = ShortArray(Canal.MUESTRAS)
        var contenido = 0
        var fallos = 0
        fun soltar() { eco?.release(); eco = null; grabadora?.release(); grabadora = null }
        while (!acabada) try {
            val responde = cerrada() && _estado.value.fase == FaseLlamada.LISTA
            val sinRed = corte.let { it != 0L && SystemClock.elapsedRealtime() - it > AVISO_CORTE_MS }
            if (responde != _estado.value.responde || sinRed != _estado.value.sinRed) {
                _estado.update { it.copy(responde = responde, sinRed = sinRed) }
                if (!responde && contenido > 0) { Log.i(TAG, "eco contenido, nivel máximo=$contenido"); contenido = 0 }
            }
            if (!escuchando()) {
                if (!responde) nivel = 0
                enlace.voz.fin()
                if (grabadora != null) { soltar(); Log.i(TAG, "micrófono cerrado") }
                SystemClock.sleep(20)
                continue
            }
            val r = grabadora ?: abrirMicrofono().also {
                grabadora = it
                if (AcousticEchoCanceler.isAvailable()) eco = AcousticEchoCanceler.create(it.audioSessionId)?.apply { enabled = true }
                it.startRecording()
                Log.i(TAG, "micrófono abierto, cancelación de eco=${eco?.enabled == true}")
            }
            var n = 0
            while (n < bloque.size) {
                val k = r.read(bloque, n, bloque.size - n)
                if (k <= 0) throw IOException("lectura $k")
                n += k
            }
            fallos = 0
            if (cerrada()) { contenido = max(contenido, Canal.rms(bloque, n)); enlace.voz.fin() }
            else if (escuchando()) { nivel = Canal.rms(bloque, n); enlace.voz.poner(bloque) }
        } catch (error: Exception) {
            NOTAS.poner("micrófono: ${error.message}")
            soltar()
            if (++fallos >= 5) rendirse("El micrófono del reloj no responde")
            SystemClock.sleep(300)
        }
        soltar()
    }

    private fun rendirse(texto: String) { enlace.enviar(Canal.CERRAR, Canal.entero(id)); terminar(FaseLlamada.FALLO, texto) }

    @SuppressLint("MissingPermission")
    private fun abrirMicrofono(): AudioRecord {
        val minimo = AudioRecord.getMinBufferSize(Canal.HZ, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val fuente = if (AcousticEchoCanceler.isAvailable()) MediaRecorder.AudioSource.VOICE_COMMUNICATION else MediaRecorder.AudioSource.VOICE_RECOGNITION
        val r = AudioRecord(fuente, Canal.HZ, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(minimo, Canal.MUESTRAS * 8))
        if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); throw IOException("el micrófono no abre") }
        return r
    }

    private fun abrirAltavoz(): AudioTrack {
        val minimo = AudioTrack.getMinBufferSize(Canal.HZ, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        return AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(Canal.HZ).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(max(minimo, Canal.MUESTRAS * 8)).setTransferMode(AudioTrack.MODE_STREAM).build()
    }

    /** Dura lo que la llamada. Si el altavoz falla, se abre otra vez: si no, el resto sería mudo y sin aviso. */
    private fun altavoz() {
        var fallos = 0
        while (!acabada && !colgando) try {
            sonar { fallos = 0 }
        } catch (_: InterruptedException) {
            return
        } catch (error: Exception) {
            NOTAS.poner("altavoz: ${error.message}")
            if (++fallos >= 5) rendirse("El altavoz del reloj no responde")
            SystemClock.sleep(300)
        }
    }

    private fun sonar(alSonar: () -> Unit) {
        val pista = abrirAltavoz()
        try {
            pista.play()
            var escritos = 0L
            while (!acabada && !colgando) {
                if (cortar) {
                    cortar = false
                    pista.pause(); pista.flush(); pista.play()
                    escritos = 0; cola.vaciar(); compuerta.interrumpir(SystemClock.elapsedRealtime())
                    enlace.enviar(Canal.CORTAR, ByteArray(0)) // que el teléfono tampoco mande lo que tenía en espera
                    Log.i(TAG, "respuesta interrumpida")
                }
                val bloque = cola.esperar(100)
                if (bloque == null) { compuerta.enEspera(SystemClock.elapsedRealtime(), enlace.recepcion.abierto()); continue }
                val pendiente = max(0L, escritos + bloque.size - (pista.playbackHeadPosition.toLong() and 0xFFFFFFFFL)) * 1000 / Canal.HZ
                val volumen = Canal.rms(bloque, bloque.size)
                if (!compuerta.suena(SystemClock.elapsedRealtime(), volumen, pendiente)) continue
                nivel = volumen
                val k = pista.write(bloque, 0, bloque.size)
                if (k < 0) throw IOException("escritura $k")
                escritos += k
                alSonar()
            }
        } finally { pista.release() }
    }

    private companion object {
        const val TAG = "Puente"
        const val WIFI = "Wi-Fi"
        const val CIERRE_MS = 60_000L // más que abrir y los tres intentos de colgar del teléfono
        const val BUSQUEDA_MS = 12_000L
        const val ACTIVAR_MS = 45_000L // algo más de lo que se da el teléfono para activar el puente
        const val WIFI_MS = 12_000L
        const val AVISO_CORTE_MS = 1_500L // los cortes más cortos no se notan: no hace falta avisar
        val NOTAS = Enlace.Notas { Log.i(TAG, it) }
    }
}

package com.oficial.gemini.core.puente

import java.io.IOException
import java.nio.ByteBuffer
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.concurrent.CompletableFuture
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread

/** Un modo de llegar al teléfono, p. ej. Bluetooth o Wi-Fi. */
interface Camino {
    val nombre: String
    /** Conecta y saluda. Bloquea hasta conseguirlo o fallar, con su propio límite de tiempo; si otro camino gana, se interrumpe su hilo. */
    fun abrir(): Canal
}

/**
 * Mantiene la llamada del reloj aunque la conexión se corte: elige camino, reconecta y reenvía la voz que no llegó.
 * Prefiere los caminos en el orden dado, pero castiga al que saluda y luego no sostiene la llamada. No usa Android, para poder probarlo.
 */
class Enlace(private val caminos: List<Camino>, private val altavoz: Canal.Cola, private val oyente: Oyente,
    private val notas: Notas = Notas(), private val tiempos: Tiempos = Tiempos()) {
    interface Oyente {
        /** Contenido del ABRIR con el que empieza cada conexión, o null si ya no interesa la llamada. */
        fun pedido(): ByteArray?
        fun unido(camino: String)
        fun cortado()
        /** Todo lo que no es voz ni latido. */
        fun recibida(trama: Canal.Trama)
    }

    /** Apuntes sobre el enlace, sin voz ni texto de la conversación. Se mandan al teléfono en cuanto se puede, para tener un solo registro. */
    class Notas(private val alApuntar: (String) -> Unit = {}) {
        private val pendientes = ArrayDeque<String>()
        fun poner(nota: String) {
            val texto = nota.replace(DIRECCION, "…") // quien comparta el registro no debe compartir su red
            alApuntar(texto)
            synchronized(this) { pendientes += "${LocalTime.now().truncatedTo(ChronoUnit.SECONDS)} ${texto.take(90)}"; while (pendientes.size > 30) pendientes.removeFirst() }
        }
        private companion object { val DIRECCION = Regex("/?\\d+(\\.\\d+){3}") }
        @Synchronized internal fun sacar(): ByteArray? = pendientes.joinToString("\n").also { pendientes.clear() }.toByteArray().takeIf { it.isNotEmpty() }
    }

    /** En milisegundos. [reintentos] debe ser menor que lo que el teléfono espera al reloj antes de colgar (GRACIA en el ayudante). */
    data class Tiempos(val ping: Long = 1_000, val mudo: Long = 4_000, val primero: Long = 20_000, val reintentos: Long = 15_000,
        val segundo: Long = 2_000, val pausa: Long = 500, val estable: Long = 15_000)

    class SinEnlace(val hubo: Boolean, causa: Throwable?) : IOException("sin enlace", causa)
    private class Llegada(val camino: Camino, val canal: Result<Canal>)

    /** La voz que sale; se puede llenar también mientras no hay conexión. */
    val voz = Voz.Emision()
    val recepcion = Voz.Recepcion()
    @Volatile private var fin = false
    @Volatile private var activo: Canal? = null
    @Volatile private var confirmado = 0L // cuándo salió el último latido que el teléfono contestó
    @Volatile private var ida = -1
    private val castigos = HashMap<Camino, Int>()
    private val idas = ArrayList<Int>()
    private val errores = HashMap<Camino, String>()
    private var conexiones = 0

    /** Hace que [correr] vuelva en un momento; se puede llamar desde cualquier hilo. */
    fun terminar() { fin = true }

    /** Una orden suelta. Si ahora no hay conexión se pierde: hay que repetirla en [Oyente.unido]. */
    fun enviar(tipo: Byte, datos: ByteArray) { activo?.let { c -> try { c.enviar(tipo, datos) } catch (_: Exception) { c.close() } } }

    /** Bloquea lo que dure la llamada. Lanza [SinEnlace] si no logra unirse o recuperar la conexión a tiempo. */
    fun correr() {
        val inicio = Canal.ahora()
        while (!fin) {
            val limite = if (confirmado == 0L) inicio + tiempos.primero else confirmado + tiempos.reintentos
            val (camino, canal) = conectar(limite) ?: return
            val desde = Canal.ahora()
            try { conversar(camino, canal) }
            catch (e: InterruptedException) { throw e }
            catch (e: Exception) { if (!fin) notas.poner("corte por ${camino.nombre} a los ${Canal.ahora() - desde} ms: ${e.javaClass.simpleName} ${e.message.orEmpty()}") }
            finally {
                if (fin) runCatching { thread(isDaemon = true) { runCatching { notas.poner(resumen()); notas.sacar()?.let { canal.enviar(Canal.NOTA, it) } } }.join(300) }
                activo = null; canal.close()
            }
            if (fin) return
            // Un corte suelto se le perdona; peor es que saludara y no llegara a transmitir nada.
            castigos[camino] = if (Canal.ahora() - desde >= tiempos.estable) 0 else (castigos[camino] ?: 0) + if (confirmado > desde) 1 else 2
            oyente.cortado()
        }
    }

    private fun castigo(c: Camino) = ((castigos[c] ?: 0) - 1).coerceIn(0, 5) * tiempos.segundo / 2

    /** Se queda con el primero que saluda. Cada camino da ventaja al anterior, menos tras un corte: entonces urge más. */
    private fun conectar(limite: Long): Pair<Camino, Canal>? {
        val inicio = Canal.ahora()
        val turnos = HashMap<Camino, Long>() // cuándo le toca a cada uno; falta mientras lo está intentando
        caminos.forEachIndexed { i, c -> turnos[c] = inicio + castigo(c) + i * tiempos.segundo / if (conexiones == 0) 1 else 2 }
        val llegadas = LinkedBlockingQueue<Llegada>()
        var abierta = true
        val hilos = ArrayList<Thread>()
        var ultimo: Throwable? = null
        try {
            while (!fin) {
                val t = Canal.ahora()
                if (t >= limite) throw SinEnlace(confirmado != 0L, ultimo ?: TimeoutException())
                for (c in caminos.filter { (turnos[it] ?: Long.MAX_VALUE) <= t }) {
                    turnos.remove(c)
                    hilos += thread(name = c.nombre, isDaemon = true) {
                        val r = runCatching { c.abrir() }
                        synchronized(llegadas) { if (abierta) llegadas.put(Llegada(c, r)) else r.getOrNull()?.close() }
                    }
                }
                val espera = minOf(limite, turnos.values.minOrNull() ?: limite) - t
                val r = llegadas.poll(espera.coerceIn(1, 200), TimeUnit.MILLISECONDS) ?: continue
                r.canal.onSuccess {
                    conexiones++; errores.clear()
                    notas.poner("conectado por ${r.camino.nombre} en ${Canal.ahora() - inicio} ms")
                    return r.camino to it
                }.onFailure {
                    ultimo = it
                    val error = it.javaClass.simpleName
                    if (errores.put(r.camino, error) != error) notas.poner("${r.camino.nombre}: $error ${it.message.orEmpty()}")
                }
                val ahora = Canal.ahora()
                turnos.replaceAll { c, turno -> if (c in errores) turno else ahora } // los que aún no lo han intentado ya no tienen a quién dar ventaja
                turnos[r.camino] = ahora + tiempos.pausa
            }
            return null
        } finally {
            synchronized(llegadas) { abierta = false }
            generateSequence { llegadas.poll() }.forEach { it.canal.getOrNull()?.close() }
            hilos.forEach { it.interrupt() }
        }
    }

    private fun conversar(camino: Camino, canal: Canal) {
        val pedido = oyente.pedido()
        if (pedido == null) { fin = true; return }
        canal.enviar(Canal.ABRIR, pedido)
        notas.sacar()?.let { canal.enviar(Canal.NOTA, it) }
        activo = canal
        voz.reconectar(canal)
        oyente.unido(camino.nombre)
        // Leer y escribir van en hilos aparte: si uno se queda atascado y ni cerrar el canal lo despierta, la llamada sigue adelante sin él.
        val corte = CompletableFuture<Throwable>()
        thread(name = "voz", isDaemon = true) { try { bombear(canal) } catch (e: Throwable) { corte.complete(e) } }
        thread(name = "lector", isDaemon = true) { try { leer(canal) } catch (e: Throwable) { corte.complete(e) } }
        while (!fin) {
            try { throw corte.get(tiempos.mudo / 16, TimeUnit.MILLISECONDS) } catch (_: TimeoutException) { }
            if (Canal.ahora() - canal.visto > tiempos.mudo) throw IOException("mudo")
        }
    }

    private fun leer(canal: Canal) {
        while (true) {
            val t = canal.recibir()
            if (activo !== canal) return
            when (t.tipo) {
                Canal.SALIDA -> if (recepcion.recibir(t.datos, altavoz)) canal.enviar(Canal.ACUSE, recepcion.acuse())
                Canal.ACUSE -> voz.acuse(t.datos, 0)
                Canal.PONG -> {
                    val salio = ByteBuffer.wrap(t.datos).long
                    confirmado = maxOf(confirmado, salio)
                    ida = (Canal.ahora() - salio).toInt()
                    synchronized(idas) { if (idas.size < 3_600) idas.add(ida) }
                    voz.acuse(t.datos, 8)
                }
                else -> oyente.recibida(t)
            }
        }
    }

    private fun bombear(canal: Canal) {
        var latido = 0L
        while (activo === canal) {
            val t = Canal.ahora()
            if (t >= latido) { canal.enviar(Canal.PING, ByteBuffer.allocate(12).putLong(t).putInt(ida).array()); latido = t + tiempos.ping }
            voz.sacar(canal, latido - t)?.let { canal.enviar(Canal.MIC, it) }
        }
    }

    /** Para el registro: con una sola llamada debe bastar para saber cómo fue el enlace. */
    fun resumen(): String {
        val r = synchronized(idas) { idas.sorted() }
        return "conexiones=$conexiones ida y vuelta=${r.getOrElse(r.size / 2) { -1 }} ms (máx ${r.lastOrNull() ?: -1}) " +
            "reenvíos=${voz.reenvios} descartes=${voz.descartes}/${altavoz.descartes} cortes de sonido=${altavoz.vacios}"
    }
}

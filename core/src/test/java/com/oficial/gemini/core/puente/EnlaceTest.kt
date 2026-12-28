package com.oficial.gemini.core.puente

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** La llamada del reloj contra un teléfono de mentira, con enlaces que se atascan o se cortan. Tiempos diez veces más cortos que los reales. */
class EnlaceTest {
    private companion object { val CLAVE = ByteArray(32) { it.toByte() } }
    private val tiempos = Enlace.Tiempos(ping = 100, mudo = 400, primero = 2_000, reintentos = 1_500, segundo = 200, pausa = 50, estable = 1_500)

    /** Un sentido del enlace. Atascado no entrega nada y nadie se entera; cortado falla en los dos extremos; cerrado entrega lo ya escrito, como un socket. */
    private class Tubo {
        private val datos = ArrayDeque<ByteArray>(); private var cortado = false; private var cerrado = false; private var atascado = false
        @Synchronized fun atascar(si: Boolean) { atascado = si; (this as Object).notifyAll() }
        @Synchronized fun cortar() { cortado = true; (this as Object).notifyAll() }
        @Synchronized fun cerrar() { cerrado = true; (this as Object).notifyAll() }
        val salida = object : OutputStream() {
            override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
            override fun write(b: ByteArray, o: Int, n: Int) = synchronized(this@Tubo) { if (cortado || cerrado) throw IOException("cortado"); datos.add(b.copyOfRange(o, o + n)); (this@Tubo as Object).notifyAll() }
        }
        val entrada = object : InputStream() {
            override fun read() = ByteArray(1).let { if (read(it, 0, 1) < 0) -1 else it[0].toInt() and 255 }
            override fun read(b: ByteArray, o: Int, n: Int): Int = synchronized(this@Tubo) {
                while (!cortado && !cerrado && (atascado || datos.isEmpty())) (this@Tubo as Object).wait()
                if (cortado || atascado || datos.isEmpty()) return -1
                val d = datos.removeFirst(); val k = minOf(n, d.size); d.copyInto(b, o, 0, k)
                if (k < d.size) datos.addFirst(d.copyOfRange(k, d.size)); return k
            }
        }
    }

    private class Telefono {
        val microfono = Canal.Cola(1, 100_000, 100_000); val recepcion = Voz.Recepcion(); val salida = Voz.Emision()
        val pedidos = CopyOnWriteArrayList<ByteArray>(); val notas = CopyOnWriteArrayList<String>(); @Volatile var canal: Canal? = null
        fun atender(entrada: InputStream, salidaRed: OutputStream, cierre: Closeable, ignorar: Boolean) = thread(isDaemon = true) {
            try {
                val c = Canal.abrir(entrada, salidaRed, cierre, CLAVE, true); if (ignorar) return@thread
                val p = c.recibir(); check(p.tipo == Canal.ABRIR); pedidos += p.datos
                val previa = canal; canal = c; previa?.close(); salida.reconectar(c)
                thread(isDaemon = true) { try { while (canal === c) salida.sacar(c, 50)?.let { c.enviar(Canal.SALIDA, it) } } catch (_: Exception) { c.close() } }
                while (true) { val t = c.recibir(); when (t.tipo) {
                    Canal.MIC -> if (recepcion.recibir(t.datos, microfono)) c.enviar(Canal.ACUSE, recepcion.acuse())
                    Canal.ACUSE -> salida.acuse(t.datos, 0)
                    Canal.NOTA -> notas += t.datos.toString(Charsets.UTF_8)
                    Canal.PING -> c.enviar(Canal.PONG, t.datos.copyOf(8) + recepcion.acuse())
                } }
            } catch (_: Exception) { cierre.close() }
        }
    }

    private class Via(override val nombre: String, private val telefono: Telefono, @Volatile var funciona: Boolean = true) : Camino {
        @Volatile var ida = Tubo(); @Volatile var vuelta = Tubo(); @Volatile var saludaYCalla = false; @Volatile var pierdeElPedido = 0
        @Volatile var sordo = false // cerrar no despierta a quien está leyendo
        @Volatile var intentos = 0;
        override fun abrir(): Canal {
            intentos++; if (!funciona) throw IOException("sin $nombre")
            val i = Tubo(); val v = Tubo(); ida = i; vuelta = v; val cierre = Closeable { i.cerrar(); if (!sordo) v.cortar() }
            telefono.atender(i.entrada, v.salida, cierre, ignorar = saludaYCalla || pierdeElPedido-- > 0)
            return Canal.abrir(v.entrada, i.salida, cierre, CLAVE, false)
        }
        fun atascar(si: Boolean) { ida.atascar(si); vuelta.atascar(si) }
        fun cortar() { ida.cortar(); vuelta.cortar() }
    }

    private val telefono = Telefono(); private val azul = Via("Bluetooth", telefono); private val wifi = Via("Wi-Fi", telefono)
    private val altavoz = Canal.Cola(1, 100_000, 100_000); private val uniones = CopyOnWriteArrayList<String>(); private val registro = CopyOnWriteArrayList<String>()
    @Volatile private var cortes = 0; @Volatile private var final: Throwable? = null
    private val enlace = Enlace(listOf(azul, wifi), altavoz, object : Enlace.Oyente {
        override fun pedido() = byteArrayOf(uniones.size.toByte())
        override fun unido(camino: String) { uniones += camino }
        override fun cortado() { cortes++ }
        override fun recibida(trama: Canal.Trama) = Unit
    }, Enlace.Notas { registro += it }, tiempos)
    private val llamada = thread(start = false, isDaemon = true) { try { enlace.correr() } catch (e: Throwable) { final = e } }
    private val tono = ShortArray(Canal.MUESTRAS) { if (it % 16 < 8) 5_000 else -5_000 }

    private fun hasta(ms: Long, que: String, cond: () -> Boolean) {
        val t = Canal.ahora(); while (!cond()) { if (Canal.ahora() - t > ms) fail("$que tras $ms ms; uniones=$uniones registro=$registro final=$final"); Thread.sleep(5) }
    }
    /** Habla y escucha a la vez, a paso de [cada] ms por bloque, mientras pasa algo en el enlace. */
    private fun hablar(bloques: Int, cada: Long = 2, mientras: (Int) -> Unit = {}) {
        repeat(bloques) { mientras(it); enlace.voz.poner(tono); telefono.salida.poner(tono); Thread.sleep(cada) }
        enlace.voz.fin(); telefono.salida.fin()
    }
    private fun llegaTodo(bloques: Int) {
        hasta(3_000, "voz incompleta") { telefono.microfono.tam() >= bloques && altavoz.tam() >= bloques }
        Thread.sleep(150); assertEquals(bloques, telefono.microfono.tam()); assertEquals(bloques, altavoz.tam())
    }
    @After fun colgar() { enlace.terminar(); llamada.join(2_000); assertFalse("la llamada no termina", llamada.isAlive) }

    @Test fun vaPorBluetoothYNiSiquieraIntentaLaWifi() {
        llamada.start(); hasta(1_000, "sin unir") { uniones.isNotEmpty() }
        hablar(200); llegaTodo(200)
        assertEquals(listOf("Bluetooth"), uniones); assertEquals(0, wifi.intentos); assertEquals(0, cortes)
    }

    @Test fun sinBluetoothPasaEnseguidaALaWifi() {
        azul.funciona = false; val t = Canal.ahora(); llamada.start()
        hasta(1_000, "sin unir") { uniones == listOf("Wi-Fi") }; assertTrue(Canal.ahora() - t < 190); hablar(50); llegaTodo(50)
    }

    @Test fun siElPrimerIntentoFallaLoSigueIntentando() {
        azul.funciona = false; wifi.funciona = false; llamada.start(); Thread.sleep(700); azul.funciona = true
        hasta(1_000, "sin unir") { uniones == listOf("Bluetooth") }; assertTrue(azul.intentos > 3)
    }

    @Test fun unAtascoDeTresSegundosNoCortaNiPierdeVoz() {
        llamada.start(); hasta(1_000, "sin unir") { uniones.isNotEmpty() }
        thread { Thread.sleep(200); azul.atascar(true); Thread.sleep(300); azul.atascar(false) }
        hablar(300); llegaTodo(300); assertEquals(0, cortes)
    }

    @Test fun unCorteNoPierdeNiRepiteVoz() {
        llamada.start(); hasta(1_000, "sin unir") { uniones.isNotEmpty() }
        hablar(300) { if (it == 100 || it == 220) if (uniones.last() == "Bluetooth") azul.cortar() else wifi.cortar() }
        llegaTodo(300); assertEquals(2, cortes); assertEquals(3, uniones.size); assertEquals(3, telefono.pedidos.size)
        assertEquals("un corte suelto no quita la preferencia", "Bluetooth", uniones[1])
    }

    @Test fun unEnlaceMudoSeCambiaSinPerderVoz() {
        llamada.start(); hasta(1_000, "sin unir") { uniones.isNotEmpty() }
        thread { Thread.sleep(150); azul.funciona = false; azul.atascar(true) }
        hablar(300, cada = 4); llegaTodo(300); assertEquals(listOf("Bluetooth", "Wi-Fi"), uniones)
    }

    @Test fun siCerrarNoDespiertaAlLectorLaLlamadaSigueIgual() {
        azul.sordo = true; llamada.start(); hasta(1_000, "sin unir") { uniones.isNotEmpty() }
        thread { Thread.sleep(150); azul.funciona = false; azul.atascar(true) }
        hablar(300, cada = 4); llegaTodo(300); assertEquals(listOf("Bluetooth", "Wi-Fi"), uniones)
    }

    @Test fun elCaminoQueSaludaYNoTransmiteCedeElPaso() {
        azul.saludaYCalla = true; llamada.start()
        hasta(3_000, "no cambió de camino") { uniones.lastOrNull() == "Wi-Fi" }; hablar(100); llegaTodo(100); assertEquals("Wi-Fi", uniones.last())
    }

    @Test fun siElPedidoSePierdeSeRepite() {
        azul.pierdeElPedido = 1; wifi.funciona = false; llamada.start()
        hasta(3_000, "no llegó el pedido") { telefono.pedidos.isNotEmpty() }; assertTrue(uniones.size >= 2); hablar(20); llegaTodo(20)
    }

    @Test fun sinNingunCaminoSeRindeATiempo() {
        azul.funciona = false; wifi.funciona = false; val t = Canal.ahora(); llamada.start(); llamada.join(4_000)
        val tardo = Canal.ahora() - t; assertTrue("$tardo", tardo in 1_900..2_600); assertFalse((final as Enlace.SinEnlace).hubo)
    }

    @Test fun siTodoFallaEnseguidaNoInsisteSinDescanso() {
        azul.funciona = false; wifi.funciona = false; val t = Canal.ahora(); llamada.start()
        hasta(1_900, "dejó de intentarlo") { azul.intentos >= 4 && wifi.intentos >= 4 }
        // Se mide el ritmo y no cuántos caben en un plazo: con la computadora ocupada caben menos.
        val caben = (Canal.ahora() - t) / tiempos.pausa + 2
        assertTrue("${azul.intentos} y ${wifi.intentos}, caben $caben", azul.intentos <= caben && wifi.intentos <= caben)
    }

    /** El teléfono cuelga 2 s (20 reales) después de lo último que oyó: el reloj tiene que haberse rendido antes. */
    @Test fun trasUnCorteDefinitivoSeRindeAntesQueElTelefono() {
        llamada.start(); hasta(1_000, "sin unir") { uniones.isNotEmpty() }; Thread.sleep(300)
        azul.funciona = false; wifi.funciona = false; val visto = telefono.canal!!; azul.cortar(); llamada.join(4_000)
        val tardo = Canal.ahora() - visto.visto; assertTrue("$tardo", tardo in 1_300..1_900); assertTrue((final as Enlace.SinEnlace).hubo)
    }

    @Test fun terminarSueltaLaLlamadaAunqueEsteBuscando() {
        azul.funciona = false; wifi.funciona = false; llamada.start(); Thread.sleep(100); enlace.terminar(); llamada.join(1_000); assertFalse(llamada.isAlive); assertNull(final)
    }

    @Test fun elTelefonoRecibeLasNotasDelReloj() {
        azul.funciona = false; llamada.start(); hasta(1_000, "sin unir") { uniones.isNotEmpty() }
        hasta(500, "sin notas") { telefono.notas.any { "Bluetooth: IOException sin Bluetooth" in it && "conectado por Wi-Fi" in it } }
        enlace.terminar(); hasta(1_000, "sin resumen") { telefono.notas.last().contains("conexiones=1") }
    }

    @Test fun elCaminoQuePierdeSeInterrumpe() {
        var interrumpido = false
        val lento = object : Camino { override val nombre = "lento"; override fun abrir(): Canal = try { Thread.sleep(5_000); error("tarde") } catch (e: InterruptedException) { interrumpido = true; throw e } }
        val oyente = object : Enlace.Oyente { override fun pedido() = byteArrayOf(1); override fun unido(camino: String) { uniones += camino }; override fun cortado() = Unit; override fun recibida(trama: Canal.Trama) = Unit }
        val otro = Enlace(listOf(lento, wifi), altavoz, oyente, tiempos = tiempos); val h = thread { otro.correr() }
        hasta(1_000, "sin unir") { uniones == listOf("Wi-Fi") }; hasta(300, "sin interrumpir") { interrumpido }; otro.terminar(); h.join(1_000); assertFalse(h.isAlive)
    }

    @Test fun elResumenCuentaLoNecesario() {
        llamada.start(); hasta(1_000, "sin unir") { uniones.isNotEmpty() }; Thread.sleep(350)
        assertTrue(enlace.resumen(), Regex("conexiones=1 ida y vuelta=\\d+ ms \\(máx \\d+\\) .*").matches(enlace.resumen()))
    }
}

package com.oficial.gemini.core.puente

import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

class CanalTest {
    private val clave = ByteArray(32) { (it * 7).toByte() }
    private val voz = ShortArray(Canal.MUESTRAS) { (it * 200 - 32_000).toShort() }

    private fun par(delTelefono: ByteArray, delReloj: ByteArray): Pair<Result<Canal>, Result<Canal>> =
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            var telefono: Result<Canal>? = null
            val hilo = thread { server.accept().let { s -> telefono = runCatching { Canal.abrir(s, delTelefono, true) }.onFailure { s.close() } } }
            val s = Socket(server.inetAddress, server.localPort)
            val reloj = runCatching { Canal.abrir(s, delReloj, false) }.onFailure { s.close() }
            hilo.join(6_000)
            requireNotNull(telefono) to reloj
        }

    @Test fun vozYEstadosLleganIntegros() {
        val (a, b) = par(clave, clave)
        val telefono = a.getOrThrow(); val reloj = b.getOrThrow()
        repeat(300) {
            reloj.enviar(Canal.MIC, Canal.aBytes(voz, voz.size))
            val t = telefono.recibir()
            assertEquals(Canal.MIC, t.tipo); assertArrayEquals(voz, Canal.aPcm(t.datos))
        }
        telefono.enviar(Canal.ESTADO, "Gemini listo ñ…".toByteArray())
        assertEquals("Gemini listo ñ…", reloj.recibir().datos.toString(Charsets.UTF_8))
        telefono.close(); reloj.close()
    }

    @Test fun claveDistintaSeRechazaEnAmbosLados() {
        val (a, b) = par(clave, clave.clone().also { it[0] = 99 })
        assertTrue(a.isFailure && b.isFailure)
    }

    @Test fun elPedidoYElEstadoLlevanSuLlamada() {
        val pedido = Canal.pedido(Canal.DUET, Canal.REANUDAR + Canal.OCULTA, -77)
        assertEquals(Canal.DUET, pedido[0]); assertEquals(3, pedido[1].toInt()); assertEquals(-77, Canal.id(pedido))
        val estado = Canal.estado(Canal.FALLO, 1, 123456, "Sin conexión ñ")
        assertEquals(Canal.FALLO, estado[0]); assertEquals(Canal.GEMINI, estado[1])
        assertEquals(123456, Canal.id(estado)); assertEquals("Sin conexión ñ", Canal.texto(estado))
    }

    @Test fun leeLaClave() = assertArrayEquals(byteArrayOf(0, -1, 16), Canal.hex("00ff10"))

    @Test fun laColaEsperaSuColchonYTiraLoMasAntiguo() {
        val q = Canal.Cola(3, 6, 6)
        q.poner(voz); q.poner(voz); assertNull(q.sacar())
        q.poner(voz); assertNotNull(q.sacar())
        repeat(20) { q.poner(voz) }
        assertEquals(6, q.tam()); assertEquals(16, q.descartes)
    }

    @Test fun elFinalDeLaFraseSuenaAunqueNoLlegueAlColchon() {
        val q = Canal.Cola(5, 25, 5)
        q.poner(voz); q.poner(voz); assertNull(q.sacar())
        q.finDeTramo(); assertNotNull(q.sacar()); assertNotNull(q.sacar()); assertNull(q.sacar())
        q.poner(voz); assertNull(q.sacar()) // la frase siguiente vuelve a esperar su colchón
    }

    @Test fun trasUnAtascoRecuperaElRetrasoEnLosSilencios() {
        val q = Canal.Cola(2, 300, 3); val silencio = ShortArray(Canal.MUESTRAS)
        repeat(10) { q.poner(silencio) }; repeat(3) { q.poner(voz) }
        assertArrayEquals(silencio, q.sacar()); assertEquals(7, q.saltados); assertEquals(5, q.tam())
        val hablando = Canal.Cola(2, 300, 3); repeat(10) { hablando.poner(voz) }; hablando.sacar()
        assertEquals(9, hablando.tam()) // las palabras no se saltan nunca
    }

    @Test fun elMicrofonoSeCierraMientrasSuenaLaRespuesta() {
        val g = Canal.Compuerta()
        assertFalse(g.cerrada(0, false))
        assertTrue(g.suena(1000, 5000, 80)); assertTrue(g.cerrada(1579, false)); assertFalse(g.cerrada(1580, false))
        g.suena(1600, 0, 80); assertFalse(g.cerrada(1600, false))
    }

    @Test fun unAtascoAMediaRespuestaNoAbreElMicrofono() {
        val g = Canal.Compuerta()
        assertFalse(g.cerrada(1000, true)) // aún no ha sonado nada
        g.suena(1000, 5000, 80); assertTrue(g.cerrada(5000, true)); assertFalse(g.cerrada(5000, false))
        assertFalse(g.cerrada(9001, true)) // si no llega el final, no se queda cerrado para siempre
        g.suena(10_000, 5000, 80); g.interrumpir(10_100); assertFalse(g.cerrada(10_400, true))
    }

    @Test fun interrumpirCallaSoloEsaRespuesta() {
        val g = Canal.Compuerta()
        g.suena(2000, 5000, 80); g.interrumpir(2100)
        assertTrue(g.cerrada(2250, false)); assertFalse(g.cerrada(2300, false))
        assertFalse(g.suena(2320, 5000, 80)); assertFalse(g.cerrada(2320, false))
        assertTrue(g.suena(4000, 5000, 80)); assertTrue(g.cerrada(4000, false))
    }

    @Test fun interrumpirTambienCallaLoQueLlegaTrasUnAtasco() {
        val g = Canal.Compuerta(); g.suena(2000, 5000, 80); g.interrumpir(2100)
        for (t in 2200L..11_000L step 100) g.enEspera(t, true) // nueve segundos sin red, y lo que faltaba llega de golpe
        assertFalse(g.suena(11_050, 5000, 80)); assertFalse(g.cerrada(11_050, true))
        for (t in 11_100L..12_300L step 100) g.enEspera(t, false) // esa respuesta ya terminó: la siguiente suena
        assertTrue(g.suena(12_350, 5000, 80))
    }

    @Test fun soloCuentaLosCortesAMitadDeFrase() {
        val q = Canal.Cola(1, 10, 10); val b = ShortArray(Canal.MUESTRAS)
        q.poner(b); q.finDeTramo(); q.sacar(); assertNull(q.sacar()); assertEquals(0, q.vacios)
        q.poner(b); q.sacar(); assertNull(q.sacar()); assertNull(q.sacar()); assertEquals(1, q.vacios)
    }

    @Test fun siLaAppNoSeCallaVuelveASonar() {
        val g = Canal.Compuerta(); g.interrumpir(5000)
        assertTrue((5020L..13000L step 20).none { g.enEspera(it - 10, true); g.suena(it, 5000, 80) })
        assertTrue(g.suena(13020, 5000, 80))
    }
}

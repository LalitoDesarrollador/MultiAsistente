package com.oficial.gemini.core.puente

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin

class VozTest {
    private val v = shortArrayOf(0, 100, 300, -200, -1000, 5000, 32767, -32768)
    private fun tono(n: Int) = ShortArray(n) { (12000 * sin(2 * PI * 440 * it / 16000)).toInt().toShort() }
    private fun bloque(n: Int) = ShortArray(Canal.MUESTRAS) { (n * 100).toShort() }

    /** Valores de referencia comprobados contra ffmpeg. */
    @Test fun adpcmCoincideConLaReferencia() {
        val c = Adpcm(); val a = c.codificar(v, 8); val b = c.codificar(v, 8)
        assertArrayEquals(Canal.hex("00000070f77ff7"), a); assertArrayEquals(Canal.hex("b1fd3801907bf7"), b)
        assertArrayEquals(shortArrayOf(0, 11, 41, -22, -158, 135, 766, -591), Adpcm.decodificar(a, 0))
        assertArrayEquals(shortArrayOf(-9, 167, 327, -109, -1036, 768, 4641, -3661), Adpcm.decodificar(b, 0))
    }

    @Test fun adpcmConservaLaVoz() {
        val x = tono(640); val c = Adpcm(); c.codificar(x, 640)
        val b = c.codificar(x, 640); assertEquals(323, b.size)
        val y = Adpcm.decodificar(b, 0); var s = 0.0; var e = 0.0
        for (k in x.indices) { s += x[k] * x[k].toDouble(); e += (x[k] - y[k]).toDouble().let { it * it } }
        assertTrue("${10 * log10(s / e)} dB", 10 * log10(s / e) > 25)
        assertTrue(Adpcm.decodificar(Adpcm().codificar(ShortArray(640), 640), 0).all { it.toInt() == 0 })
    }

    @Test fun adpcmRechazaBloquesInvalidos() {
        assertThrows(IllegalArgumentException::class.java) { Adpcm.decodificar(byteArrayOf(0, 0, 89, 0), 0) }
        assertThrows(IllegalArgumentException::class.java) { Adpcm.decodificar(ByteArray(3), 0) }
        assertThrows(IllegalArgumentException::class.java) { Adpcm().codificar(v, 7) }
    }

    @Test fun sinConfirmarNoSaleMasDeUnSegundo() {
        val e = Voz.Emision(); val c = Any(); e.reconectar(c)
        repeat(100) { e.poner(bloque(it)) }
        val salen = generateSequence { e.sacar(c, 0) }.toList()
        assertEquals(Voz.VENTANA, salen.size)
        e.acuse(salen[9], 0); assertEquals(10, generateSequence { e.sacar(c, 0) }.count())
    }

    @Test fun trasUnCorteSeReenviaLoQueNoLlegoYNadaSuenaDosVeces() {
        val e = Voz.Emision(); val vieja = Any(); val nueva = Any(); val r = Voz.Recepcion(); val q = Canal.Cola(1, 300, 300)
        e.reconectar(vieja); repeat(20) { e.poner(bloque(it)) }; e.fin()
        val salen = generateSequence { e.sacar(vieja, 0) }.toList(); assertEquals(11, salen.size)
        salen.take(6).forEach { r.recibir(it, q) }        // las otras cinco se pierden con la conexión, sin ningún acuse
        e.reconectar(nueva); assertNull(e.sacar(vieja, 0)) // la conexión vieja ya no se lleva nada
        generateSequence { e.sacar(nueva, 0) }.forEach { r.recibir(it, q) }
        assertEquals(20, q.tam()); assertFalse(r.abierto())
        e.acuse(r.acuse(), 0); assertEquals(0, e.atraso())
    }

    @Test fun elContadorDaLaVuelta() {
        val e = Voz.Emision(); val c = Any(); val r = Voz.Recepcion(); val q = Canal.Cola(1, 10, 10); e.reconectar(c)
        repeat(70_000) { e.poner(bloque(0)); e.poner(bloque(1)); r.recibir(e.sacar(c, 0)!!, q); e.acuse(r.acuse(), 0) }
        assertEquals(140_000 - 10, q.descartes); assertEquals(0, e.atraso())
    }

    @Test fun siNadieRecogeSeGuardanSeisSegundos() {
        val e = Voz.Emision(); repeat(1_000) { e.poner(bloque(it)) }
        assertEquals(6_000, e.atraso()); assertEquals(350, e.descartes)
    }

    @Test fun trasVaciarNoSeEsperaLoQueYaNoVendra() {
        val e = Voz.Emision(); val c = Any(); val r = Voz.Recepcion(); val q = Canal.Cola(1, 300, 300); e.reconectar(c)
        repeat(20) { e.poner(bloque(it)) }; repeat(3) { r.recibir(e.sacar(c, 0)!!, q) }; assertTrue(r.abierto())
        e.vaciar(); r.recibir(e.sacar(c, 0)!!, q); assertFalse(r.abierto()); assertNull(e.sacar(c, 0)); assertEquals(6, q.tam())
        e.fin(); assertNull(e.sacar(c, 0)); e.poner(bloque(1)); e.poner(bloque(2)); r.recibir(e.sacar(c, 0)!!, q); assertEquals(8, q.tam())
    }

    @Test fun elFinDeTramoNoSeRepiteNiSobra() {
        val e = Voz.Emision(); val c = Any(); e.reconectar(c); e.fin(); assertNull(e.sacar(c, 0))
        e.poner(bloque(1)); e.fin(); e.fin()
        assertEquals(listOf(325, 2), generateSequence { e.sacar(c, 0) }.map { it.size }.toList())
    }
}

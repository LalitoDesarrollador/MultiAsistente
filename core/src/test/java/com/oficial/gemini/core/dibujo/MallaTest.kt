package com.oficial.gemini.core.dibujo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

class MallaTest {
    private val figuras = mapOf<String, (Pulso) -> Malla>(
        "anillo" to { Hilos().trazarAnillo(it, 1.94f, 71f, 120f, 115f, 32) },
        "seda" to { Hilos().trazarSeda(it, 1.94f, 80f, 40, 240f, .84f) },
        "orbitas" to { Hilos().trazarOrbitas(it, 1.94f, 47f, 120f, 95f, 7) })
    private fun pulso(m: Modo, voz: Float = 1f, t: Float = 3.1f) = Pulso(m, t).also { it.fijar(m, voz) }
    /** Centros de cada hilo: el vértice del medio de cada terna. */
    private fun centros(m: Malla) = (1 until m.vertices step 3).map { m.xy[2 * it] to m.xy[2 * it + 1] }

    @Test fun ningunEstadoSeSaleDeLaEsferaNiDaValoresRaros() {
        for ((nombre, trazar) in figuras) for (m in Modo.entries) for (t in listOf(0f, 3.1f, 77f, 3_600f)) {
            val malla = trazar(pulso(m, t = t))
            for (i in 0 until malla.vertices * 2) assertTrue("$nombre $m t=$t: ${malla.xy[i]}", malla.xy[i].isFinite() && malla.xy[i] in -4f..244f)
        }
    }

    @Test fun losIndicesSoloUsanVerticesExistentes() {
        for ((nombre, trazar) in figuras) for (m in Modo.entries) {
            val malla = trazar(pulso(m))
            assertTrue(malla.usados > 0 && malla.usados % 3 == 0)
            for (i in 0 until malla.usados) assertTrue("$nombre $m", (malla.indices[i].toInt() and 0xFFFF) < malla.vertices)
        }
    }

    @Test fun enPausaElAnilloEsCasiUnaSolaLinea() {
        fun grosor(m: Modo): Double {
            val r = centros(Hilos().trazarAnillo(pulso(m), 1.94f, 71f, 120f, 115f, 32)).chunked(121).map { it[30] }.map { (x, y) -> hypot(x - 120.0, y - 115.0) }
            return r.max() - r.min()
        }
        assertTrue("pausa ${grosor(Modo.PAUSA)}", grosor(Modo.PAUSA) < 2.5)
        assertTrue("escucha ${grosor(Modo.ESCUCHA)}", grosor(Modo.ESCUCHA) > 3 * grosor(Modo.PAUSA))
    }

    @Test fun soloAlReconectarHayHuecos() {
        for ((nombre, trazar) in figuras) for (m in Modo.entries) {
            val malla = trazar(pulso(m)); val huecos = (1 until malla.vertices step 3).count { malla.colores[it] ushr 24 == 0 }
            if (m == Modo.RECONECTANDO) assertTrue("$nombre $huecos", huecos > malla.vertices / 3 / 4) else assertEquals("$nombre $m", 0, huecos)
        }
    }

    /** El texto de Gemini va dentro: hablando normal queda libre; un grito puede rozarlo, pero no cruzarlo. */
    @Test fun elTextoDeGeminiCabeDentroDelAnillo() {
        fun hueco(voz: Float) = Modo.entries.flatMap { m -> (0..40).map { m to it * .37f } }.minOf { (m, t) ->
            centros(Hilos().trazarAnillo(pulso(m, voz, t), 1.94f, 71f, 120f, 115f, 32)).minOf { (x, y) -> hypot(x - 120.0, y - 115.0) } }
        assertTrue("hablando ${hueco(.5f)}", hueco(.5f) > 42)
        assertTrue("gritando ${hueco(1f)}", hueco(1f) > 33)
    }

    @Test fun losBordesSonTransparentesYMidenAlMenosUnPixel() {
        val malla = Hilos().trazarSeda(pulso(Modo.ESCUCHA), 1f, 80f, 40, 240f, .84f)
        for (v in 0 until malla.vertices step 3) {
            assertEquals(0, malla.colores[v] ushr 24); assertEquals(0, malla.colores[v + 2] ushr 24)
            assertEquals(1.0, hypot((malla.xy[2 * v] - malla.xy[2 * v + 2]).toDouble(), (malla.xy[2 * v + 1] - malla.xy[2 * v + 3]).toDouble()), .02)
        }
    }

    @Test fun losSenosDeTablaValenTambienParaAngulosNegativosYGrandes() {
        for (a in listOf(-7000f, -3f, -.001f, 0f, 1f, 400f, 9000f)) assertTrue("$a", abs(Malla.seno(a) - sin(a.toDouble())) < .004)
        assertEquals(1f, Malla.coseno(0f), 0f); assertEquals(-1.0, Malla.coseno(PI.toFloat()).toDouble(), .001)
    }
}

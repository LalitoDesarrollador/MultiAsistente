package com.oficial.gemini.core.dibujo

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.oficial.gemini.core.dibujo.Malla.Companion.TAU
import com.oficial.gemini.core.dibujo.Malla.Companion.coseno
import com.oficial.gemini.core.dibujo.Malla.Companion.seno
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Colores de cada esfera: los tres del hilo y el de su nombre. */
enum class Tinte(val a: Int, val b: Int, val c: Int, val acento: Int) {
    GEMINI(0x75EDCD, 0xF0FBFF, 0x657BFF, 0x91F4DC),
    PRIVADO(0xB7EB73, 0xF6FFE9, 0x3CADF7, 0xB7EB73),
    DUET(0xFFBC78, 0xFFF6EF, 0xEF8FA4, 0xFFC491),
    ERROR(0xFF9A8C, 0xFFD9D3, 0xFF7D6B, 0xFF8A78)
}

/**
 * Los hilos de las tres esferas, con las fórmulas del arte fijo que tenía la 2.3.0, pero en vivo. Se dibuja en unidades de una
 * esfera de 240 x 240; [Canvas] ya debe venir escalado, y «escala» dice cuántos píxeles mide una unidad. Un objeto por dibujo y un solo hilo.
 */
class Hilos {
    private val malla = Malla()
    private val rgb = IntArray(65)
    private val pincel by lazy { Paint().apply { color = -1 } }
    private val halo by lazy { Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG) }
    private val barra by lazy { Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND } }
    private val halos = HashMap<Int, Shader>()

    /** Gemini: un anillo de hilos que se abre con la voz. */
    fun anillo(g: Canvas, e: Pulso, escala: Float, r: Float = 71f, cx: Float = 120f, cy: Float = 115f, hilos: Int = 32) {
        val s = r / 69f; val giro = e.t * .18f
        if (e.luz > .05f && !e.error) {
            brillo(g, cx + 43 * s, cy - 20 * s, 96 * s, 0x3847FA, .42f * e.luz)
            brillo(g, cx, cy + 20 * s, 104 * s, 0x75EDCD, .16f * e.luz)
        }
        trazarAnillo(e, escala, r, cx, cy, hilos)
        pintar(g)
        if (e.luz > .05f && !e.error) {
            val p = giro * 2.2f + 3.95f; val q = giro * 2.2f + .78f
            brillo(g, cx + 69 * s * coseno(p), cy + 69 * s * seno(p), 24 * s, 0x75EDCD, .55f * e.luz)
            brillo(g, cx + 66 * s * coseno(q), cy + 66 * s * seno(q), 22 * s, 0x896BFF, .5f * e.luz)
        }
    }

    internal fun trazarAnillo(e: Pulso, escala: Float, r: Float, cx: Float, cy: Float, hilos: Int): Malla {
        val s = r / 69f; val giro = e.t * .18f; val n = if (e.corte) 217 else 121
        tenir(if (e.error) Tinte.ERROR else Tinte.GEMINI, e.blanco)
        val amp = (9 + 16 * e.nivel) * e.tension; val onda = (5 + 4 * e.nivel) * (.25f + .75f * e.tension)
        val ini = if (e.trazo < 1) e.t * 1.7f else 0f; val arco = TAU * max(.04f, e.trazo)
        val medio = medio(.62f, escala); val fuerza = fuerza(.62f, escala) * (.35f + .65f * e.luz)
        malla.vaciar(hilos + 1, n)
        for (k in 0..hilos) {
            val h = k / hilos.toFloat(); val alfa = (.13f + .5f * h * h * h * h * h) * fuerza
            for (j in 0 until n) {
                val a = ini + arco * j / (n - 1)
                val radio = s * (69 + (h - .5f) * (amp + amp * seno(a * 3 + .3f + giro * 2.2f)) + onda * coseno(a * 2 + k / 32f - giro * 3) +
                    e.nivel * 2.2f * seno(a * 7 + e.t * 5 + h * 2))
                val x = radio * coseno(a); val y = radio * seno(a)
                punto(j, cx + x, cy + y, ((x / s + 80) * 160 + (y / s + 46) * 87) / 33_169f, alfa, corte(e, a * r))
            }
            malla.hilo(n, medio)
        }
        return malla
    }

    /** Duet: una seda que cruza la esfera de lado a lado. */
    fun seda(g: Canvas, e: Pulso, escala: Float, cy: Float = 80f, hilos: Int = 40, ancho: Float = 240f, alto: Float = .84f) {
        if (e.luz > .05f && !e.error) {
            brillo(g, ancho * .17f, cy - 3, 110 * alto, 0xFFC283, .2f * e.luz)
            brillo(g, ancho * .9f, cy - 17, 115 * alto, 0xB5475F, .4f * e.luz)
        }
        trazarSeda(e, escala, cy, hilos, ancho, alto)
        pintar(g)
    }

    internal fun trazarSeda(e: Pulso, escala: Float, cy: Float, hilos: Int, ancho: Float, alto: Float): Malla {
        val pasos = if (e.corte) 200 else 120; val n = (pasos * max(.03f, e.trazo)).roundToInt().coerceIn(2, pasos) + 1
        tenir(if (e.error) Tinte.ERROR else Tinte.DUET, e.blanco)
        val v = e.t * .55f; val abre = e.tension * (1 + .75f * e.nivel); val on = .2f + .8f * e.tension
        val medio = medio(.74f, escala); val fuerza = fuerza(.74f, escala) * (.35f + .65f * e.luz)
        malla.vaciar(hilos + 1, n)
        for (k in 0..hilos) {
            val h = k / hilos.toFloat(); val alfa = (.12f + .7f * h * h) * fuerza
            for (j in 0 until n) {
                val u = j / pasos.toFloat()
                val y = cy + alto * ((h - .5f) * (42 + 35 * seno(6 * u + 2 + v * .7f)) * abre +
                    on * (20 * seno(u * 7 + 3 * h * e.tension - 1.3f + v) + 10 * seno(u * 11 - h * 2 * e.tension - v * .8f)) +
                    e.nivel * 5 * seno(u * 24 - e.t * 6) * seno(TAU / 2 * u))
                punto(j, u * ancho, y, (u - .1f) / .8f, alfa, corte(e, u * ancho))
            }
            malla.hilo(n, medio)
        }
        return malla
    }

    /** Privado: tres órbitas alrededor de unas barras de voz. */
    fun orbitas(g: Canvas, e: Pulso, escala: Float, r: Float = 47f, cx: Float = 120f, cy: Float = 95f, hilos: Int = 7, fondo: Int = 0xFF071017.toInt()) {
        if (e.luz > .05f && !e.error) brillo(g, cx, cy, r * 1.25f, 0xB7EB73, .3f * e.luz)
        trazarOrbitas(e, escala, r, cx, cy, hilos)
        pintar(g)
        barra.style = Paint.Style.FILL; barra.color = fondo
        g.drawCircle(cx, cy, r * .4f, barra)
        barra.style = Paint.Style.STROKE; barra.strokeWidth = r * .058f
        barra.color = if (e.error) 0xFFFFB3A7.toInt() else -1
        barra.alpha = ((.45f + .55f * e.luz) * 255).roundToInt().coerceIn(0, 255)
        for (i in 0 until 5) {
            val x = cx + (i - 2) * r * .108f
            val h = r * (.07f + e.tension * (2 - abs(i - 2)) * .06f + .17f * e.nivel * abs(seno(e.t * 7 + i * 1.3f)))
            g.drawLine(x, cy - h, x, cy + h, barra)
        }
    }

    internal fun trazarOrbitas(e: Pulso, escala: Float, r: Float, cx: Float, cy: Float, hilos: Int): Malla {
        val n = if (e.corte) 145 else 73
        tenir(if (e.error) Tinte.ERROR else Tinte.PRIVADO, e.blanco)
        val paso = e.t * if (e.trazo < 1) 1.5f else .32f; val arco = TAU * max(.05f, e.trazo)
        val medio = medio(.8f, escala); val fuerza = fuerza(.8f, escala) * (.35f + .65f * e.luz)
        malla.vaciar(3 * (hilos + 1), n)
        for (i in 0 until 3) {
            val inc = .45f + i * TAU / 6 + paso; val ci = coseno(inc); val si = seno(inc)
            val a0 = if (e.trazo < 1) e.t * 3 + i * 2 else 0f
            for (k in 0..hilos) {
                val h = k / hilos.toFloat(); val alfa = (.2f + .75f * h * h) * fuerza
                val ey = r * (.43f - (1 - h) * .1f * e.tension * (1 + e.nivel))
                for (j in 0 until n) {
                    val a = a0 + arco * j / (n - 1)
                    val x = r * .97f * coseno(a + (1 - h) * .16f * e.tension); val y = (ey + e.nivel * 3 * seno(a * 5 + e.t * 6)) * seno(a)
                    val px = x * ci - y * si; val py = x * si + y * ci
                    punto(j, cx + px, cy + py, ((px + r) * 2 + (py + r * .5f) * 1.1f) / (5.21f * r), alfa, corte(e, a * r * .7f))
                }
                malla.hilo(n, medio)
            }
        }
        return malla
    }

    /**
     * Teléfono: el hilo que une dos aparatos, de ([x0], [y0]) a ([x1], [y1]) y del color [desde] al [hasta]. Con [roto] cuelgan dos cabos sueltos.
     */
    fun tramo(g: Canvas, escala: Float, x0: Float, y0: Float, x1: Float, y1: Float, desde: Int, hasta: Int, roto: Boolean, t: Float, fase: Float, hilos: Int = 13) {
        val pasos = 40; val medio = medio(.8f, escala); val fuerza = fuerza(.8f, escala)
        if (roto) tenir(0x5B6670, 0xFF8A78, 0x5B6670, 0f) else tenir(desde, 0xF4FBFF, hasta, 0f)
        malla.vaciar((hilos + 1) * 2, pasos + 1)
        for (cabo in 0..if (roto) 1 else 0) for (k in 0..hilos) {
            val u0 = if (cabo == 1) .64f else 0f; val u1 = if (roto && cabo == 0) .36f else 1f
            val p = k / hilos.toFloat(); val h = p - .5f; val alfa = (if (roto) .5f else .3f + .6f * p * p) * fuerza
            for (j in 0..pasos) {
                val u = u0 + (u1 - u0) * j / pasos; val s = u * u * (3 - 2 * u); val q = if (cabo == 1) 1 - u else u
                val cae = if (roto) q * q * (150 * abs(h + .1f) + 40 * h) + q * 10 * seno(q * 14 + k + t) * h else 0f
                val y = y0 + (y1 - y0) * s + seno(TAU / 2 * u) * (h * (if (roto) 6 else 26) + 5 * seno(u * 7 - t * 1.6f + fase + h * 3)) + cae
                punto(j, x0 + (x1 - x0) * u, y, u, alfa, false)
            }
            malla.hilo(pasos + 1, medio)
        }
        pintar(g)
        if (!roto) for (r in 0..1) {
            val u = (t * .22f + fase + r * .5f) % 1f; val s = u * u * (3 - 2 * u)
            brillo(g, x0 + (x1 - x0) * u, y0 + (y1 - y0) * s, 13f, 0xFFFFFF, .5f * seno(TAU / 2 * u))
        }
    }

    private fun pintar(g: Canvas) = g.drawVertices(Canvas.VertexMode.TRIANGLES, malla.vertices * 2, malla.xy, 0, null, 0, malla.colores, 0,
        malla.indices, 0, malla.usados, pincel)

    private fun brillo(g: Canvas, x: Float, y: Float, r: Float, color: Int, alfa: Float) {
        halo.shader = halos.getOrPut(color) { RadialGradient(0f, 0f, 1f, color or OPACO, color, Shader.TileMode.CLAMP) }
        halo.alpha = (alfa * 255).roundToInt().coerceIn(0, 255)
        g.save(); g.translate(x, y); g.scale(r, r); g.drawCircle(0f, 0f, 1f, halo); g.restore()
    }

    private fun punto(j: Int, x: Float, y: Float, u: Float, alfa: Float, hueco: Boolean) {
        malla.x[j] = x; malla.y[j] = y
        val a = if (hueco) 0 else (alfa * 255).roundToInt().coerceIn(0, 255)
        malla.color[j] = (a shl 24) or rgb[(u * 64).toInt().coerceIn(0, 64)]
    }

    private fun corte(e: Pulso, largo: Float) = e.corte && ((largo + e.t * 14) % 14f) > 7f

    private fun tenir(t: Tinte, blanco: Float) = tenir(t.a, t.b, t.c, blanco)
    /** Degradado de tres colores; con [blanco] el del centro se come a los otros dos. */
    private fun tenir(a: Int, b: Int, c: Int, blanco: Float) {
        val m = max(.02f, .47f - .42f * blanco); val n = min(.98f, .47f + .42f * blanco)
        for (i in 0..64) { val u = i / 64f; rgb[i] = if (u <= m) mezcla(a, b, u / m) else if (u >= n) mezcla(b, c, (u - n) / (1 - n)) else b }
    }

    companion object {
        private const val OPACO = 0xFF shl 24
        /** El borde difuminado necesita al menos un píxel a cada lado; por debajo de eso se resta fuerza en vez de grosor. */
        private fun medio(ancho: Float, escala: Float) = max(ancho * escala, 1f) / escala
        private fun fuerza(ancho: Float, escala: Float) = min(1f, ancho * escala)
        private fun mezcla(a: Int, b: Int, u: Float): Int {
            fun canal(d: Int) = (((a shr d) and 255) + (((b shr d) and 255) - ((a shr d) and 255)) * u).roundToInt().coerceIn(0, 255) shl d
            return canal(16) or canal(8) or canal(0)
        }
    }
}

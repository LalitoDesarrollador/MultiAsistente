package com.oficial.gemini.core.dibujo

import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Hilos finos como una sola malla de triángulos con el borde difuminado. Trazar cada hilo por separado obligaría al procesador del reloj a
 * rasterizar decenas de curvas por cuadro; así las dibuja el chip gráfico de una vez.
 */
internal class Malla {
    var xy = FloatArray(0); private set
    var colores = IntArray(0); private set
    var indices = ShortArray(0); private set
    var vertices = 0; private set
    var usados = 0; private set
    /** Puntos del hilo que se está trazando. */
    val x = FloatArray(PUNTOS); val y = FloatArray(PUNTOS); val color = IntArray(PUNTOS)

    fun vaciar(hilos: Int, puntos: Int) {
        vertices = 0; usados = 0
        val v = hilos * puntos * 3
        require(puntos in 2..PUNTOS && v <= 65_535) { "Demasiados hilos" }
        if (colores.size < v) { colores = IntArray(v); xy = FloatArray(v * 2) }
        val i = hilos * (puntos - 1) * 12
        if (indices.size < i) indices = ShortArray(i)
    }

    /** Añade el hilo que pasa por los [n] primeros puntos; [medio] es la distancia del centro al borde, ya transparente. */
    fun hilo(n: Int, medio: Float) {
        for (j in 0 until n) {
            val a = if (j == 0) 0 else j - 1; val b = if (j == n - 1) j else j + 1
            val dx = x[b] - x[a]; val dy = y[b] - y[a]
            val largo = sqrt(dx * dx + dy * dy)
            val nx = if (largo > 1e-6f) -dy / largo * medio else 0f; val ny = if (largo > 1e-6f) dx / largo * medio else medio
            val v = vertices; val borde = color[j] and 0xFFFFFF
            xy[2 * v] = x[j] + nx; xy[2 * v + 1] = y[j] + ny; colores[v] = borde
            xy[2 * v + 2] = x[j]; xy[2 * v + 3] = y[j]; colores[v + 1] = color[j]
            xy[2 * v + 4] = x[j] - nx; xy[2 * v + 5] = y[j] - ny; colores[v + 2] = borde
            if (j < n - 1) for (s in SEGMENTO) indices[usados++] = (v + s).toShort()
            vertices += 3
        }
    }

    companion object {
        const val PUNTOS = 241
        private val SEGMENTO = intArrayOf(0, 1, 3, 1, 4, 3, 1, 2, 4, 2, 5, 4)
        const val TAU = (2 * PI).toFloat()
        private const val PASOS = 8192
        private const val A_PASOS = PASOS / TAU
        private val TABLA = FloatArray(PASOS) { sin(it * 2 * PI / PASOS).toFloat() }
        /** Senos de tabla: cada cuadro pide decenas de miles. */
        fun seno(a: Float) = TABLA[(a * A_PASOS).toInt() and (PASOS - 1)]
        fun coseno(a: Float) = TABLA[((a * A_PASOS).toInt() + PASOS / 4) and (PASOS - 1)]
    }
}

package com.oficial.gemini.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.oficial.gemini.core.dibujo.Hilos
import com.oficial.gemini.core.dibujo.Modo
import com.oficial.gemini.core.dibujo.Pulso
import com.oficial.gemini.core.dibujo.Tinte
import com.oficial.gemini.core.idioma.traducir
import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.math.roundToInt

/** Segundos que avanzan a unos 30 cuadros por segundo. Se leen solo al dibujar; se paran si nada los ve o si el usuario quitó las animaciones. */
@Composable
private fun tiempo(visible: Boolean): FloatState {
    val t = remember { mutableFloatStateOf(2.2f) }
    val ajustes = LocalContext.current.contentResolver; val vida = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(visible, vida) {
        if (visible) vida.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (Settings.Global.getFloat(ajustes, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f) return@repeatOnLifecycle
            var antes = 0L
            while (true) {
                withFrameNanos { ahora ->
                    if (antes != 0L) t.floatValue += min(.06f, (ahora - antes) / 1e9f)
                    antes = ahora
                }
                delay(25) // y lo que falte hasta el cuadro siguiente
            }
        }
    }
    return t
}

private const val ANCHO = 328f
private const val ALTO = 196f
private const val FONDO = 0xFF04070B.toInt()

/** Reloj, teléfono y asistentes unidos por un hilo que se corta donde falta el enlace. */
private class DibujoHilo {
    private val hilos = Hilos()
    private val pulso = Pulso(Modo.ESCUCHA)
    private val relleno = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borde = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val circulo = Path()

    fun pintar(g: Canvas, escala: Float, t: Float, sinReloj: Boolean, sinPuente: Boolean, comprobando: Boolean) {
        g.save(); g.scale(escala, escala)
        if (comprobando) g.saveLayerAlpha(0f, 0f, ANCHO, ALTO, 90)
        hilos.tramo(g, escala, 54f, 98f, 170f, 98f, 0xB7EB73, 0xCFEEFF, sinReloj, t, 0f)
        hilos.tramo(g, escala, 170f, 98f, 280f, 52f, 0xCFEEFF, 0x75EDCD, sinPuente, t, .3f, 11)
        hilos.tramo(g, escala, 170f, 98f, 280f, 144f, 0xCFEEFF, 0xFFBC78, sinPuente, t, .7f, 11)
        if (comprobando) g.restore()
        nodo(g, 54f, 98f, 38f, sinReloj || comprobando) { hilos.orbitas(g, vivo(t, 0), escala, 27f, 54f, 98f, 4) }
        nodo(g, 280f, 52f, 30f, sinPuente || comprobando) { hilos.anillo(g, vivo(t, 1), escala, 19f, 280f, 52f, 14) }
        nodo(g, 280f, 144f, 30f, sinPuente || comprobando) { g.translate(250f, 114f); hilos.seda(g, vivo(t, 2), escala, 30f, 16, 60f, .3f) }
        relleno.color = FONDO; borde.color = 0xFFAEBBC7.toInt(); borde.strokeWidth = 1.8f
        g.drawRoundRect(155f, 69f, 185f, 127f, 7f, 7f, relleno); g.drawRoundRect(155f, 69f, 185f, 127f, 7f, 7f, borde)
        relleno.color = if (comprobando) 0xFF5B6670.toInt() else if (sinPuente && !sinReloj) Tinte.ERROR.acento or (0xFF shl 24) else 0xFFD9F6EC.toInt()
        g.drawCircle(170f, 98f, 4f, relleno)
        g.restore()
    }

    private fun vivo(t: Float, fase: Int) = pulso.apply { fijar(Modo.ESCUCHA, .18f); this.t = t * .6f + fase }

    private inline fun nodo(g: Canvas, x: Float, y: Float, r: Float, apagado: Boolean, dibujo: () -> Unit) {
        circulo.rewind(); circulo.addCircle(x, y, r, Path.Direction.CW)
        relleno.color = FONDO; g.drawCircle(x, y, r, relleno)
        g.save(); g.clipPath(circulo); g.save(); dibujo(); g.restore()
        if (apagado) { relleno.color = 0xB004070B.toInt(); g.drawCircle(x, y, r, relleno) }
        g.restore()
        borde.color = 0xFF3A4650.toInt(); borde.strokeWidth = 1.5f; g.drawCircle(x, y, r, borde)
    }
}

private val rotulos = listOf(Triple("Reloj", .165f, .73f), Triple("Teléfono", .518f, .68f), Triple("Gemini", .854f, .425f), Triple("Duet", .854f, .895f))

@Composable
internal fun HiloDeEnlace(sinReloj: Boolean, sinPuente: Boolean, comprobando: Boolean, descripcion: String, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(true) }
    val t = tiempo(visible); val dibujo = remember { DibujoHilo() }
    BoxWithConstraints(modifier.widthIn(max = 440.dp).fillMaxWidth().onVisibilityChanged(minFractionVisible = .01f) { visible = it }
        .clearAndSetSemantics { contentDescription = descripcion; role = Role.Image }) {
        val ancho = maxWidth; val alto = ancho * (ALTO / ANCHO)
        Canvas(Modifier.size(ancho, alto)) { drawIntoCanvas { dibujo.pintar(it.nativeCanvas, size.width / ANCHO, t.floatValue, sinReloj, sinPuente, comprobando) } }
        // Los nombres repiten la descripción del dibujo; si crecieran sin límite taparían los nodos.
        val densidad = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(densidad.density, min(densidad.fontScale, 1.3f))) {
            rotulos.forEach { (texto, x, y) ->
                Text(traducir(texto), Modifier.layout { medible, _ ->
                    val p = medible.measure(Constraints())
                    layout(p.width, p.height) { p.place((ancho.toPx() * x - p.width / 2).roundToInt(), (alto.toPx() * y).roundToInt()) }
                }, color = Tinta.Rotulo, maxLines = 1, style = Letra.Figura)
            }
        }
    }
}

/** El dibujo de Privado que acompaña a su título. */
@Composable
internal fun Orbe(modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(true) }
    val t = tiempo(visible); val hilos = remember { Hilos() }; val pulso = remember { Pulso(Modo.ESCUCHA) }
    Canvas(modifier.size(92.dp).onVisibilityChanged(minFractionVisible = .01f) { visible = it }) {
        val escala = size.width / 240f
        pulso.fijar(Modo.ESCUCHA, .2f); pulso.t = t.floatValue * .6f
        drawIntoCanvas {
            val g = it.nativeCanvas
            g.save(); g.scale(escala, escala)
            hilos.orbitas(g, pulso, escala, 92f, 120f, 120f)
            g.restore()
        }
    }
}

package com.oficial.gemini.presentation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.LocalReduceMotion
import androidx.wear.compose.material3.Text
import com.oficial.gemini.core.dibujo.Hilos
import com.oficial.gemini.core.dibujo.Icono
import com.oficial.gemini.core.dibujo.Modo
import com.oficial.gemini.core.dibujo.Pulso
import com.oficial.gemini.presentation.theme.Letra
import com.oficial.gemini.presentation.theme.Tono
import kotlinx.coroutines.delay
import kotlin.math.min

/** Las medidas del diseño son las del TicWatch Pro 5 (233 dp de lado); en otra pantalla se encogen o crecen con esto. */
@Composable
internal fun escala() = LocalConfiguration.current.screenWidthDp / 233f

/**
 * Hilos que se mueven con [modo] y con la [voz] (de 0 a 1). Solo gastan batería mientras la esfera se ve y hay algo que mover:
 * unas 30 imágenes por segundo con voz o al cambiar, y la mitad en reposo.
 */
@Composable
internal fun Dibujo(modo: Modo, visible: Boolean, voz: () -> Float, modifier: Modifier = Modifier, pintar: Hilos.(android.graphics.Canvas, Pulso, Float) -> Unit) {
    val quieto = LocalReduceMotion.current
    val pulso = remember { Pulso(modo) }
    val hilos = remember { Hilos() }
    val ahora by rememberUpdatedState(voz)
    var cuadro by remember { mutableIntStateOf(0) }
    LaunchedEffect(modo, visible, quieto) {
        if (quieto) { pulso.fijar(modo); cuadro++; return@LaunchedEffect }
        if (!visible) return@LaunchedEffect
        val espera = if (modo.voz || modo.vel > 1) 24L else 56L
        var antes = withFrameNanos { it }
        do {
            delay(espera)
            val t = withFrameNanos { it }
            val sigue = pulso.avanzar(modo, ahora(), min(.1f, (t - antes) / 1e9f))
            antes = t
            cuadro++
        } while (sigue)
    }
    Canvas(modifier.fillMaxSize()) {
        cuadro // leerlo aquí repinta solo el dibujo
        val e = size.minDimension / 240f
        drawIntoCanvas { c ->
            val g = c.nativeCanvas
            val n = g.save()
            g.scale(e, e)
            hilos.pintar(g, pulso, e)
            g.restoreToCount(n)
        }
    }
}

/** Título y apoyo centrados. Bajan de tamaño juntos hasta caber en [ancho] x [alto] sin partir palabras, también con letra grande. */
@Composable
internal fun Dicho(titulo: String, apoyo: String, tinta: Color, ancho: Dp, alto: Dp, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val medidor = rememberTextMeasurer()
    val (grande, pequena) = remember(titulo, apoyo, ancho, alto, density) {
        with(density) {
            val limite = Constraints(maxWidth = ancho.roundToPx())
            val tamanos = (17 downTo 11).map { Letra.titulo.copy(fontSize = it.sp) to Letra.apoyo.copy(fontSize = (it - 3).coerceIn(10, 13).sp) }
            tamanos.firstOrNull { (letra, menor) ->
                val pie = if (apoyo.isEmpty()) 0 else medidor.measure(apoyo, menor, constraints = limite).size.height + 3.dp.roundToPx()
                titulo.split(' ').all { medidor.measure(it, letra, softWrap = false, maxLines = 1).size.width <= limite.maxWidth } &&
                    medidor.measure(titulo, letra, constraints = limite).size.height + pie <= alto.roundToPx()
            } ?: tamanos.last()
        }
    }
    Column(modifier.width(ancho), Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
        Text(titulo, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Color.White, textAlign = TextAlign.Center, style = grande, overflow = TextOverflow.Ellipsis)
        if (apoyo.isNotEmpty()) Text(apoyo, color = tinta, textAlign = TextAlign.Center, style = pequena)
    }
}

@Composable
internal fun Glifo(icono: Icono, tam: Dp, tinta: Color = Tono.icono) {
    val caminos = remember(icono) { icono.trazos.map { PathParser().parsePathString(it.d).toPath() } }
    Canvas(Modifier.size(tam)) {
        scale(size.width / 24, Offset.Zero) {
            icono.trazos.forEachIndexed { i, t ->
                drawPath(caminos[i], tinta, style = if (t.relleno) Fill else Stroke(t.grosor, cap = StrokeCap.Round, join = StrokeJoin.Round,
                    pathEffect = if (t.guiones.isEmpty()) null else PathEffect.dashPathEffect(t.guiones.toFloatArray())))
            }
        }
    }
}

/** Botón redondo con icono. Se vea como se vea, se toca en 48 dp. */
@Composable
internal fun Redondo(icono: Icono, descripcion: String, onClick: () -> Unit, modifier: Modifier = Modifier, tam: Dp = 44.dp, dibujo: Dp = 20.dp,
    fondo: Color = Tono.boton, tinta: Color = Tono.icono, enabled: Boolean = true) =
    Box(modifier.sizeIn(48.dp, 48.dp).clip(CircleShape).clickable(enabled, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = descripcion }.alpha(if (enabled) 1f else .4f), Alignment.Center) {
        Box(Modifier.size(tam).background(fondo, CircleShape), Alignment.Center) { Glifo(icono, dibujo, tinta) }
    }

internal fun TextStyle.centrado() = copy(textAlign = TextAlign.Center)

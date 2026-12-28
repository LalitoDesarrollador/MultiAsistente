package com.oficial.gemini.presentation

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.AnchorType
import androidx.wear.compose.foundation.CurvedLayout
import androidx.wear.compose.foundation.CurvedModifier
import androidx.wear.compose.foundation.CurvedTextStyle
import androidx.wear.compose.foundation.basicCurvedText
import androidx.wear.compose.foundation.padding
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeTextDefaults
import com.oficial.gemini.core.dibujo.Icono
import com.oficial.gemini.core.dibujo.Tinte
import com.oficial.gemini.core.idioma.tr
import com.oficial.gemini.core.idioma.traducir
import com.oficial.gemini.presentation.theme.Letra
import com.oficial.gemini.presentation.theme.Tono
import com.oficial.gemini.presentation.theme.color

internal val ESFERAS = listOf(Tinte.GEMINI to "Gemini", Tinte.PRIVADO to PRIVATE_ASSISTANT_NAME, Tinte.DUET to "Duet")

/** A qué hora del reloj va la ✕, en grados desde las 12. Si el sistema dibuja ahí su punto del micrófono, basta con cambiar esto. */
private const val ANGULO_CERRAR = 0f

/** Lo que cada esfera presta a la capa fija, que está por encima de las tres. */
@Stable
internal class Mando {
    var llamada by mutableStateOf<LlamadaPuente?>(null)
    var colgar by mutableStateOf(false)
    /** De 0 a 1 mientras gira la corona; si no, null. */
    var volumen by mutableStateOf<Float?>(null)
    /** Cuánto se oscurece bajo la ✕ para que el texto que sube no la toque, y si queda texto por debajo. */
    var velo by mutableFloatStateOf(0f)
    var sigue by mutableStateOf(false)

    fun soltar() { llamada = null; colgar = false; volumen = null; velo = 0f; sigue = false }
}

/** Lo que no se desliza: nombre, hora, ✕, indicador de esfera y volumen. [arrastre] lleva al paginador los gestos que empiezan en la ✕. */
@Composable
internal fun BoxScope.CapaFija(pagina: Int, mando: Mando, onCerrar: () -> Unit, arrastre: Modifier = Modifier) {
    val k = escala()
    val (tinte, original) = ESFERAS[pagina]
    val nombre = traducir(original)
    Box(Modifier.fillMaxWidth().height(72.dp * k).graphicsLayer { alpha = mando.velo }
        .background(Brush.verticalGradient(.62f to Color.Black, 1f to Color.Transparent)))
    if (mando.sigue) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(33.dp * k)
        .background(Brush.verticalGradient(0f to Color.Transparent, .72f to Color.Black)))

    val borde = CurvedModifier.padding(4.dp * k)
    CurvedLayout(Modifier.fillMaxSize().clearAndSetSemantics {}, anchor = 254f, anchorType = AnchorType.End) {
        basicCurvedText(nombre, CurvedTextStyle(Letra.nombre.copy(color = tinte.color)), borde)
    }
    val hora = TimeTextDefaults.rememberTimeSource(TimeTextDefaults.timeFormat()).currentTime()
    CurvedLayout(Modifier.fillMaxSize().clearAndSetSemantics {}, anchor = 286f, anchorType = AnchorType.Start) {
        basicCurvedText(hora, CurvedTextStyle(Letra.hora.copy(color = Color(0xFFDFE6EE))), borde)
    }

    // Un texto curvo ocupa toda la pantalla: descrito ahí, el lector de pantalla no llegaría a lo de debajo.
    Box(Modifier.align(Alignment.TopCenter).offset((-58).dp * k, 12.dp * k).size(60.dp * k, 36.dp * k).semantics { contentDescription = nombre })
    Box(Modifier.align(Alignment.TopCenter).offset(52.dp * k, 12.dp * k).size(48.dp * k, 30.dp * k).semantics { contentDescription = hora })

    val largos = List(3) { animateFloatAsState(if (it == pagina) 15f else 8f, label = "largo") }
    val fuerzas = List(3) { animateFloatAsState(if (it == pagina) 1f else .34f, label = "fuerza") }
    val v = mando.volumen
    var ultimo by remember { mutableFloatStateOf(0f) }
    if (v != null) ultimo = v
    val arco by animateFloatAsState(if (v != null) 1f else 0f, tween(200), label = "volumen")
    Canvas(Modifier.fillMaxSize()) {
        var a = 90 + (largos.sumOf { it.value.toDouble() }.toFloat() + 8) / 2
        repeat(3) {
            arco(112.5f, a, -largos[it].value, 4f, ESFERAS[it].first.color, fuerzas[it].value)
            a -= largos[it].value + 4
        }
        if (arco > 0) {
            arco(110f, 38f, -76f, 6f, Color.White, .18f * arco)
            if (ultimo > 0) arco(110f, 38f, -76f * ultimo, 6f, tinte.color, arco)
        }
    }

    BotonBorde(Icono.CERRAR, if (mando.colgar) tr("Colgar y cerrar") else tr("Cerrar la app"), onCerrar,
        Modifier.align(Alignment.Center).graphicsLayer { rotationZ = ANGULO_CERRAR }.offset(y = 24.dp - 116.5f.dp * k).then(arrastre))
}

/** Botón gris pegado al borde superior: la ✕ de las esferas y el «volver» de los ajustes. El círculo mide 30 dp; se toca en 52 x 48. */
@Composable
internal fun BotonBorde(icono: Icono, descripcion: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val view = LocalView.current
    val toque = remember { MutableInteractionSource() }
    val pulsado by toque.collectIsPressedAsState()
    Box(modifier.size(52.dp, 48.dp).clickable(toque, null, role = Role.Button) {
        if (icono == Icono.CERRAR) view.performHapticFeedback(HapticFeedbackConstants.GESTURE_END)
        onClick()
    }.semantics { contentDescription = descripcion }, Alignment.Center) {
        Box(Modifier.offset(y = 1.5f.dp).size(30.dp).background(if (pulsado) Tono.cerrarPulsado else Tono.cerrar, CircleShape), Alignment.Center) {
            Glifo(icono, 16.dp, Color.White)
        }
    }
}

/** Va dentro de su esfera, no en la capa fija: así, deslizar empezando en él también cambia de esfera. */
@Composable
internal fun Colgar(visible: Boolean, k: Float, modifier: Modifier, onClick: () -> Unit) {
    val forma = remember { PathParser().parsePathString("M15.5 1H124.5C137.5 1 141.500 9 136.500 16A104 104 0 0 1 3.500 16C-1.500 9 2.500 1 15.5 1Z").toPath() }
    AnimatedVisibility(visible, modifier, enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 3 }, exit = fadeOut(tween(160)) + slideOutVertically(tween(220)) { it / 3 }) {
        val toque = remember { MutableInteractionSource() }
        val pulsado by toque.collectIsPressedAsState()
        Box(Modifier.size(140.dp * k, 48.dp).clickable(toque, null, role = Role.Button, onClick = onClick)
            .alpha(if (pulsado) .7f else 1f)
            .drawBehind { val e = size.width / 140; scale(e, Offset(0f, 0f)) { drawContext.transform.translate(0f, 3f); drawPath(forma, Tono.colgar) } }) {
            Row(Modifier.align(Alignment.TopCenter).padding(top = 12.dp * k), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Glifo(Icono.COLGAR, 18.dp, Color.White)
                // El botón no puede crecer, así que su rótulo tampoco.
                Text(tr("Colgar"), color = Color.White, style = Letra.boton.copy(fontSize = with(LocalDensity.current) { (14.dp * k).toSp() }))
            }
        }
    }
}

/** Arco de [radio] y [trazo] en las medidas del diseño, desde [desde] grados y a lo largo de [largo]. */
private fun DrawScope.arco(radio: Float, desde: Float, largo: Float, trazo: Float, color: Color, alfa: Float) {
    val e = size.minDimension / 233
    drawArc(color, desde, largo, false, center - Offset(radio * e, radio * e), Size(2 * radio * e, 2 * radio * e), alfa.coerceIn(0f, 1f), Stroke(trazo * e, cap = StrokeCap.Round))
}

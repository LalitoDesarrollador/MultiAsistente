package com.oficial.gemini.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.oficial.gemini.core.dibujo.Icono
import com.oficial.gemini.core.idioma.tr
import com.oficial.gemini.core.idioma.traducir

private const val APAGADO = .45f
private val caminos = HashMap<Icono, List<Path>>()

/** Decorativo por defecto: casi siempre lleva su texto al lado. */
@Composable
internal fun Dibujo(icono: Icono, tam: Dp, color: Color, modifier: Modifier = Modifier, descripcion: String? = null) = Spacer(
    modifier.size(tam).then(if (descripcion == null) Modifier else Modifier.semantics { contentDescription = descripcion }).drawWithCache {
        val trazos = caminos.getOrPut(icono) { icono.trazos.map { PathParser().parsePathString(it.d).toPath() } }
        onDrawBehind {
            scale(size.width / 24f, size.height / 24f, Offset.Zero) {
                icono.trazos.forEachIndexed { i, t ->
                    drawPath(trazos[i], color, style = if (t.relleno) Fill else Stroke(t.grosor, cap = StrokeCap.Round, join = StrokeJoin.Round,
                        pathEffect = if (t.guiones.isEmpty()) null else PathEffect.dashPathEffect(t.guiones.toFloatArray())))
                }
            }
        }
    })

@Composable
internal fun Encabezado(titulo: String, detalle: String, modifier: Modifier = Modifier, accion: @Composable () -> Unit = {}) =
    Column(modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 6.dp)) {
        Text(titulo, Modifier.semantics { heading() }, style = Letra.Titulo)
        Text(detalle, Modifier.padding(top = 7.dp), color = Tinta.Suave, style = Letra.Cuerpo)
        accion()
    }

@Composable
internal fun Rotulo(texto: String) =
    Text(texto, Modifier.padding(start = 6.dp, end = 6.dp, top = 26.dp, bottom = 9.dp).semantics { heading() }, color = Tinta.Rotulo, style = Letra.Rotulo)

@Composable
internal fun Nota(texto: String, modifier: Modifier = Modifier) =
    Text(texto, modifier.padding(start = 6.dp, end = 6.dp, top = 9.dp), color = Tinta.Suave, style = Letra.Nota)

/** Filas pegadas que se leen como un solo bloque: solo las esquinas de fuera son amplias. */
@Composable
internal fun Grupo(modifier: Modifier = Modifier, opciones: Boolean = false, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).then(if (opciones) Modifier.selectableGroup() else Modifier), Arrangement.spacedBy(3.dp), content = content)

@Composable
internal fun Fila(
    titulo: String, detalle: String? = null, modifier: Modifier = Modifier, icono: Icono? = null, fondo: Color = LocalPaleta.current.fila,
    colorTitulo: Color = Color.Unspecified, final: @Composable RowScope.() -> Unit = {}
) = Row(modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(fondo).heightIn(min = 62.dp).padding(horizontal = 16.dp, vertical = 10.dp),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    if (icono != null) Dibujo(icono, 22.dp, LocalPaleta.current.acento)
    Column(Modifier.weight(1f)) {
        Text(titulo, color = colorTitulo, style = Letra.Fila)
        if (!detalle.isNullOrBlank()) Text(detalle, color = Tinta.Suave, style = Letra.Detalle)
    }
    final()
}

@Composable
internal fun FilaDato(titulo: String, dato: String, detalle: String? = null, colorTitulo: Color = Color.Unspecified) =
    Fila(titulo, detalle, Modifier.semantics(mergeDescendants = true) {}, colorTitulo = colorTitulo) { Text(dato, color = Tinta.Rotulo, style = Letra.Dato) }

@Composable
internal fun FilaSigue(icono: Icono?, titulo: String, detalle: String?, activo: Boolean = true, alTocar: () -> Unit) =
    Fila(titulo, detalle, Modifier.alpha(if (activo) 1f else APAGADO).clip(RoundedCornerShape(8.dp)).clickable(activo, role = Role.Button, onClick = alTocar), icono) {
        Dibujo(Icono.FLECHA, 20.dp, Tinta.Icono)
    }

@Composable
internal fun Interruptor(titulo: String, detalle: String?, puesto: Boolean?, alCambiar: (Boolean) -> Unit) {
    val acento = LocalPaleta.current.acento; val si = puesto == true
    val riel by animateColorAsState(if (si) acento else Tinta.Riel, tween(180), label = "riel")
    val x by animateDpAsState(if (si) 25.dp else 5.dp, tween(180), label = "bola")
    Fila(titulo, detalle, Modifier.alpha(if (puesto == null) APAGADO else 1f).clip(RoundedCornerShape(8.dp))
        .toggleable(si, enabled = puesto != null, role = Role.Switch, onValueChange = alCambiar)) {
        Box(Modifier.size(50.dp, 30.dp).clip(CircleShape).background(riel)) {
            Box(Modifier.offset(x, 5.dp).size(20.dp).background(if (si) Tinta.SobreLima else Color(0xFFC3CED9), CircleShape))
        }
    }
}

/** [tenue] la atenúa sin impedir tocarla: lo elegido se guarda para más adelante. */
@Composable
internal fun Opcion(titulo: String, detalle: String?, elegida: Boolean, activa: Boolean = true, tenue: Boolean = false, alTocar: () -> Unit) {
    val paleta = LocalPaleta.current
    Fila(titulo, detalle, Modifier.alpha(if (activa && !tenue) 1f else APAGADO).clip(RoundedCornerShape(8.dp))
        .selectable(elegida, enabled = activa, role = Role.RadioButton, onClick = alTocar), fondo = if (elegida) paleta.elegida else paleta.fila) {
        Box(Modifier.size(22.dp).border(if (elegida) 7.dp else 2.dp, if (elegida) paleta.acento else Color(0xFF7D8C99), CircleShape))
    }
}

private val izquierda = RoundedCornerShape(26.dp, 10.dp, 10.dp, 26.dp)
private val derecha = RoundedCornerShape(10.dp, 26.dp, 26.dp, 10.dp)

/** Opciones con dibujo, todas a la vista. Sin [elegida] ninguna queda marcada. */
@Composable
internal fun Tarjetas(opciones: List<Pair<Icono, String>>, elegida: Int?, activa: Boolean, alTocar: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).alpha(if (activa) 1f else APAGADO).selectableGroup(), Arrangement.spacedBy(4.dp)) {
        opciones.forEachIndexed { i, (icono, texto) ->
            val si = i == elegida; val color = if (si) Tinta.SobreMenta else Tinta.Suave
            val fondo by animateColorAsState(if (si) Tinta.Menta else Tinta.Fila, tween(200), label = "tarjeta")
            val esquina by animateDpAsState(if (si) 26.dp else 10.dp, tween(200), label = "esquina")
            Column(Modifier.weight(1f).fillMaxHeight().clip(if (i == 0) izquierda else if (i == opciones.lastIndex) derecha else RoundedCornerShape(esquina))
                .background(fondo).selectable(si, enabled = activa, role = Role.RadioButton) { alTocar(i) }.padding(start = 4.dp, end = 4.dp, top = 14.dp, bottom = 12.dp),
                Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                Dibujo(icono, 30.dp, color)
                Text(texto, color = color, textAlign = TextAlign.Center, style = Letra.Segmento)
            }
        }
    }

@Composable
internal fun Doble(uno: String, otro: String, elegido: Int?, tenue: Boolean = false, alTocar: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).alpha(if (elegido != null && !tenue) 1f else APAGADO).selectableGroup(), Arrangement.spacedBy(3.dp)) {
        listOf(uno, otro).forEachIndexed { i, texto ->
            val si = i == elegido
            val fondo by animateColorAsState(if (si) LocalPaleta.current.acento else Tinta.Fila, tween(200), label = "mitad")
            Box(Modifier.weight(1f).fillMaxHeight().heightIn(min = 50.dp)
                .clip(if (i == 0) RoundedCornerShape(25.dp, 8.dp, 8.dp, 25.dp) else RoundedCornerShape(8.dp, 25.dp, 25.dp, 8.dp))
                .background(fondo).selectable(si, enabled = elegido != null, role = Role.RadioButton) { alTocar(i) }.padding(horizontal = 8.dp, vertical = 8.dp), Alignment.Center) {
                Text(texto, color = if (si) Tinta.SobreLima else Tinta.Suave, textAlign = TextAlign.Center, style = Letra.Doble)
            }
        }
    }

/** Se mueve con el dedo, pero solo avisa al soltar. [valor] null: el reloj aún no lo ha dicho. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Corredera(titulo: String, valor: Float?, rango: ClosedFloatingPointRange<Float>, pasos: Int, texto: (Float) -> String, alSoltar: (Float) -> Unit) {
    val acento = LocalPaleta.current.acento; val fila = LocalPaleta.current.fila
    var arrastre by remember { mutableStateOf<Float?>(null) }
    val visto = arrastre ?: valor ?: rango.start
    Column(Modifier.fillMaxWidth().alpha(if (valor == null) APAGADO else 1f).clip(RoundedCornerShape(8.dp)).background(fila).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
            Text(titulo, Modifier.weight(1f).alignByBaseline(), style = Letra.Fila)
            Text(if (valor == null) "—" else texto(visto), Modifier.alignByBaseline(), color = Tinta.Rotulo, style = Letra.Dato)
        }
        Slider(visto, { arrastre = it }, Modifier.fillMaxWidth().height(48.dp).semantics { contentDescription = titulo; stateDescription = if (valor == null) tr("Sin datos del reloj") else texto(visto) },
            enabled = valor != null, valueRange = rango, steps = pasos,
            onValueChangeFinished = { arrastre?.let { if (it != valor) alSoltar(it) }; arrastre = null },
            thumb = {
                Spacer(Modifier.size(5.dp, 36.dp).drawBehind {
                    val aro = 5.dp.toPx()
                    drawRoundRect(fila, Offset(-aro, -aro), Size(size.width + 2 * aro, size.height + 2 * aro), CornerRadius(8.dp.toPx()))
                    drawRoundRect(Color.White, cornerRadius = CornerRadius(3.dp.toPx()))
                })
            },
            track = { estado ->
                Spacer(Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(8.dp)).drawBehind {
                    drawRect(Tinta.Riel)
                    drawRect(acento, size = Size(size.width * (estado.value - rango.start) / (rango.endInclusive - rango.start), size.height))
                })
            })
    }
}

@Composable
internal fun Boton(
    texto: String, alTocar: () -> Unit, modifier: Modifier = Modifier, activo: Boolean = true, fondo: Color = LocalPaleta.current.tono,
    color: Color = Tinta.Texto, alto: Dp = 48.dp, margen: Dp = 16.dp, letra: TextStyle = Letra.Tono
) = Box(modifier.alpha(if (activo) 1f else APAGADO).clip(forma).background(fondo).clickable(activo, role = Role.Button, onClick = alTocar)
    .heightIn(min = alto).padding(horizontal = margen, vertical = 10.dp), Alignment.Center) { Text(texto, color = color, textAlign = TextAlign.Center, style = letra) }

private val forma: Shape = RoundedCornerShape(25.dp)

/** La acción principal: una por pantalla. */
@Composable
internal fun BotonLleno(texto: String, alTocar: () -> Unit, modifier: Modifier = Modifier, activo: Boolean = true, coral: Boolean = false) =
    Boton(texto, alTocar, modifier, activo, if (coral) Tinta.Coral else LocalPaleta.current.acento, if (coral) Tinta.SobreCoral else Tinta.SobreMenta, 50.dp, 24.dp, Letra.Fuerte)

@Composable
internal fun AvisoBreve(aviso: Aviso?, modifier: Modifier = Modifier) {
    // Al irse sigue mostrando el último texto, en vez de encogerse vacío.
    var ultimo by remember { mutableStateOf(aviso) }
    if (aviso != null) ultimo = aviso
    AnimatedVisibility(aviso != null, modifier.semantics { liveRegion = LiveRegionMode.Polite }, fadeIn(tween(200)) + slideInVertically(tween(200)) { it / 2 },
        fadeOut(tween(200)) + slideOutVertically(tween(200)) { it / 2 }) {
        Row(Modifier.clip(RoundedCornerShape(22.dp)).background(Color(0xFFE9F1F6)).padding(horizontal = 18.dp, vertical = 10.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
            if (ultimo?.hecho == true) Dibujo(Icono.LISTO, 18.dp, Color(0xFF0A1218))
            Text(traducir(ultimo?.texto.orEmpty()), Modifier.weight(1f, fill = false), color = Color(0xFF0A1218), style = Letra.Segmento)
        }
    }
}

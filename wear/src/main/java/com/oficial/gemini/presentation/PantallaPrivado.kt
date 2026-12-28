package com.oficial.gemini.presentation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.rotary.onPreRotaryScrollEvent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.Text
import com.oficial.gemini.core.dibujo.Icono
import com.oficial.gemini.core.dibujo.Modo
import com.oficial.gemini.core.dibujo.Tinte
import com.oficial.gemini.core.idioma.tr
import com.oficial.gemini.presentation.theme.Letra
import com.oficial.gemini.presentation.theme.Tono
import com.oficial.gemini.presentation.theme.color

/** A partir de aquí la respuesta va en letra más pequeña, para leerla con menos giros de corona. */
private const val RESPUESTA_LARGA = 90
private val LIMA = Tinte.PRIVADO.color

internal class AccionesPrivado(
    val hablar: () -> Unit = {}, val borrar: () -> Unit = {}, val leer: (String) -> Unit = {}, val ajustes: () -> Unit = {},
    /** Orden de música: «anterior», «alterna la reproducción» o «siguiente». */
    val musica: (String) -> Unit = {},
    /** Giro de la corona con música a la vista, en píxeles. */
    val volumen: (Float) -> Unit = {}
)

/** Solo el aspecto de la esfera central. [historial], de la más nueva a la más vieja. */
@Composable
internal fun PantallaPrivado(cara: CaraPrivado, historial: List<ChatMessage>, mando: Mando, visible: Boolean, puedeHablar: Boolean, ocupado: Boolean,
    voz: () -> Float, acciones: AccionesPrivado, lista: LazyListState = rememberLazyListState()) {
    val k = escala()
    val alto = LocalConfiguration.current.screenHeightDp.dp
    val density = LocalDensity.current
    val corta = cara.respuesta != null
    val ultima = historial.firstOrNull()?.takeIf { !it.isUser }
    val anteriores = if (corta && ultima?.text == cara.respuesta) historial.drop(1) else historial
    val gira by rememberUpdatedState(acciones.volumen)

    // La órbita sube con el texto en vez de quedarse debajo de él.
    val corrido by remember(lista) { derivedStateOf { if (lista.firstVisibleItemIndex == 0) lista.firstVisibleItemScrollOffset.toFloat() else Float.MAX_VALUE } }
    val aLaVista by remember(lista) { derivedStateOf { with(density) { corrido < (100.dp * k).toPx() } } }
    LaunchedEffect(lista) { snapshotFlow { corrido }.collect { mando.velo = with(density) { (it / 24.dp.toPx()).coerceIn(0f, 1f) } } }
    LaunchedEffect(lista) { snapshotFlow { lista.canScrollForward }.collect { mando.sigue = it } }
    DisposableEffect(mando) { onDispose { mando.soltar() } }

    val chica by animateFloatAsState(if (corta) 1f else 0f, label = "órbita")
    Box(Modifier.fillMaxSize().graphicsLayer { if (aLaVista) translationY = -corrido else alpha = 0f }) {
        Dibujo(cara.modo, visible && aLaVista, voz) { g, e, px -> orbitas(g, e, px, lerp(47f, 27f, chica), 120f, lerp(95f, 72f, chica), if (chica > .5f) 4 else 7) }
    }

    val hablar = Modifier.clickable(remember { MutableInteractionSource() }, null, puedeHablar, if (cara.modo == Modo.REPOSO) tr("Hablar con Privado") else tr("Volver a hablar"), Role.Button, acciones.hablar)
    val foco = remember { FocusRequester() }
    LazyColumn(Modifier.fillMaxSize()
        .onPreRotaryScrollEvent { if (cara.musica) gira(it.verticalScrollPixels); cara.musica }
        .requestFocusOnHierarchyActive().rotaryScrollable(RotaryScrollableDefaults.behavior(lista), foco),
        lista, PaddingValues(bottom = if (corta || anteriores.isNotEmpty()) 46.dp * k else 0.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val lado = Modifier.fillMaxWidth().padding(horizontal = 24.dp * k)
        if (corta) {
            item(key = "orbita") { Box(Modifier.fillMaxWidth().height(97.dp * k).then(hablar)) }
            item(key = "respuesta") {
                Column(lado, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(cara.autor, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, if (cara.modo == Modo.ERROR) Tinte.ERROR.color else LIMA, style = Letra.autor.centrado())
                    val texto = cara.respuesta!!
                    Text(texto, Modifier.padding(top = 4.dp, bottom = 12.dp), Color.White, style = (if (texto.length > RESPUESTA_LARGA) Letra.respuestaLarga else Letra.respuesta).centrado())
                }
            }
            if (cara.musica) item(key = "musica") {
                Row(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                    Redondo(Icono.PREVIA, tr("Anterior"), { acciones.musica(tr("anterior")) })
                    Redondo(Icono.PAUSA, tr("Pausar o reanudar"), { acciones.musica(tr("alterna la reproducción")) }, tam = 56.dp, dibujo = 24.dp, fondo = LIMA, tinta = Tono.tinta)
                    Redondo(Icono.SIGUIENTE, tr("Siguiente"), { acciones.musica(tr("siguiente")) })
                }
            }
        } else item(key = "portada") {
            Box(Modifier.fillMaxWidth().height(alto).then(hablar)) {
                Dicho(cara.titulo, cara.apoyo, if (cara.modo == Modo.ERROR) Tinte.ERROR.color else LIMA, 164.dp * k, (if (cara.ajustes) 46.dp else 70.dp) * k,
                    Modifier.align(Alignment.Center).offset(y = 54.5f.dp * k))
                if (cara.ajustes) Redondo(Icono.AJUSTES, tr("Ajustes"), acciones.ajustes, Modifier.align(Alignment.TopCenter).offset(y = 180.dp * k), fondo = Color.Transparent, tinta = Color(0xFFC3CED9))
            }
        }
        if (corta || anteriores.isNotEmpty()) item(key = "acciones") {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Redondo(Icono.BORRAR, tr("Borrar conversación"), acciones.borrar, enabled = historial.isNotEmpty() && !ocupado)
                if (corta && ultima != null && !ocupado) Redondo(Icono.ALTAVOZ, tr("Leer respuesta"), { acciones.leer(ultima.text) })
                Redondo(Icono.AJUSTES, tr("Ajustes"), acciones.ajustes)
            }
        }
        items(anteriores, key = { it.id }) { Burbuja(it, lado.padding(top = 8.dp), enabled = !it.isUser && !ocupado) { acciones.leer(it.text) } }
    }
    // El indicador se enseña un momento aunque no haya nada que desplazar.
    val hayMas by remember(lista) { derivedStateOf { lista.canScrollForward || lista.canScrollBackward } }
    if (hayMas) Box(Modifier.fillMaxSize()) { ScrollIndicator(lista, Modifier.align(Alignment.CenterEnd)) }
}

@Composable
private fun Burbuja(m: ChatMessage, modifier: Modifier, enabled: Boolean, leer: () -> Unit) =
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(if (m.isUser) Color(0xFF1D2912) else Color(0xFF161C21))
        .clickable(enabled, tr("Leer en voz alta"), Role.Button, onClick = leer).padding(horizontal = 14.dp, vertical = 9.dp)) {
        Text(m.author(), color = LIMA, style = Letra.autor)
        Text(m.visible(), color = Color.White, style = Letra.burbuja)
    }

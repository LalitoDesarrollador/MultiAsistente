package com.oficial.gemini.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.DragScope
import androidx.compose.foundation.gestures.DraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.GestureInclusion
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.PagerState
import androidx.wear.compose.material3.SwipeToDismissBox
import com.oficial.gemini.core.dibujo.Modo
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round

/** Nombre visible de la esfera central. En el código y los documentos sigue siendo Órbita. */
internal const val PRIVATE_ASSISTANT_NAME = "Privado"

/** Deslizar desde el borde izquierdo es salir de la app, en cualquier esfera; el resto de la pantalla cambia de esfera. */
private object BordeParaSalir : GestureInclusion {
    override fun ignoreGestureStart(offset: Offset, layoutCoordinates: LayoutCoordinates): Boolean {
        val raiz = layoutCoordinates.findRootCoordinates()
        return raiz.localPositionOf(layoutCoordinates, offset).x < raiz.size.width * .15f
    }
}

/** Pantalla que se va al deslizarla hacia la derecha. SwipeToDismissBox no pinta lo que queda detrás: aquí es negro. */
@Composable
internal fun SeCierraDeslizando(onCerrar: () -> Unit, contenido: @Composable BoxScope.() -> Unit) {
    BackHandler(onBack = onCerrar)
    val normal = LocalViewConfiguration.current
    val paciente = remember(normal) { object : ViewConfiguration by normal { override val touchSlop get() = normal.touchSlop * 1.3f } }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // El paginador de Wear espera 1,1 veces el umbral normal: con el mismo, un dedo lento cerraría la app en vez de cambiar de esfera.
        CompositionLocalProvider(LocalViewConfiguration provides paciente) {
            SwipeToDismissBox(onDismissed = onCerrar, backgroundScrimColor = Color.Black, contentScrimColor = Color.Black) { fondo ->
                if (!fondo) CompositionLocalProvider(LocalViewConfiguration provides normal) { contenido() }
            }
        }
    }
}

/**
 * La ✕ está por encima del paginador y le taparía el gesto: por eso lo mueve ella. No sirve el asentado del paginador, que decide con el
 * último gesto que él vio: un toque que resbala podría cambiar de esfera y llamar.
 */
@Composable
private fun Modifier.arrastra(state: PagerState): Modifier {
    val rapido = with(LocalDensity.current) { 400.dp.toPx() }
    val arrastre = remember(state) { object : DraggableState {
        override suspend fun drag(dragPriority: MutatePriority, block: suspend DragScope.() -> Unit) = state.scroll(dragPriority) {
            val hoja = this
            object : DragScope { override fun dragBy(pixels: Float) { hoja.scrollBy(-pixels) } }.block()
        }
        override fun dispatchRawDelta(delta: Float) { state.dispatchRawDelta(-delta) }
    } }
    return draggable(arrastre, Orientation.Horizontal, onDragStopped = { velocidad ->
        state.animateScrollToPage(paginaAlSoltar(state.currentPage + state.currentPageOffsetFraction, velocidad, rapido, state.pageCount))
    })
}

/** Un gesto rápido pasa a la esfera hacia la que va; uno lento, a la más cercana. */
internal fun paginaAlSoltar(posicion: Float, velocidad: Float, rapido: Float, paginas: Int): Int =
    (if (velocidad <= -rapido) ceil(posicion) else if (velocidad >= rapido) floor(posicion) else round(posicion)).toInt().coerceIn(0, paginas - 1)

/**
 * Las tres esferas y, encima y quieta, la capa con la ✕. [mandos] une cada esfera con esa capa.
 * [solicitud] cuenta los accesos directos: la página que abren la eligió el usuario, así que puede llamar sin otro toque.
 */
@Composable
internal fun AssistantDeck(state: PagerState, mandos: List<Mando>, solicitud: Int, onCerrar: () -> Unit, orbit: @Composable BoxScope.(Mando) -> Unit) {
    val inicial = remember { state.settledPage }
    var elegida by remember { mutableStateOf(solicitud > 0) }
    LaunchedEffect(state.settledPage, solicitud) { if (solicitud > 0 || state.settledPage != inicial) elegida = true }
    SeCierraDeslizando(onCerrar) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(state, Modifier.fillMaxSize(), gestureInclusion = BordeParaSalir) { page ->
                Box(Modifier.fillMaxSize()) {
                    if (page != 1) {
                        val (tinte, nombre) = ESFERAS[page]
                        EsferaPuente(tinte, nombre, mandos[page], asentada = state.settledPage == page, visible = state.currentPage == page, automatica = elegida, solicitud = solicitud)
                    } else if (state.settledPage == 1) orbit(mandos[1])
                    // Mientras se desliza solo está el dibujo: el micrófono no debe abrirse de paso.
                    else Dibujo(Modo.REPOSO, false, { 0f }) { g, e, px -> orbitas(g, e, px) }
                }
            }
            CapaFija(state.currentPage, mandos[state.currentPage], onCerrar, Modifier.arrastra(state))
        }
    }
}

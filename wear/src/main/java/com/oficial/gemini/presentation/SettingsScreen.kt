package com.oficial.gemini.presentation

import android.app.Activity
import android.app.RemoteInput
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.Text
import androidx.wear.input.RemoteInputIntentHelper
import com.oficial.gemini.core.dibujo.Icono
import com.oficial.gemini.core.dibujo.Tinte
import com.oficial.gemini.core.idioma.Idioma
import com.oficial.gemini.core.idioma.tr
import com.oficial.gemini.core.puente.Canal
import com.oficial.gemini.presentation.theme.Letra
import com.oficial.gemini.presentation.theme.Tono
import com.oficial.gemini.presentation.theme.color
import kotlinx.coroutines.delay

private const val API_KEY_REMOTE_INPUT = "api_key_input"
private const val PASO = 0.25f
private val LIMA = Tinte.PRIVADO.color

/** Los ajustes tal como están guardados en el reloj. [voces]: los nombres de las voces en el idioma elegido que no necesitan internet. */
internal data class Ajustes(
    val vista: Int = 0, val automatico: Boolean = false, val entrada: VoiceInputMode = VoiceInputMode.FAST_SYSTEM, val porTelefono: Boolean = false,
    val leer: Boolean = true, val voces: List<String> = emptyList(), val voz: String? = null, val velocidad: Float = 1f, val volumen: Float = 1f,
    val conClave: Boolean = false, val registrar: Boolean = false
)

internal class CambiosDeAjustes(
    val vista: (Int) -> Unit = {}, val automatico: (Boolean) -> Unit = {}, val entrada: (VoiceInputMode) -> Unit = {}, val porTelefono: (Boolean) -> Unit = {},
    val leer: (Boolean) -> Unit = {}, val voz: (String?) -> Unit = {}, val velocidad: (Float) -> Unit = {}, val volumen: (Float) -> Unit = {},
    val probar: () -> Unit = {}, val alMaximo: () -> Unit = {}, val clave: (String) -> Unit = {}, val borrarClave: () -> Unit = {},
    val idioma: (String) -> Unit = {}, val registrar: (Boolean) -> Unit = {}, val borrarRegistros: () -> Unit = {}, val volver: () -> Unit = {}
)

@Composable
internal fun SettingsScreen(a: Ajustes, cambia: CambiosDeAjustes, lista: ScalingLazyListState = rememberScalingLazyListState(0)) {
    val k = escala()
    val teclado = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) result.data?.let { androidx.core.app.RemoteInput.getResultsFromIntent(it) }
            ?.getCharSequence(API_KEY_REMOTE_INPUT)?.toString()?.takeIf(String::isNotBlank)?.let(cambia.clave)
    }
    fun pedirClave() {
        val intent: Intent = RemoteInputIntentHelper.createActionRemoteInputIntent() ?: return
        RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(RemoteInput.Builder(API_KEY_REMOTE_INPUT).setLabel(tr("Clave de Gemini")).build()))
        teclado.launch(intent)
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        ScalingLazyColumn(Modifier.fillMaxSize(), lista, PaddingValues(17.dp * k, 46.dp * k, 17.dp * k, 54.dp * k), verticalArrangement = Arrangement.spacedBy(5.dp), autoCentering = null) {
            item { Text(tr("Ajustes"), Modifier.semantics { heading() }, Color.White, style = Letra.cabecera) }

            grupo(tr("Gemini y Duet en el teléfono"))
            opcion(tr("A la vista"), tr("Ocupa la pantalla"), a.vista == 0) { cambia.vista(0) }
            opcion(tr("Al fondo"), tr("Se abre y se aparta"), a.vista == Canal.FONDO.toInt()) { cambia.vista(Canal.FONDO.toInt()) }
            opcion(tr("Ocultos"), tr("No llega a verse"), a.vista == Canal.OCULTA.toInt()) { cambia.vista(Canal.OCULTA.toInt()) }

            grupo(tr("Cómo te escucha Privado"))
            interruptor(tr("Automático"), tr("Live, y Gboard de respaldo"), a.automatico, cambio = cambia.automatico)
            opcion("Gboard", tr("La más rápida"), a.entrada == VoiceInputMode.FAST_SYSTEM, !a.automatico) { cambia.entrada(VoiceInputMode.FAST_SYSTEM) }
            opcion(tr("Manos libres"), tr("Envía al hacer silencio"), a.entrada == VoiceInputMode.HANDS_FREE, !a.automatico) { cambia.entrada(VoiceInputMode.HANDS_FREE) }
            opcion("Transcribe Live", tr("Texto en directo"), a.entrada == VoiceInputMode.TRANSCRIBE_LIVE, !a.automatico) { cambia.entrada(VoiceInputMode.TRANSCRIBE_LIVE) }
            interruptor(tr("Consultar por el teléfono"), tr("Más lento que el reloj"), a.porTelefono, !a.automatico, cambia.porTelefono)

            grupo(tr("Voz"))
            interruptor(tr("Leer respuestas"), "", a.leer, cambio = cambia.leer)
            item {
                // La posición 0 es la voz del sistema.
                val i = a.voces.indexOf(a.voz) + 1
                val puede = a.voces.isNotEmpty()
                fun poner(n: Int) = cambia.voz(a.voces.getOrNull(n.mod(a.voces.size + 1) - 1))
                Fila(lado = 2.dp, separa = 0.dp) {
                    Redondo(Icono.ATRAS, tr("Voz anterior"), { poner(i - 1) }, Modifier, 32.dp, 16.dp, Color.Transparent, enabled = puede)
                    Rotulo(tr("Voz"), if (i == 0) tr("La del sistema") else tr("{0} de {1}", i, a.voces.size), Modifier.weight(1f).semantics(true) {}, centrado = true)
                    Redondo(Icono.FLECHA, tr("Voz siguiente"), { poner(i + 1) }, Modifier, 32.dp, 16.dp, Color.Transparent, enabled = puede)
                }
            }
            item { Deslizador(tr("Velocidad"), "%.2f×".format(Idioma.locale, a.velocidad), a.velocidad, WatchSettingsStore.MIN_SPEECH_RATE, WatchSettingsStore.MAX_SPEECH_RATE, cambia.velocidad) }
            item { Deslizador(tr("Volumen de voz"), "${Math.round(a.volumen * 100)} %", a.volumen, WatchSettingsStore.MIN_SPEECH_VOLUME, WatchSettingsStore.MAX_SPEECH_VOLUME, cambia.volumen,
                if (a.volumen > 1) tr("Puede sonar distorsionada") else null) }
            accion(tr("Probar la voz"), "", cambia.probar)
            accion(tr("Reloj al volumen máximo"), "", cambia.alMaximo)

            // Cada idioma con su propio nombre, para poder volver desde el otro.
            grupo("Idioma · Language")
            opcion("Español", "", !Idioma.ingles) { cambia.idioma(Idioma.ES) }
            opcion("English", "", Idioma.ingles) { cambia.idioma(Idioma.EN) }

            grupo(tr("Clave y registros"))
            accion(if (a.conClave) tr("Cambiar la clave") else tr("Guardar una clave"), if (a.conClave) tr("Guardada y cifrada en el reloj") else tr("Este reloj no tiene ninguna"), ::pedirClave)
            if (a.conClave) confirmada(tr("Borrar la clave del reloj"), tr("Clave borrada"), cambia.borrarClave)
            interruptor(tr("Registrar conversaciones"), tr("Máximo 48\u00A0KB, sin audio"), a.registrar, cambio = cambia.registrar)
            confirmada(tr("Borrar registros"), tr("Registros borrados"), cambia.borrarRegistros)
        }
        Box(Modifier.fillMaxWidth().height(56.dp * k).background(Brush.verticalGradient(.62f to Color.Black, 1f to Color.Transparent)))
        BotonBorde(Icono.ATRAS, tr("Volver"), cambia.volver, Modifier.align(Alignment.TopCenter))
        ScrollIndicator(lista, Modifier.align(Alignment.CenterEnd))
    }
}

private fun ScalingLazyListScope.grupo(texto: String) = item {
    Text(texto, Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 9.dp, bottom = 2.dp).semantics { heading() }, Tono.secundario, style = Letra.grupo.centrado())
}

private fun ScalingLazyListScope.opcion(titulo: String, detalle: String, activa: Boolean, enabled: Boolean = true, elegir: () -> Unit) = item {
    Fila(Modifier.selectable(activa, enabled, Role.RadioButton, onClick = elegir), if (activa) Tono.filaActiva else Tono.fila, enabled) {
        Rotulo(titulo, detalle, Modifier.weight(1f))
        Box(Modifier.size(18.dp).border(if (activa) 5.5f.dp else 2.dp, if (activa) LIMA else Color(0xFF7D8994), CircleShape))
    }
}

private fun ScalingLazyListScope.interruptor(titulo: String, detalle: String, activo: Boolean, enabled: Boolean = true, cambio: (Boolean) -> Unit) = item {
    Fila(Modifier.toggleable(activo, enabled, Role.Switch, onValueChange = cambio), enabled = enabled) {
        Rotulo(titulo, detalle, Modifier.weight(1f))
        Box(Modifier.size(34.dp, 20.dp).background(if (activo) LIMA else Color(0xFF3A444D), CircleShape).padding(3.dp)) {
            Box(Modifier.align(if (activo) Alignment.CenterEnd else Alignment.CenterStart).size(14.dp).background(if (activo) Tono.tinta else Color(0xFFC8D1D9), CircleShape))
        }
    }
}

private fun ScalingLazyListScope.accion(titulo: String, detalle: String, hacer: () -> Unit) = item {
    Fila(Modifier.clickable(role = Role.Button, onClick = hacer)) { Rotulo(titulo, detalle, Modifier.weight(1f)) }
}

/** Lo que no se puede deshacer pide un segundo toque. */
private fun ScalingLazyListScope.confirmada(titulo: String, hecho: String, hacer: () -> Unit) = item {
    var paso by remember { mutableStateOf(0) }
    LaunchedEffect(paso) { if (paso > 0) { delay(4_000); paso = 0 } }
    Fila(Modifier.clickable(role = Role.Button) { if (paso == 1) { hacer(); paso = 2 } else paso = 1 }) {
        Rotulo(if (paso == 2) hecho else titulo, if (paso == 1) tr("Toca otra vez para borrar") else "", Modifier.weight(1f))
    }
}

@Composable
private fun Fila(modifier: Modifier = Modifier, fondo: Color = Tono.fila, enabled: Boolean = true, lado: Dp = 14.dp, separa: Dp = 8.dp, contenido: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().alpha(if (enabled) 1f else .45f).clip(RoundedCornerShape(22.dp)).background(fondo).then(modifier)
        .heightIn(min = 48.dp).padding(horizontal = lado, vertical = 7.dp), Arrangement.spacedBy(separa), Alignment.CenterVertically, contenido)

@Composable
private fun Rotulo(titulo: String, detalle: String, modifier: Modifier, centrado: Boolean = false) =
    Column(modifier, horizontalAlignment = if (centrado) Alignment.CenterHorizontally else Alignment.Start) {
        val lado = if (centrado) TextAlign.Center else TextAlign.Start
        Text(titulo, color = Color.White, textAlign = lado, style = Letra.fila)
        if (detalle.isNotEmpty()) Text(detalle, color = Tono.secundario, textAlign = lado, style = Letra.detalle)
    }

@Composable
private fun Deslizador(titulo: String, valor: String, v: Float, minimo: Float, maximo: Float, cambio: (Float) -> Unit, nota: String? = null) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Tono.fila).padding(horizontal = 4.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp).semantics(true) {}, Arrangement.spacedBy(6.dp)) {
            Text(titulo, Modifier.weight(1f), Color.White, style = Letra.fila)
            Text(valor, maxLines = 1, color = Color(0xFFDFE6EE), style = Letra.apoyo)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Signo("−", tr("Bajar: {0}", titulo), valor, v > minimo) { cambio((v - PASO).coerceAtLeast(minimo)) }
            Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(Color(0xFF3A444D))) {
                Box(Modifier.fillMaxWidth(((v - minimo) / (maximo - minimo)).coerceIn(0f, 1f)).height(8.dp).background(LIMA))
            }
            Signo("+", tr("Subir: {0}", titulo), valor, v < maximo) { cambio((v + PASO).coerceAtMost(maximo)) }
        }
        nota?.let { Text(it, Modifier.fillMaxWidth(), Tono.secundario, style = Letra.detalle.centrado()) }
    }

@Composable
private fun Signo(signo: String, descripcion: String, valor: String, enabled: Boolean, onClick: () -> Unit) =
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(enabled, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = descripcion; stateDescription = valor }.alpha(if (enabled) 1f else .4f), Alignment.Center) {
        Text(signo, color = Color.White, style = Letra.titulo.copy(fontSize = 20.spFijo()))
    }

/** Los signos son dibujos, no texto: no crecen con la letra del sistema. */
@Composable
private fun Int.spFijo() = with(androidx.compose.ui.platform.LocalDensity.current) { this@spFijo.dp.toSp() }

package com.oficial.gemini.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.oficial.gemini.core.dibujo.Icono
import com.oficial.gemini.core.idioma.tr
import com.oficial.gemini.core.idioma.traducir
import com.oficial.gemini.ui.Boton
import com.oficial.gemini.ui.BotonLleno
import com.oficial.gemini.ui.Confirmar
import com.oficial.gemini.ui.Dibujo
import com.oficial.gemini.ui.Encabezado
import com.oficial.gemini.ui.Letra
import com.oficial.gemini.ui.Nota
import com.oficial.gemini.ui.Tinta

/** [encendida] null: Google Home no dice cómo está. [repetida]: hay otra con el mismo nombre y hace falta ver su identificador. */
internal data class LuzVista(val id: String, val nombre: String, val encendida: Boolean?, val puedeEncender: Boolean, val puedeApagar: Boolean, val repetida: Boolean = false)

internal data class EstadoGoogleHome(
    val disponible: Boolean = true, val conectado: Boolean = false, val ocupado: Boolean = false, val mensaje: String = "", val resultado: String = "",
    val luces: List<LuzVista> = emptyList(), val otros: List<HomeDeviceSummary> = emptyList(), val porConfirmar: Pair<LuzVista, Boolean>? = null)

@Composable
internal fun PantallaGoogleHome(
    e: EstadoGoogleHome, alVolver: () -> Unit, alConectar: () -> Unit, alActualizar: () -> Unit,
    alPedir: (LuzVista, Boolean) -> Unit, alConfirmar: () -> Unit, alCancelar: () -> Unit
) {
    val margen = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()
    Box(Modifier.fillMaxSize().background(Tinta.Fondo).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)), Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 600.dp).fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp + margen), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            item {
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = alVolver), Alignment.Center) { Dibujo(Icono.ATRAS, 24.dp, Tinta.Texto, descripcion = tr("Volver")) }
                Encabezado("Google Home", tr("Desde el reloj puedes pedir encendido, apagado, brillo o color, según lo que Google Home permita. No hace falta dejar abierta esta pantalla."))
                Nota(tr("Google puede pedir acceso a la casa completa durante las pruebas. La lista solo se ve aquí: no se guarda ni se envía a Gemini."))
            }
            item {
                FlowRow(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                    val texto = if (e.ocupado) tr("Espera…") else tr("Conectar Google Home"); val libre = e.disponible && !e.ocupado
                    if (e.conectado) Boton(texto, alConectar, activo = libre) else BotonLleno(texto, alConectar, activo = libre)
                    Boton(tr("Actualizar"), alActualizar, activo = libre, alto = if (e.conectado) 48.dp else 50.dp)
                }
                Column(Modifier.padding(bottom = 17.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                    if (e.mensaje.isNotEmpty()) Nota(traducir(e.mensaje))
                    if (e.resultado.isNotEmpty()) Nota(traducir(e.resultado))
                }
            }
            items(e.luces, { it.id }) { Luz(it, e.conectado && !e.ocupado, alPedir) }
            items(e.otros, { "inventory:${it.id}" }) { HomeReadOnlyDeviceCard(it) }
        }
    }
    e.porConfirmar?.let { (luz, encender) ->
        Confirmar(if (encender) tr("¿Encender esta luz?") else tr("¿Apagar esta luz?"), tr("{0}\nSe enviará una única orden a este dispositivo.", luz.nombre), if (encender) tr("Encender") else tr("Apagar"), alConfirmar, peligro = false, alCancelar)
    }
}

@Composable
private fun Tarjeta(content: @Composable () -> Unit) =
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Tinta.Fila).padding(16.dp), Arrangement.spacedBy(4.dp)) { content() }

@Composable
private fun Luz(luz: LuzVista, activa: Boolean, alPedir: (LuzVista, Boolean) -> Unit) = Tarjeta {
    Text(luz.nombre, style = Letra.Fila)
    Text(when (luz.encendida) { true -> tr("Encendida"); false -> tr("Apagada"); null -> tr("Estado desconocido") }, color = Tinta.Suave, style = Letra.Detalle)
    if (luz.repetida) Text(tr("Identificador: {0}", luz.id), color = Tinta.Suave, style = Letra.Detalle)
    FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        Boton(tr("Encender"), { alPedir(luz, true) }, activo = activa && luz.puedeEncender)
        Boton(tr("Apagar"), { alPedir(luz, false) }, activo = activa && luz.puedeApagar)
    }
}

@Composable
internal fun HomeReadOnlyDeviceCard(device: HomeDeviceSummary) = Tarjeta {
    Text(device.name, style = Letra.Fila)
    Text(traducir(device.category) + " · " + traducir(device.connection), color = Tinta.Suave, style = Letra.Detalle)
    Text(tr("Sin botones aquí. Pedirlo por voz depende de lo que Google Home comparta."), color = Tinta.Suave, style = Letra.Detalle)
}

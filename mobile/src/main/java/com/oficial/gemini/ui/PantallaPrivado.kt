package com.oficial.gemini.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oficial.gemini.core.dibujo.Icono
import com.oficial.gemini.core.idioma.tr
import com.oficial.gemini.core.idioma.traducir
import com.oficial.gemini.core.proxy.CompanionProtocol as Ajuste

private val entradas = listOf(
    Triple("fast_system", "Gboard", "La más rápida. Confirmas con ✓"),
    Triple("hands_free", "Manos libres", "Envía cuando guardas silencio"),
    Triple("transcribe_live", "Transcribe Live", "Texto en directo. Experimental"))

@Composable
internal fun PantallaPrivado(e: Estado, acciones: Acciones, alAbrir: (Hoja) -> Unit) = Column {
    val a = e.ajustes; val automatico = a?.automaticMode == true; val libre = e.tarea == null
    Row(verticalAlignment = Alignment.CenterVertically) {
        Encabezado(tr("Privado"), tr("Tu asistente con clave propia"), Modifier.weight(1f))
        Orbe(Modifier.offset(x = 4.dp))
    }
    if (a == null) Nota(tr("El reloj aún no ha contestado: sus ajustes aparecerán aquí cuando lo haga."))

    Rotulo(tr("Cómo te escucha"))
    Grupo(opciones = true) {
        Interruptor(tr("Elegir automáticamente"), tr("Live con buena red y Gboard de respaldo"), a?.automaticMode) { acciones.ajustar(Ajuste.SETTING_AUTOMATIC_MODE, it) }
        entradas.forEach { (valor, nombre, detalle) ->
            Opcion(traducir(nombre), traducir(detalle), a?.voiceInputMode == valor, a != null, automatico) { acciones.ajustar(Ajuste.SETTING_VOICE_INPUT_MODE, valor) }
        }
    }
    if (automatico) Nota(tr("Lo que elijas aquí y en «Quién consulta a Gemini» se usará cuando apagues la elección automática."))

    Rotulo(tr("Quién consulta a Gemini"))
    Doble(tr("El reloj"), tr("El teléfono"), a?.let { if (it.usePhoneForGemini) 1 else 0 }, automatico) { acciones.ajustar(Ajuste.SETTING_USE_PHONE_FOR_GEMINI, it == 1) }
    Nota(tr("Desde el reloj suele ser más rápido."))

    Rotulo(tr("Cómo te responde"))
    Grupo {
        Interruptor(tr("Leer las respuestas"), null, a?.autoSpeak) { acciones.ajustar(Ajuste.SETTING_AUTO_SPEAK, it) }
        FilaSigue(Icono.ALTAVOZ, tr("Voz"), a?.let(::textoVoz), a != null) { alAbrir(Hoja.VOZ) }
        Corredera(tr("Velocidad"), a?.speechRate, .5f..2f, 5, ::textoVelocidad) { acciones.ajustar(Ajuste.SETTING_SPEECH_RATE, it.toDouble()) }
        // El reloj no baja del 10 %: con 0 parecería roto.
        Corredera(tr("Volumen de la voz"), a?.speechVolume, 0f..4f, 15, { textoVolumen(it.coerceAtLeast(.1f)) }) { acciones.ajustar(Ajuste.SETTING_SPEECH_VOLUME, it.coerceAtLeast(.1f).toDouble()) }
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
        Boton(if (e.tarea == Tarea.PROBAR) tr("Un momento…") else tr("Probar en el reloj"), acciones::probarVoz, Modifier.weight(1f).fillMaxHeight(), libre)
        Boton(if (e.tarea == Tarea.VOLUMEN) tr("Un momento…") else tr("Reloj al máximo"), acciones::volumenAlMaximo, Modifier.weight(1f).fillMaxHeight(), libre)
    }

    Rotulo(tr("Modelo y clave"))
    val consumo = Consumo(a?.usage.orEmpty())
    Grupo {
        FilaSigue(Icono.PRIVADO, tr("Modelo"), a?.let { if (it.manualModel.isBlank()) tr("Automático: ") + cadenaAutomatica() else tr("Solo {0}, aunque falle", nombreModelo(it.manualModel)) }, a != null) { alAbrir(Hoja.MODELO) }
        FilaSigue(Icono.LLAVE, tr("Clave de API"), traducir(textoClave(e.claveTelefono, a?.hasWatchApiKey))) { alAbrir(Hoja.CLAVE) }
        FilaSigue(Icono.REGISTRO, consumo.titulo, if (consumo.datos.isEmpty()) tr("El reloj aún no lo ha enviado") else tr("Estimado, sin descuentos")) { alAbrir(Hoja.CONSUMO) }
    }
}

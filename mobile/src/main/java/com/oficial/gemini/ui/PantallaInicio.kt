package com.oficial.gemini.ui

import android.Manifest
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.oficial.gemini.companion.Puente
import com.oficial.gemini.core.dibujo.Icono
import com.oficial.gemini.core.proxy.CompanionProtocol
import com.oficial.gemini.core.puente.Canal

private class Vista(val valor: Int, val icono: Icono, val nombre: String, val detalle: String)
private val vistas = listOf(
    Vista(0, Icono.VISTA, "A la vista", "La llamada ocupa la pantalla del teléfono."),
    Vista(Canal.FONDO.toInt(), Icono.FONDO, "Al fondo", "Se abre unos segundos y el teléfono vuelve a lo que tenías. Experimental."),
    Vista(Canal.OCULTA.toInt(), Icono.OCULTO, "Oculta", "La app no llega a verse. El teléfono debe estar desbloqueado. Experimental."))

@Composable
internal fun PantallaInicio(e: Estado, acciones: Acciones, alAbrir: (Hoja) -> Unit) = Column {
    val titular = titular(e)
    val comprobando = e.reloj == Reloj.COMPROBANDO; val sinReloj = !comprobando && e.reloj != Reloj.LISTO
    Encabezado(titular.titulo, titular.detalle, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        when (titular.remedio) {
            Remedio.ACTIVAR -> BotonLleno("Activar el puente", acciones::activarPuente, Modifier.padding(top = 14.dp), coral = true)
            Remedio.VINCULAR -> BotonLleno("Cómo vincularla", { alAbrir(Hoja.PUENTE) }, Modifier.padding(top = 14.dp), coral = true)
            Remedio.BUSCAR -> BotonLleno("Buscar otra vez", acciones::buscarOtraVez, Modifier.padding(top = 14.dp))
            Remedio.NINGUNO -> {}
        }
    }
    val apagado = e.puente == Puente.APAGADO || e.puente == Puente.OTRA_VERSION
    HiloDeEnlace(sinReloj, apagado, comprobando || e.puente == Puente.COMPROBANDO, listOf(
        if (comprobando) "Comprobando el reloj" else if (sinReloj) "Reloj sin enlace con el teléfono" else "Reloj enlazado con el teléfono",
        if (e.puente == Puente.COMPROBANDO) "comprobando el puente" else if (apagado) "puente con Gemini y Duet apagado" else "puente con Gemini y Duet activo"
    ).joinToString("; "), Modifier.align(Alignment.CenterHorizontally).padding(top = 16.dp))

    Rotulo("Durante una llamada, la app se queda")
    val valor = e.ajustes?.phoneView; val elegida = vistas.indexOfFirst { it.valor == valor }.takeIf { it >= 0 }
    Tarjetas(vistas.map { it.icono to it.nombre }, elegida, activa = valor != null) { acciones.ajustar(CompanionProtocol.SETTING_PHONE_VIEW, vistas[it].valor) }
    Nota(when {
        e.ajustes == null -> "Podrás elegirlo cuando el reloj conteste."
        valor == null -> "Actualiza la app del reloj para elegirlo."
        else -> elegida?.let { vistas[it].detalle + " " }.orEmpty() + "Siempre verás el punto del micrófono."
    })

    Rotulo("Asistentes")
    Grupo {
        FilaSigue(Icono.PUENTE, "Puente con el reloj", textoPuente(e)) { alAbrir(Hoja.PUENTE) }
        FilaDato("Gemini", if (e.gemini) "Instalada" else "No instalada", "Se abre en Tareas", Tinta.Menta)
        FilaDato("Duet", if (e.duet) "Instalada" else "No instalada", "Abre una conversación de voz", Tinta.Durazno)
    }

    Rotulo("Permisos")
    Grupo {
        if (e.microfono && e.contactos) Fila("Micrófono y contactos", "Permitidos", icono = Icono.LISTO)
        else {
            Permiso("Micrófono", "Falta: sirve para transcribir en este teléfono lo que dices al reloj", e.microfono) { acciones.pedirPermiso(Manifest.permission.RECORD_AUDIO) }
            Permiso("Contactos", "Falta: sirve para llamar o escribir a alguien por su nombre", e.contactos) { acciones.pedirPermiso(Manifest.permission.READ_CONTACTS) }
        }
    }
}

@Composable
private fun Permiso(nombre: String, falta: String, dado: Boolean, alPedir: () -> Unit) =
    if (dado) Fila(nombre, "Permitido", icono = Icono.LISTO) else FilaSigue(Icono.AVISO, nombre, falta, alTocar = alPedir)

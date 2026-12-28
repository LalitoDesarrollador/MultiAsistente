package com.oficial.gemini.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.oficial.gemini.core.dibujo.Icono

@Composable
internal fun PantallaCasa(acciones: Acciones, alAbrir: (Hoja) -> Unit) = Column {
    Encabezado("Casa y música", "Lo que puedes pedirle a Privado desde el reloj.")
    Ficha(Icono.CASA, "Google Home", "Apaga la luz de la sala", "Ver dispositivos", acciones::verDispositivos)
    HorizontalDivider(color = Tinta.Tono)
    Ficha(Icono.MUSICA, "Playlists de Poweramp", "Reproduce la playlist Favoritas", "Ver playlists") { alAbrir(Hoja.PLAYLISTS) }
    HorizontalDivider(color = Tinta.Tono)
    Ficha(Icono.APPS, "Aplicaciones del teléfono", "Abre YouTube Music en mi teléfono", "Ver aplicaciones") { alAbrir(Hoja.APPS) }
}

@Composable
private fun Ficha(icono: Icono, titulo: String, ejemplo: String, boton: String, alTocar: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 6.dp, top = 20.dp, bottom = 20.dp), Arrangement.spacedBy(18.dp)) {
        Dibujo(icono, 28.dp, Tinta.Neutro)
        Column {
            Text(titulo, Modifier.semantics { heading() }, style = Letra.Ficha)
            Text("«$ejemplo»", Modifier.padding(top = 3.dp, bottom = 12.dp), color = Tinta.Suave, style = Letra.Cuerpo)
            Boton(boton, alTocar)
        }
    }

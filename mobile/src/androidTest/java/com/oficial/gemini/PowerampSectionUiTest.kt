package com.oficial.gemini

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.oficial.gemini.media.PowerampCatalog
import com.oficial.gemini.ui.Acciones
import com.oficial.gemini.ui.Estado
import com.oficial.gemini.ui.Hoja
import com.oficial.gemini.ui.Hojas
import com.oficial.gemini.ui.Lista
import com.oficial.gemini.ui.TemaApp
import org.junit.Rule
import org.junit.Test

class PowerampSectionUiTest {
    @get:Rule val compose = createComposeRule()
    @Test fun catalogDisplaysRealPlaylistsAndFilters() {
        val reales = PowerampCatalog.load(InstrumentationRegistry.getInstrumentation().targetContext)
        var estado by mutableStateOf(Estado(playlists = Lista(cargando = true)))
        val acciones = object : Acciones { override fun cargarPlaylists() { estado = Estado(playlists = Lista(elementos = reales)) } }
        compose.setContent { TemaApp { Hojas(Hoja.PLAYLISTS, estado, acciones) {} } }
        compose.onNodeWithText("Buscar playlist").performTextInput("Favoritas")
        compose.onNodeWithText("143 canciones · id 31", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Listo").performClick()
    }
}

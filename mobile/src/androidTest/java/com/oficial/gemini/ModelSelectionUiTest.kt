package com.oficial.gemini

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.oficial.gemini.companion.RemoteWatchSettings
import com.oficial.gemini.core.proxy.CompanionProtocol
import com.oficial.gemini.ui.Acciones
import com.oficial.gemini.ui.Estado
import com.oficial.gemini.ui.Hoja
import com.oficial.gemini.ui.Hojas
import com.oficial.gemini.ui.TemaApp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ModelSelectionUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun userCanChooseManualFlashAndReturnToAutomatic() {
        var ajustes by mutableStateOf(RemoteWatchSettings())
        val enviados = mutableListOf<Pair<String, Any>>()
        val acciones = object : Acciones {
            override fun ajustar(clave: String, valor: Any) { enviados += clave to valor; ajustes = ajustes.copy(manualModel = valor as String) }
        }
        compose.setContent { TemaApp { Hojas(Hoja.MODELO, Estado(ajustes = ajustes), acciones) {} } }
        compose.onNodeWithText("Elegir uno").performClick()
        assertEquals("abrir la lista no cambia nada", 0, enviados.size)
        compose.onNodeWithText("Buscar modelo").performTextInput("3.8")
        compose.onNodeWithText("gemini-3.8-flash", substring = true).performClick()
        compose.onNodeWithText("gemini-3.8-flash", substring = true).assertIsSelected()
        compose.onNodeWithText("Automático").performClick()
        assertEquals(listOf<Pair<String, Any>>(CompanionProtocol.SETTING_MANUAL_MODEL to "gemini-3.8-flash", CompanionProtocol.SETTING_MANUAL_MODEL to ""), enviados)
    }
}

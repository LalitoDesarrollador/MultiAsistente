package com.oficial.gemini

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.assertIsDisplayed
import com.oficial.gemini.ui.*

class PhoneAppCatalogInstrumentedTest {
    @Test fun applyExplicitlyRequestedPreference() {
        val packageName = InstrumentationRegistry.getArguments().getString("preferredPackage") ?: return
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val app = PhoneAppCatalog.load(context).single { it.packageName == packageName }
        PhoneAppCatalog.prefer(context, app)
        assertEquals(packageName, PhoneAppCatalog.resolve(context, app.label).single().packageName)
    }
    @get:Rule val compose = createComposeRule()
    @Test fun catalogCanBeOpenedAndSearched() {
        val reales = PhoneAppCatalog.load(InstrumentationRegistry.getInstrumentation().targetContext)
        compose.setContent { TemaApp { Hojas(Hoja.APPS, Estado(apps = Lista(elementos = reales)), object : Acciones {}) {} } }
        compose.onNodeWithText("Buscar aplicación").performTextInput("youtube.music")
        compose.onNodeWithText("com.google.android.apps.youtube.music", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Listo").performClick()
    }
    @Test fun discoversInstalledMusicWithoutLaunchingIt() {
        val apps = PhoneAppCatalog.load(InstrumentationRegistry.getInstrumentation().targetContext)
        assertTrue(apps.isNotEmpty())
        assertEquals("com.google.android.apps.youtube.music",
            PhoneAppCatalog.matches("YouTube Music", apps).single().packageName)
        assertEquals("com.whatsapp", PhoneAppCatalog.matches("WhatsApp", apps).single().packageName)
        assertTrue("com.google.android.youtube" in PhoneAppCatalog.matches("YouTube", apps).map { it.packageName })
        assertEquals("com.google.android.youtube", PhoneAppCatalog.matches("com.google.android.youtube", apps).single().packageName)
        assertEquals("Disney+", PhoneAppCatalog.matches("Disney plus", apps).single().label)
    }
}

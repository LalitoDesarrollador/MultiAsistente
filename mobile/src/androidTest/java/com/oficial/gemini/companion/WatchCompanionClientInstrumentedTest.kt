package com.oficial.gemini.companion

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.oficial.gemini.core.proxy.CompanionProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** Necesita el reloj real, cerca y con la app nueva. Cambia dos ajustes, comprueba que lo demás sigue igual y los devuelve. */
@RunWith(AndroidJUnit4::class)
class WatchCompanionClientInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun soloCambiaLoTocadoYElRelojLoConfirma() = runBlocking(Dispatchers.Main) {
        val client = WatchCompanionClient(context)
        val enlace = EnlaceAjustes(context, client) {}
        suspend fun cambiar(vararg cambios: Pair<String, Any>) {
            cambios.forEach { (clave, valor) -> enlace.tocar(clave, valor) }
            val respuesta = enlace.confirmado(10_000)
            assertNotNull("el reloj no confirmó", respuesta); assertNull(respuesta!!.error)
        }
        enlace.escuchar()
        try {
            enlace.cargar()
            val original = enlace.ajustes.value.vistos!!
            val velocidad = if (original.speechRate < 2f) 2f else 1f
            try {
                cambiar(CompanionProtocol.SETTING_AUTO_SPEAK to !original.autoSpeak, CompanionProtocol.SETTING_SPEECH_RATE to velocidad.toDouble())
                assertEquals(original.copy(autoSpeak = !original.autoSpeak, speechRate = velocidad), RemoteWatchSettings.fromJson(client.loadSettings()))
            } finally {
                cambiar(CompanionProtocol.SETTING_AUTO_SPEAK to original.autoSpeak, CompanionProtocol.SETTING_SPEECH_RATE to original.speechRate.toDouble())
            }
            assertEquals(original, RemoteWatchSettings.fromJson(client.loadSettings()))
        } finally { enlace.callar() }

        val diagnostics = client.loadDiagnostics()
        assertNotNull(diagnostics.optString("model").takeIf(String::isNotBlank))
        assertNotNull(diagnostics.optJSONArray("events"))
    }
}

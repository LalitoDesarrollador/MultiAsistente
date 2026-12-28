package com.oficial.gemini.core.proxy

import com.oficial.gemini.core.proxy.CompanionProtocol.SETTING_AUTO_SPEAK
import com.oficial.gemini.core.proxy.CompanionProtocol.SETTING_SPEECH_RATE
import com.oficial.gemini.core.proxy.CompanionProtocol.SETTING_VOICE_NAME
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingSettingsTest {
    @Test fun soloViajaLoQueSeToco() {
        val p = PendingSettings().with(SETTING_AUTO_SPEAK, false, 1_000)
        val enviado = JSONObject(p.toJson()).getJSONObject(CompanionProtocol.FIELD_SETTINGS)
        assertEquals(setOf(SETTING_AUTO_SPEAK), enviado.keys().asSequence().toSet())
    }

    @Test fun seJuntanLosCambiosHastaQueElRelojConfirmaElUltimo() {
        val a = PendingSettings().with(SETTING_AUTO_SPEAK, false, 1_000)
        val b = a.with(SETTING_SPEECH_RATE, 1.5, 1_000)
        assertTrue("cada envío lleva otro número aunque sea en el mismo instante", b.id > a.id)
        assertEquals("confirmar el primero no da por guardado el segundo", b, b.confirmed(a.id))
        assertTrue(b.confirmed(b.id).isEmpty)
    }

    @Test fun elNumeroNoRetrocedeSiCambiaLaHora() {
        val a = PendingSettings().with(SETTING_AUTO_SPEAK, false, 9_000)
        assertTrue(a.confirmed(a.id).with(SETTING_AUTO_SPEAK, true, 10).id > a.id)
    }

    @Test fun seMuestranSobreLoUltimoConocidoSinTocarlo() {
        val conocido = JSONObject().put(SETTING_AUTO_SPEAK, true).put(SETTING_VOICE_NAME, "es-mx-1")
        val visto = PendingSettings().with(SETTING_AUTO_SPEAK, false, 1).over(conocido)
        assertFalse(visto.getBoolean(SETTING_AUTO_SPEAK)); assertEquals("es-mx-1", visto.getString(SETTING_VOICE_NAME))
        assertTrue(conocido.getBoolean(SETTING_AUTO_SPEAK))
    }

    @Test fun seRecuperaTrasCerrarLaApp() {
        val p = PendingSettings().with(SETTING_VOICE_NAME, "", 5).with(SETTING_SPEECH_RATE, 1.25, 6)
        val vuelto = PendingSettings.fromJson(p.toJson())
        assertEquals(p.id, vuelto.id); assertEquals(1.25, (vuelto.changes[SETTING_SPEECH_RATE] as Number).toDouble(), 0.0)
        assertTrue(PendingSettings.fromJson(null).isEmpty); assertTrue(PendingSettings.fromJson("{roto").isEmpty)
    }
}

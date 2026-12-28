package com.oficial.gemini.companion

import com.oficial.gemini.core.proxy.CompanionProtocol
import com.oficial.gemini.core.proxy.CompanionProtocol.SETTING_AUTO_SPEAK
import com.oficial.gemini.core.proxy.CompanionProtocol.SETTING_MANUAL_MODEL
import com.oficial.gemini.core.proxy.CompanionProtocol.SETTING_PHONE_VIEW
import com.oficial.gemini.core.proxy.CompanionProtocol.SETTING_SPEECH_RATE
import com.oficial.gemini.core.proxy.CompanionProtocol.SETTING_SPEECH_VOLUME
import com.oficial.gemini.core.proxy.CompanionProtocol.SETTING_VOICE_NAME
import com.oficial.gemini.core.proxy.PendingSettings
import com.oficial.gemini.core.puente.Canal
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AjustesRelojTest {
    private fun delReloj() = JSONObject().put(SETTING_AUTO_SPEAK, true).put(SETTING_VOICE_NAME, "es-mx-1").put(SETTING_SPEECH_RATE, 1.25)
        .put(SETTING_SPEECH_VOLUME, 2.0).put(SETTING_MANUAL_MODEL, "gemini-3.8-flash").put(SETTING_PHONE_VIEW, 0)
        .put(CompanionProtocol.SETTING_AVAILABLE_VOICES, JSONArray(listOf("es-mx-1", "es-mx-2")))
    private val cargado = AjustesReloj(delReloj())
    private fun enviado(a: AjustesReloj) = JSONObject(a.pendientes.toJson()).getJSONObject(CompanionProtocol.FIELD_SETTINGS)

    @Test fun sinHaberCargadoSoloViajaLaClaveTocada() {
        val datos = enviado(AjustesReloj().tocar(SETTING_AUTO_SPEAK, false, 10))
        assertEquals(setOf(SETTING_AUTO_SPEAK), datos.keys().asSequence().toSet())
        assertFalse(datos.getBoolean(SETTING_AUTO_SPEAK))
    }

    @Test fun losCambiosSeJuntanYSeVenSobreLoConocidoSinTocarLoDemas() {
        val a = cargado.tocar(SETTING_SPEECH_RATE, 0.75, 10).tocar(SETTING_PHONE_VIEW, Canal.FONDO.toInt(), 11).tocar(SETTING_SPEECH_RATE, 1.5, 12)
        assertEquals(setOf(SETTING_SPEECH_RATE, SETTING_PHONE_VIEW), enviado(a).keys().asSequence().toSet())
        val visto = a.vistos!!
        assertEquals(1.5f, visto.speechRate); assertEquals(Canal.FONDO.toInt(), visto.phoneView)
        assertEquals("es-mx-1", visto.voiceName); assertEquals(2f, visto.speechVolume); assertEquals("gemini-3.8-flash", visto.manualModel)
        assertEquals(listOf("es-mx-1", "es-mx-2"), visto.availableVoices)
    }

    @Test fun losPendientesVuelvenIgualesTrasCerrarLaApp() {
        val a = cargado.tocar(SETTING_VOICE_NAME, "", 10).tocar(SETTING_SPEECH_RATE, 1.5, 11).tocar(SETTING_PHONE_VIEW, Canal.OCULTA.toInt(), 12)
        val vuelto = AjustesReloj(JSONObject(a.conocidos.toString()), PendingSettings.fromJson(a.pendientes.toJson()))
        assertEquals(a.vistos, vuelto.vistos); assertNull("la voz vacía es la del sistema", vuelto.vistos!!.voiceName)
        assertTrue("la respuesta al envío de antes de cerrar todavía vale", vuelto.aplicado(a.pendientes.id, null).pendientes.isEmpty)
    }

    @Test fun laHoraDeUnReenvioNoCambiaLoQueLeeElReloj() {
        val p = cargado.tocar(SETTING_AUTO_SPEAK, false, 10).pendientes
        assertEquals(p, PendingSettings.fromJson(JSONObject(p.toJson()).put("reenviado", 99L).toString()))
    }

    @Test fun alConfirmarNoVuelveElValorAnterior() {
        val a = cargado.tocar(SETTING_AUTO_SPEAK, false, 10)
        val b = a.aplicado(a.pendientes.id, null)
        assertTrue(b.pendientes.isEmpty); assertFalse(b.vistos!!.autoSpeak); assertNull(b.error)
        assertTrue("el número no retrocede", b.tocar(SETTING_AUTO_SPEAK, true, 1).pendientes.id > a.pendientes.id)
    }

    @Test fun unaConfirmacionViejaNoDaPorGuardadoElUltimoCambio() {
        val primero = cargado.tocar(SETTING_AUTO_SPEAK, false, 10)
        val segundo = primero.tocar(SETTING_SPEECH_RATE, 2.0, 11)
        assertSame(segundo, segundo.aplicado(primero.pendientes.id, null))
        assertSame("sin nada pendiente, una respuesta guardada no cambia nada", cargado, cargado.aplicado(10, "fallo de ayer"))
    }

    @Test fun unErrorDescartaLosCambiosYUnErrorViejoNo() {
        val a = cargado.tocar(SETTING_MANUAL_MODEL, "gemini-malo", 10)
        val b = a.aplicado(a.pendientes.id, "El modelo no vale.")
        assertTrue(b.pendientes.isEmpty); assertEquals("El modelo no vale.", b.error); assertEquals("gemini-3.8-flash", b.vistos!!.manualModel)
        val c = b.tocar(SETTING_AUTO_SPEAK, false, 11)
        assertNull("un cambio nuevo empieza sin error", c.error)
        assertSame("el mismo error, leído otra vez al abrir, no borra el cambio nuevo", c, c.aplicado(a.pendientes.id, "El modelo no vale."))
    }

    @Test fun relojAntiguoNoEsLoMismoQueRelojNuncaVisto() {
        assertNull("no se enseñan valores de fábrica como si fueran los del reloj", AjustesReloj().vistos)
        assertFalse(AjustesReloj().antiguo)
        val viejo = AjustesReloj(delReloj().apply { remove(SETTING_PHONE_VIEW) })
        assertTrue(viejo.antiguo); assertNull(viejo.vistos!!.phoneView)
        val tocado = viejo.tocar(SETTING_PHONE_VIEW, 4, 10)
        assertTrue("un cambio pendiente no lo hace moderno", tocado.antiguo); assertNull(tocado.vistos!!.phoneView)
        assertFalse(cargado.antiguo); assertEquals(0, cargado.vistos!!.phoneView)
    }

    @Test fun unaCargaPedidaAntesDeConfirmarNoVale() {
        val alPedir = cargado.tocar(SETTING_AUTO_SPEAK, false, 10)
        val confirmado = alPedir.aplicado(alPedir.pendientes.id, null)
        assertNull("trae los ajustes de antes de aplicar el cambio", confirmado.cargado(delReloj(), alPedir))
        assertNotNull(confirmado.cargado(delReloj().put(SETTING_AUTO_SPEAK, false), confirmado))
    }

    @Test fun cargarNoPisaLoQueElUsuarioTocoMientrasTanto() {
        val tocado = AjustesReloj().tocar(SETTING_SPEECH_RATE, 0.5, 10)
        assertEquals(0.5f, tocado.cargado(delReloj(), AjustesReloj())!!.vistos!!.speechRate)
    }

    @Test fun alCambiarDeIdiomaSeOlvidanLasVocesDelAnterior() {
        val a = cargado.tocar(SETTING_VOICE_NAME, "es-mx-2", 10).tocar(CompanionProtocol.SETTING_LANGUAGE, "en", 11)
        assertEquals("la voz en español ya no viaja", setOf(CompanionProtocol.SETTING_LANGUAGE), enviado(a).keys().asSequence().toSet())
        assertNull(a.vistos!!.voiceName); assertTrue(a.vistos!!.availableVoices.isEmpty()); assertEquals("en", a.vistos!!.language)
        val igual = AjustesReloj(delReloj().put(CompanionProtocol.SETTING_LANGUAGE, "es")).tocar(CompanionProtocol.SETTING_LANGUAGE, "es", 12)
        assertEquals("elegir el mismo no cambia nada", "es-mx-1", igual.vistos!!.voiceName)
    }
}

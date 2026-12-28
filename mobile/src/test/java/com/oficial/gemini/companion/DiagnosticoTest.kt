package com.oficial.gemini.companion

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticoTest {
    private fun informe(vararg eventos: String) = JSONObject().put("model", "TicWatch").put("events", JSONArray(eventos.map { JSONObject().put("event", it) }))
    private fun exportar(informe: JSONObject) = buildDiagnosticExport("2.4.0", JSONArray().put(JSONObject().put("event", "phone_live_open")), informe, 0)

    @Test fun avisaSiTraeConversaciones() {
        val texto = exportar(informe("input_started", "conversation", "conversation"))
        assertTrue(texto, "SÍ INCLUYE CONVERSACIONES (2 entradas)" in texto.lines().last { it.isNotBlank() })
        assertFalse("Tampoco hay conversaciones" in texto)
    }

    @Test fun soloLoNiegaSiDeVerdadNoLasTrae() {
        val texto = exportar(informe("input_started"))
        assertTrue("Tampoco hay conversaciones." in texto); assertFalse("SÍ INCLUYE" in texto)
        assertTrue("phone_live_open" in texto); assertTrue("Versión de app: 2.4.0" in texto)
    }

    @Test fun siNoPuedeSaberloLoDice() {
        assertNull(conversaciones(JSONObject().put("model", "TicWatch")))
        assertTrue("No se pudo comprobar" in exportar(JSONObject().put("model", "TicWatch")))
        assertEquals(0, conversaciones(informe()))
    }
}

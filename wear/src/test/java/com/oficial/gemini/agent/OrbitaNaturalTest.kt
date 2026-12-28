package com.oficial.gemini.agent

import org.junit.Assert.*
import org.junit.Test

class OrbitaNaturalTest {
    private fun command(s: String) = requireNotNull(FastCommandRouter.route(s)) { s }
    @Test fun phoneAndNames() {
        val app = command("Oye Gemini, ¿puedes abrir YouTube Music en mi celular, por favor?")
        assertEquals("YouTube Music", app.arguments.getString("app_name"))
        assertEquals("phone", app.arguments.getString("device"))
        assertEquals("phone", command("En mi teléfono, abre Disney+").arguments.getString("device"))
        assertEquals("next", command("Salta esta canción").arguments.getString("action"))
        assertEquals("previous", command("Regresa a la pista anterior").arguments.getString("action"))
    }
    @Test fun time() {
        assertEquals(5400, command("Temporizador de una hora y media").arguments.getInt("seconds"))
        assertEquals(150, command("Pon un temporizador de dos minutos y treinta segundos").arguments.getInt("seconds"))
        val alarm = command("Despiértame a las siete y media de la noche").arguments
        assertEquals(19, alarm.getInt("hour"))
        assertEquals(30, alarm.getInt("minute"))
    }
    @Test fun ambiguous() {
        listOf("En el reloj abre Maps en mi teléfono", "Temporizador de -2 minutos",
            "Temporizador de 1.5 minutos", "Temporizador de 1 hora y 2 horas",
            "No pongas un temporizador de media hora").forEach { assertNull(it, FastCommandRouter.route(it)) }
    }
}

package com.oficial.gemini.agent

import org.junit.Assert.*
import org.junit.Test

class NaturalOfflineCommandsTest {
    @Test fun courtesyAndQuestionPunctuationDoNotNeedGemini() {
        assertEquals("get_current_datetime", FastCommandRouter.route("¿Qué hora es?")!!.toolName)
        assertEquals("WhatsApp", FastCommandRouter.route("Gemini, abre WhatsApp, por favor")!!.arguments.getString("app_name"))
        assertEquals("get_battery_level", FastCommandRouter.route("Por favor, dime el nivel de batería")!!.toolName)
    }
    @Test fun commonLocalPhrases() {
        assertEquals(120, FastCommandRouter.route("Activa una cuenta regresiva de dos minutos")!!.arguments.getInt("seconds"))
        assertEquals("play", FastCommandRouter.route("Reanuda la música")!!.arguments.getString("action"))
        assertEquals("show_alarms", FastCommandRouter.route("Muestra las alarmas")!!.toolName)
    }
    @Test fun preciseWatchVolumeIsNotOneStep() {
        val command = FastCommandRouter.route("Pon el volumen al 50% en mi reloj")!!
        assertEquals("set_volume", command.arguments.getString("action"))
        assertEquals(50, command.arguments.getInt("percent"))
        assertEquals("watch", command.arguments.getString("device"))
    }
    @Test fun conditionalOrCompoundRequestsMustNotExecuteImmediately() {
        listOf("Abre WhatsApp cuando llegue", "Llama a Ricardo si no contesto", "Por favor no abras WhatsApp")
            .forEach { assertNull(it, FastCommandRouter.route(it)) }
    }
}

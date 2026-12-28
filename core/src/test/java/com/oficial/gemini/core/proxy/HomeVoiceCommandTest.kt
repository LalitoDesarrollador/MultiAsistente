package com.oficial.gemini.core.proxy

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class HomeVoiceCommandTest {
    @Test fun explicitColorWordDoesNotFallThroughToGemini() {
        listOf("en", "en color", "a", "a color", "de color", "al color").forEach { connector ->
            listOf("blanco", "blanco cálido", "blanco frío", "rojo", "verde").forEach { shade ->
                val phrase = "pon la luz $connector $shade"
                assertEquals(phrase, HomeVoiceCommand("color", "luz", color = normalizeHomeText(shade)),
                    HomeVoiceRouter.parse(phrase))
            }
        }
    }
    @Test fun explicitColorWordDoesNotBypassSafetyChecks() {
        listOf("no pongas la luz en color blanco", "pon la luz en color blanco y apaga la tv",
            "pon la luz en color blanco cuando llegue", "pon la luz en color desconocido",
            "cómo pongo la luz en color blanco").forEach { assertNull(it, HomeVoiceRouter.parse(it)) }
    }
    @Test fun warmAndCoolWhitesStayOnLocalRoute() {
        listOf("blanco", "blanco cálido", "blanco neutro", "blanco frío").forEach {
            val command = HomeVoiceRouter.parse("pon la luz en $it")!!
            assertEquals("color", command.action)
            assertEquals("luz", command.target)
            assertEquals(normalizeHomeText(it), command.color)
            assertEquals(command, HomeVoiceCommand.fromJson(command.json()))
        }
    }
    @Test fun routesCommonSpanishRequests() {
        mapOf(
            "Enciende la TV" to HomeVoiceCommand("on", "tv"),
            "apaga el enchufe" to HomeVoiceCommand("off", "enchufe"),
            "Pon la luz en rojo" to HomeVoiceCommand("color", "luz", color = "rojo"),
            "Sube la luz al 90%" to HomeVoiceCommand("brightness", "luz", 90),
            "pon el brillo de la lámpara al 20 por ciento" to HomeVoiceCommand("brightness", "lampara", 20),
            "sube el volumen de la tele al 50%" to HomeVoiceCommand("volume", "tele", 50),
            "ajusta el volumen del tv a 0%" to HomeVoiceCommand("volume", "tv", 0)
        ).forEach { (text, expected) -> assertEquals(text, expected, HomeVoiceRouter.parse(text)) }
    }
    @Test fun doesNotExecuteQuestionsNegationsConditionsOrMultipleActions() {
        listOf("no enciendas la luz", "cómo enciendo la luz", "enciende la luz y la tv",
            "enciende la luz cuando llegue", "si estoy en casa prende la luz", "enciende la luz o la tele",
            "sube el volumen", "pon la luz al 101%", "pon la luz al -1%", "pon la luz en invisible")
            .forEach { assertNull(it, HomeVoiceRouter.parse(it)) }
    }
    @Test fun wireRoundTripPreservesCommand() {
        val command = HomeVoiceCommand("brightness", "Sala", 90)
        assertEquals(command, HomeVoiceCommand.fromJson(command.json()))
    }
    @Test fun validatesUntrustedArguments() {
        listOf("{action:'toggle',target:'tv'}", "{action:'on',target:''}",
            "{action:'volume',target:'tv',value:101}", "{action:'volume',target:'tv',value:0.5}",
            "{action:'volume',target:'tv',value:'50'}", "{action:'color',target:'luz',color:'invalid'}")
            .forEach { assertThrows(Exception::class.java) { HomeVoiceCommand.fromJson(JSONObject(it)) } }
    }
}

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
            "sube el volumen", "pon la luz al 101%", "pon la luz al -1%", "pon la luz en invisible",
            "apaga la tele en 10 minutos", "enciende la luz por una hora", "apaga la luz esta noche")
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

    @Test fun enInglesSaleLaMismaOrden() {
        mapOf("Turn on the TV" to HomeVoiceCommand("on", "tv"), "switch the plug off" to HomeVoiceCommand("off", "plug"), "turn off my bedroom lamp" to HomeVoiceCommand("off", "bedroom lamp"),
            "Turn the light red" to HomeVoiceCommand("color", "light", color = "rojo"), "set the kitchen light to warm white" to HomeVoiceCommand("color", "kitchen light", color = "blanco calido"),
            "make the light white" to HomeVoiceCommand("color", "light", color = "blanco"), "dim the light to 20 percent" to HomeVoiceCommand("brightness", "light", 20),
            "set the brightness of the lamp to 20%" to HomeVoiceCommand("brightness", "lamp", 20), "set the light brightness to 40%" to HomeVoiceCommand("brightness", "light", 40),
            "turn the volume on the TV to 0%" to HomeVoiceCommand("volume", "tv", 0), "set the TV's volume to 50%" to HomeVoiceCommand("volume", "tv", 50)
        ).forEach { (text, expected) -> assertEquals(text, expected, HomeVoiceRouter.parseEnglish(text)) }
        listOf("don't turn on the light", "turn on the light if it gets dark", "turn on the light and the tv", "how do I make the light white", "turn on the lights", "set the light to 101%", "set the light to 1.5%",
            "dim the light", "turn up the volume to 50%", "turn on bluetooth", "make the tv red", "turn off the light on my phone",
            "turn off the tv in 10 minutes", "turn on the light for five minutes", "turn off the light at 10").forEach { assertNull(it, HomeVoiceRouter.parseEnglish(it)) }
        assertEquals("el modelo puede decir el color en inglés", "azul", HomeVoiceCommand.fromJson(JSONObject("""{"action":"color","target":"light","color":"Blue"}""")).color)
        assertTrue(HomeVoiceRouter.colors.containsAll(HomeVoiceRouter.englishColors.values))
    }

    @Test fun loQuePideAlgoMasQueEncenderLoDecideElModelo() {
        listOf("Enciende la luz al 50 %", "enciende la luz al 50 por ciento", "Enciende la luz en rojo", "enciende la luz de color azul", "enciende la luz en mi reloj")
            .forEach { assertNull(it, HomeVoiceRouter.parse(it)) }
        listOf("Turn on the light to 50%", "Turn on Netflix on the TV", "turn on the light in red", "turn on the light in the kitchen").forEach { assertNull(it, HomeVoiceRouter.parseEnglish(it)) }
        assertEquals(HomeVoiceCommand("on", "luz de rosa"), HomeVoiceRouter.parse("enciende la luz de Rosa"))
        assertEquals(HomeVoiceCommand("on", "luz roja"), HomeVoiceRouter.parse("enciende la luz roja"))
    }
}

package com.oficial.gemini.agent

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class MediaRoutingTest {
    @Test fun recordedFailuresNowUsePhoneWithoutGemini() {
        for (text in listOf("Reproduce música en PowerAmp de mi teléfono.", "Ponle play a mi teléfono.")) {
            val command = FastCommandRouter.route(text)!!
            assertEquals("control_media", command.toolName)
            assertEquals("phone", command.arguments.getString("device"))
            assertEquals("play", command.arguments.getString("action"))
        }
    }
    @Test fun everyExistingMediaActionSupportsPhone() {
        for (text in listOf("pausa la música", "reanuda", "siguiente canción", "canción anterior", "sube el volumen", "baja el volumen", "pon el volumen al 40%", "detén la reproducción")) {
            assertEquals("phone", FastCommandRouter.route("$text en mi teléfono")!!.arguments.getString("device"))
        }
    }
    @Test fun playlistPreservesNamesAndNumbers() {
        val command = FastCommandRouter.route("Pon la playlist Salsa 2 en Poweramp en mi teléfono")!!
        assertEquals("poweramp_playlist", command.toolName)
        assertEquals("salsa 2", command.arguments.getString("playlist_name"))
        assertEquals("phone", command.arguments.getString("device"))
    }
    @Test fun phonePrepositionOverridesModel() {
        assertEquals("phone", constrainToolDestination("control_media", JSONObject().put("device", "watch"), "Ponle play a mi teléfono").arguments.getString("device"))
    }
    @Test fun explicitPowerampIsNeverLostByModelOrPoliteSuffix() {
        val command = constrainToolDestination("control_media", JSONObject().put("device", "watch"), "reanuda en Poweramp")
        assertEquals("phone", command.arguments.getString("device"))
        assertEquals("poweramp", command.arguments.getString("player"))
        assertEquals("favoritas", FastCommandRouter.route("Reproduce la playlist Favoritas, por favor.")!!.arguments.getString("playlist_name"))
    }
    @Test fun explicitWatchNeverBecomesPhone() {
        assertEquals("watch", FastCommandRouter.route("pausa en mi reloj")!!.arguments.getString("device"))
        assertEquals("watch", FastCommandRouter.route("reproduce la playlist favoritas en el reloj")!!.arguments.getString("device"))
    }
    @Test fun mediaDefaultsAreDefinedAndNegationNotExecuted() {
        assertEquals("phone", FastCommandRouter.route("ponle play")!!.arguments.getString("device"))
        assertEquals("watch", FastCommandRouter.route("sube el volumen")!!.arguments.getString("device"))
        assertNull(FastCommandRouter.route("no reproduzcas la playlist favoritas"))
    }
}

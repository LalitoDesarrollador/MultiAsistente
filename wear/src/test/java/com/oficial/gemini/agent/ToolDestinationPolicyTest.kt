package com.oficial.gemini.agent

import com.oficial.gemini.core.network.GeminiProtocol
import com.oficial.gemini.core.network.GeminiFunctionCall
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ToolDestinationPolicyTest {
    @Test fun clearCommandMatchesOnlyExplicitAssistantHistoryRequests() {
        assertEquals("clear_conversation", FastCommandRouter.route("Limpia el historial.")!!.toolName)
        assertEquals("clear_conversation", FastCommandRouter.route("Borra la conversación")!!.toolName)
        assertNull(FastCommandRouter.route("No borres la conversación"))
        assertNull(FastCommandRouter.route("Limpia el historial de Chrome"))
    }
    @Test fun closeAssistantIsExplicitAndLocal() {
        assertEquals("close_assistant", FastCommandRouter.route("Ciérrate.")!!.toolName)
        assertEquals("close_assistant", FastCommandRouter.route("Cierra el asistente")!!.toolName)
        assertNull(FastCommandRouter.route("No te cierres"))
        assertNull(FastCommandRouter.route("Ciérrate y abre WhatsApp"))
    }
    @Test fun homeMustOpenOnRequestedPhoneEvenIfModelPickedWatchOnlyTool() {
        val command = constrainToolDestination("open_google_home", JSONObject(), "Google Home en mi teléfono.")
        assertEquals("open_app", command.toolName)
        assertEquals("phone", command.arguments.getString("device"))
        assertEquals("Google Home", command.arguments.getString("app_name"))
    }
    @Test fun phoneVolumeCannotChangeWatchVolume() {
        val command = constrainToolDestination("control_media", JSONObject().put("device", "watch"), "Sube el volumen de mi teléfono al 50%.")
        assertEquals("phone", command.arguments.getString("device"))
    }
    @Test(expected = AgentException::class) fun homeScreenIsNotGoogleHomeApp() {
        constrainToolDestination("open_google_home", JSONObject(), "pantalla home en mi teléfono")
    }
    @Test fun fastRouteSupportsPolitePhoneSuffix() {
        assertEquals("phone", FastCommandRouter.route("Abre YouTube en mi móvil, por favor.")!!.arguments.getString("device"))
    }
    @Test fun latePhoneModifierStillCannotLaunchOnWatch() {
        val prompt = "Abre WhatsApp en mi teléfono ahora"
        val routed = FastCommandRouter.route(prompt)!!
        assertEquals("phone", constrainToolDestination(routed.toolName, routed.arguments, prompt).arguments.getString("device"))
    }
    @Test fun modelArgumentsAreNotMutated() {
        val original = JSONObject().put("device", "watch")
        constrainToolDestination("open_app", original, "abre una app en el celular")
        assertEquals("watch", original.getString("device"))
    }

    @Test fun aNameThatEndsInADeviceIsNotTheDestination() {
        for (frase in listOf("Llévame a la Torre del Reloj", "Llama a Ana al celular", "Abre la aplicación del teléfono")) assertNull(frase, FastCommandRouter.route(frase))
        for ((frase, clave, valor) in listOf(Triple("Llama a Ana desde mi teléfono", "target", "Ana"), Triple("Llévame a la farmacia en el teléfono", "destination", "la farmacia"))) {
            val orden = FastCommandRouter.route(frase)!!.arguments
            assertEquals(frase, valor, orden.getString(clave)); assertEquals(frase, "phone", orden.getString("device"))
        }
        assertEquals("phone", FastCommandRouter.route("Sube el volumen del teléfono")!!.arguments.getString("device"))
    }
    @Test fun whatAReminderSaysIsNotTheDestination() {
        fun destino(tool: String, frase: String) = constrainToolDestination(tool, JSONObject().put("device", "watch"), frase).arguments.getString("device")
        assertEquals("watch", destino("create_reminder", "Recuérdame cambiar la funda del teléfono a las 5"))
        assertEquals("watch", destino("create_reminder", "Recuérdame en mi reloj cargar la batería del teléfono"))
        assertEquals("watch", destino("dial_phone", "Llama al celular de Ana"))
        assertEquals("phone", destino("create_reminder", "Recuérdame en mi teléfono llamar al banco a las 9"))
    }
    @Test fun aSpokenTurnIsJudgedByItsTranscript() {
        val audio = GeminiProtocol.userAudioContent(ByteArray(4))
        val calls = listOf(GeminiFunctionCall(null, "control_media", JSONObject().put("device", "watch")),
            GeminiFunctionCall(null, VOICE_TRANSCRIPT_TOOL, JSONObject().put("transcript", " Sube el volumen de mi teléfono ")))
        val dicho = saidByUser(audio, spokenTranscript(calls))
        assertEquals("Sube el volumen de mi teléfono", dicho)
        assertEquals("phone", constrainToolDestination("control_media", calls[0].arguments, dicho).arguments.getString("device"))
        assertEquals("open_google_home", constrainToolDestination("open_google_home", JSONObject(), saidByUser(audio, "Abre Google Home")).toolName)
        assertNull("la instrucción de la app no es lo que dijo el usuario", saidByUser(audio, spokenTranscript(calls.take(1))))
        assertEquals("open_google_home", constrainToolDestination("open_google_home", JSONObject(), null).toolName)
        assertEquals("Hola", saidByUser(GeminiProtocol.userTextContent("Hola"), null))
    }
}

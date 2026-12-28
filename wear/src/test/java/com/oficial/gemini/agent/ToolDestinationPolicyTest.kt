package com.oficial.gemini.agent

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
}

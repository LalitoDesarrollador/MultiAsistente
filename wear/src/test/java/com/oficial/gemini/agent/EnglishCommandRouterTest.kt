package com.oficial.gemini.agent

import com.oficial.gemini.core.idioma.Idioma
import com.oficial.gemini.core.idioma.tr
import com.oficial.gemini.presentation.ChatMessage
import com.oficial.gemini.presentation.identityAnswer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class EnglishCommandRouterTest {
    @Before fun enIngles() = Idioma.poner(Idioma.EN)
    @After fun enEspanol() = Idioma.poner(Idioma.ES)

    private fun orden(frase: String) = requireNotNull(FastCommandRouter.route(frase)) { frase }
    private fun dato(frase: String, clave: String) = orden(frase).arguments.opt(clave)
    private fun nadie(vararg frases: String) = frases.forEach { f -> FastCommandRouter.route(f).let { assertNull("$f -> $it", it) } }

    @Test fun loNegadoCondicionadoOCompuestoLoDecideElModelo() = nadie(
        "Don't open WhatsApp", "Don’t turn up the volume", "Do not set a timer for 5 minutes", "Never call Ana", "Please don't open WhatsApp",
        "Open WhatsApp when I get home", "Call Richard if I don't answer", "Pause the music after this song", "Open WhatsApp and then Maps", "Open WhatsApp and Maps",
        "Set a timer for two minutes and tell me the date", "Set an alarm for 7 and open WhatsApp", "Close the assistant and open WhatsApp", "Don't close",
        "Explain how to turn up the volume", "How do I set an alarm for 7?", "Why is the sky blue?", "What do you think of WhatsApp?", "Tell me a joke",
        "Clear the Chrome history", "Don't clear the conversation", "How much battery does playing music use", "Don't play the playlist favorites")

    @Test fun loQueSeParecePeroNoEsUnaOrden() = nadie(
        "Call me a taxi", "Call it a day", "Call me later", "Call Ana on WhatsApp", "Call an Uber", "Start recording", "Start a workout", "Start over", "Start the pasta timer",
        "Text me that I need milk", "Turn up the volume 10%", "Turn off the light on my phone", "Turn off the lights", "Change my alarm to 8", "Watch a movie",
        "Play Thriller", "Play music on Spotify", "Play my playlist", "Open the timer for the pasta",
        "Open it", "Start it", "Launch that one", "Play the next song on the playlist", "Turn off the TV in 10 minutes", "Turn on the light for 5 minutes")

    @Test fun abreAppsEnElEquipoPedido() {
        for ((frase, app, equipo) in listOf(Triple("Open WhatsApp on my phone", "WhatsApp", "phone"), Triple("Hey Gemini, can you open YouTube Music on my cell phone, please?", "YouTube Music", "phone"),
            Triple("On my phone, open Disney+", "Disney+", "phone"), Triple("Gemini, open WhatsApp, please", "WhatsApp", "watch"), Triple("Launch the Camera app", "Camera", "watch"),
            Triple("Open Spotify on the watch", "Spotify", "watch"), Triple("Open T-Mobile", "T-Mobile", "watch"), Triple("Open the timer", "timer", "watch"))) {
            assertEquals(frase, "open_app", orden(frase).toolName); assertEquals(frase, app, dato(frase, "app_name")); assertEquals(frase, equipo, dato(frase, "device"))
        }
        nadie("On my watch open Maps on my phone")
    }

    @Test fun temporizadores() {
        for ((frase, segundos) in listOf("Set a timer for five minutes" to 300, "Set a 5 minute timer" to 300, "Set a five-minute timer" to 300, "Start a countdown of 2 minutes" to 120, "Timer for an hour and a half" to 5400,
            "Set a timer for one and a half hours" to 5400, "Set a timer for half an hour" to 1800, "Set a timer for 2 minutes and 30 seconds" to 150, "Set a timer for 1 hour 20 minutes" to 4800,
            "Set a timer for twenty five minutes" to 1500, "Give me a 90 second timer" to 90, "Set a timer for a quarter of an hour" to 900, "Timer 10 minutes" to 600)) {
            assertEquals(frase, "set_timer", orden(frase).toolName); assertEquals(frase, segundos, dato(frase, "seconds"))
        }
        nadie("Timer for -2 minutes", "Timer for 1.5 minutes", "Timer for 1 hour and 2 hours", "Set a timer for 2147483647 hours", "Set a timer", "Set a timer for a while", "Set a timer for 5")
    }

    @Test fun alarmas() {
        for ((frase, hora, minuto) in listOf(Triple("Set an alarm for 7", 7, 0), Triple("Set an alarm for 7:30 am", 7, 30), Triple("Wake me up at 7:30 a.m.", 7, 30), Triple("Set an alarm for 7pm", 19, 0),
            Triple("Set a 6:15 pm alarm", 18, 15), Triple("Wake me at seven thirty", 7, 30), Triple("Set an alarm for seven twenty five", 7, 25), Triple("Set an alarm for 6 o'clock in the evening", 18, 0),
            Triple("Set an alarm for half past seven at night", 19, 30), Triple("Set an alarm for a quarter to eight", 7, 45), Triple("Set an alarm for a quarter to one pm", 12, 45), Triple("Set an alarm for ten past six", 6, 10),
            Triple("Set an alarm for 12 am", 0, 0), Triple("Set an alarm for 12 pm", 12, 0), Triple("Set an alarm for 12 at night", 0, 0), Triple("Set an alarm for 1 at night", 1, 0),
            Triple("Set an alarm for noon", 12, 0), Triple("Set an alarm for midnight", 0, 0), Triple("Set an alarm for six oh five", 6, 5), Triple("Set an alarm for 21:30", 21, 30))) {
            assertEquals(frase, "set_alarm", orden(frase).toolName); assertEquals(frase, hora, dato(frase, "hour")); assertEquals(frase, minuto, dato(frase, "minute"))
        }
        nadie("Set an alarm for 7 on Monday", "Set an alarm for 7 pm tomorrow", "Set an alarm for 25:30", "Set an alarm for 7:75", "Set an alarm for 19 pm", "Set an alarm for 7 in three days", "Set an alarm")
        assertEquals("show_alarms", orden("Show my alarms").toolName); assertEquals("phone", dato("Show me the alarms on my phone", "device"))
    }

    @Test fun mensajesYLlamadas() {
        val mensaje = orden("Send a message to José saying Will you be here at eight? on my phone").arguments
        assertEquals("José", mensaje["target"]); assertEquals("Will you be here at eight?", mensaje["message"]); assertEquals("phone", mensaje["device"])
        assertEquals("I’m running late", dato("Text Ana Ruiz that I’m running late", "message"))
        val alTelefono = orden("Text Ana that I am on the phone")
        assertEquals("I am on the phone", alTelefono.arguments["message"]); assertEquals("watch", alTelefono.arguments["device"])
        assertEquals("watch", constrainToolDestination(alTelefono.toolName, alTelefono.arguments, "Text Ana that I am on the phone").arguments["device"])
        // Lo dictado no es el destino, aunque nombre un equipo.
        assertEquals("my phone battery is dead", dato("Text Ana that my phone battery is dead", "message")); assertEquals("watch", dato("Text Ana that my phone battery is dead", "device"))
        assertEquals("watch", constrainToolDestination("compose_message", JSONObject().put("device", "watch"), "Text Ana that my phone battery is dead").arguments["device"])
        nadie("Text Ana that I'm on my phone", "Text mom that I left the keys on my watch", "On my watch text Ana on my phone saying hi", "Call back", "Call for help", "Call off the meeting")
        for (frase in listOf("On my phone, text Ana that I'm home", "Text Ana on my phone saying I'm home", "Text Ana saying I'm home. On my phone")) {
            assertEquals(frase, "phone", dato(frase, "device")); assertEquals(frase, "Ana", dato(frase, "target")); assertEquals(frase, "I'm home", dato(frase, "message").toString().trimEnd('.'))
        }
        assertEquals("my mom", dato("Call my mom", "target")); assertEquals("Ana", dato("Call Ana back", "target")); assertEquals("phone", dato("Call Ana from my phone", "device"))
    }

    @Test fun musicaYVolumen() {
        for ((frase, accion) in listOf("Pause" to "pause", "Pause the music" to "pause", "Resume" to "play", "Play music" to "play", "Stop" to "stop", "Skip this song" to "next", "Next song" to "next",
            "Go back to the previous track" to "previous", "Turn up the volume" to "volume_up", "Turn the volume down" to "volume_down", "Lower the volume" to "volume_down")) {
            assertEquals(frase, "control_media", orden(frase).toolName); assertEquals(frase, accion, dato(frase, "action"))
            assertEquals(frase, if ("volume" in accion) "watch" else "phone", dato(frase, "device")); assertEquals(frase, "phone", dato("$frase on my phone", "device"))
        }
        val volumen = orden("Set the volume to 50% on my watch").arguments
        assertEquals("set_volume", volumen["action"]); assertEquals(50, volumen["percent"]); assertEquals("watch", volumen["device"])
        assertEquals("volume_up", dato("Turn up my phone's volume", "action")); assertEquals("phone", dato("Turn up my phone's volume", "device"))
        assertEquals(30, dato("Set my phone’s volume to 30 percent", "percent")); nadie("Set the volume to 130%", "Set the volume to -5%")
        assertEquals("poweramp", dato("Resume on Poweramp", "player")); assertEquals("phone", dato("Resume on Poweramp", "device"))
        val lista = orden("Play the playlist Salsa 2 in Poweramp on my phone").arguments
        assertEquals("salsa 2", lista["playlist_name"]); assertEquals("phone", lista["device"]); assertEquals("workout", dato("Play my workout playlist, please", "playlist_name"))
        assertEquals("list", dato("What playlists do I have?", "action"))
    }

    /** Los botones de música y la corona mandan sus frases por la misma puerta que la voz. */
    @Test fun losBotonesDelRelojSeEntienden() {
        val lugares = listOf(tr(" en mi reloj") to "watch", tr(" en mi teléfono") to "phone", tr(" en Poweramp") to "phone")
        for ((frase, accion) in listOf(tr("anterior") to "previous", tr("alterna la reproducción") to "play_pause", tr("siguiente") to "next", tr("sube el volumen") to "volume_up", tr("baja el volumen") to "volume_down"))
            for ((lugar, equipo) in lugares) { assertEquals(frase + lugar, accion, dato(frase + lugar, "action")); assertEquals(frase + lugar, equipo, dato(frase + lugar, "device")) }
    }

    @Test fun casaAjustesBateriaHoraYLugares() {
        for ((frase, json) in listOf("Turn on the TV" to """{"action":"on","target":"tv"}""", "Turn the kitchen light off" to """{"action":"off","target":"kitchen light"}""",
            "Make the light red" to """{"action":"color","target":"light","color":"rojo"}""", "Set the light to 90%" to """{"action":"brightness","target":"light","value":90}""",
            "Turn up the TV volume to 50%" to """{"action":"volume","target":"tv","value":50}""")) {
            assertEquals(frase, "control_home_device", orden(frase).toolName); val pedido = JSONObject(json)
            pedido.keys().forEach { assertEquals(frase, pedido[it], dato(frase, it)) }
        }
        assertEquals("bluetooth", dato("Open Bluetooth settings", "screen")); assertEquals("wifi", dato("Open the Wi-Fi settings", "screen")); assertEquals("phone", dato("Open my phone settings", "device"))
        for (frase in listOf("How much battery do I have?", "What's my battery level?", "Battery")) assertEquals(frase, "get_battery_level", orden(frase).toolName)
        assertEquals("phone", dato("What's my phone's battery level?", "device"))
        for (frase in listOf("What time is it?", "What's the date?", "What day is it today?", "Tell me the time")) assertEquals(frase, "get_current_datetime", orden(frase).toolName)
        assertEquals("Central Park", dato("Take me to Central Park", "destination")); assertEquals("coffee shops", dato("Find coffee shops on Google Maps", "query"))
        assertEquals("clear_conversation", orden("Clear the conversation").toolName); assertEquals("close_assistant", orden("Close the assistant").toolName)
    }

    @Test fun elDestinoDichoGanaAlDelModelo() {
        fun destino(herramienta: String, frase: String, modelo: String) = constrainToolDestination(herramienta, JSONObject().put("device", modelo), frase).arguments.getString("device")
        assertEquals("phone", destino("control_media", "Turn up the volume on my phone to 50%", "watch")); assertEquals("phone", destino("open_app", "Open WhatsApp on my phone right now", "watch"))
        assertEquals("phone", destino("control_media", "raise my phone's volume a bit", "watch")); assertEquals("phone", destino("control_media", "resume in Poweramp", "watch"))
        assertEquals("watch", destino("open_app", "I want to watch something, open YouTube", "watch")); assertEquals("watch", destino("search_places", "take me to the phone store", "watch"))
        assertThrows(AgentException::class.java) { destino("open_app", "Open Maps on my watch and on my phone", "watch") }
        assertThrows(AgentException::class.java) { destino("open_google_home", "home screen on my phone", "watch") }
        assertEquals("Google Home", constrainToolDestination("open_google_home", JSONObject(), "Google Home on my phone").arguments["app_name"])
    }

    @Test fun elModeloRecibeLasHerramientasQueHacenFalta() {
        for ((frase, herramienta) in listOf("Wake me up tomorrow at seven" to "set_alarm", "Tell José I'll be there in five minutes" to "compose_message", "Let Ana know I'm late" to "compose_message",
            "Remind me to buy milk on Monday" to "create_reminder", "Add a dentist appointment on Friday" to "create_calendar_event", "Turn the lights off" to "control_home_device", "Play Thriller" to "control_media",
            "Call Richard if I don't answer" to "dial_phone", "Find a pharmacy near me" to "search_places", "How do I get to Central Park" to "start_navigation", "Is my watch charged?" to "get_battery_level"))
            assertTrue(frase, herramienta in FastCommandRouter.relevantTools(frase))
        for (frase in listOf("Tell me a joke", "Why is the sky blue?", "Who wrote Don Quixote?")) assertEquals(frase, emptySet<String>(), FastCommandRouter.relevantTools(frase))
        assertTrue(FastCommandRouter.relevantTools("Set an alarm and a timer").containsAll(setOf("set_alarm", "set_timer")))
    }

    @Test fun lasRespuestasPropiasSalenEnIngles() {
        val bateria = orden("Battery")
        assertEquals("The battery is at 72 percent and charging.", FastCommandRouter.reply(bateria, JSONObject().put("status", "ok").put("battery_percent", 72).put("is_charging", true)))
        assertEquals("It’s 15:05. Today is Monday, 2026-12-28.", FastCommandRouter.reply(orden("What time is it"), JSONObject().put("time_24h", "15:05").put("day_of_week", "Monday").put("date", "2026-12-28")))
        assertEquals("The action couldn’t be completed.", FastCommandRouter.reply(bateria, JSONObject().put("status", "error")))
        val turno = TurnExecution(1_000L) { 0L }.apply { actionMessages += "Se subió el volumen multimedia del teléfono." }
        assertEquals("Phone media volume up. I couldn’t complete the rest of the request. I didn’t repeat the actions.", turno.partialReply())
    }

    @Test fun diceQuienContesta() {
        val antes = listOf(ChatMessage("Hi", false, "gemini-3.1-flash-lite", RequestSource.PHONE))
        for (frase in listOf("Who am I talking to?", "What model are you?", "Hey Gemini, which model are you using?")) assertTrue(frase, "Gemini Helium" in identityAnswer(frase, "gemini-helium", antes)!!)
        assertTrue("Gemini 3.1 Flash-Lite" in identityAnswer("Who answered me?", "gemini-helium", antes)!!)
        for (frase in listOf("What watch model do you recommend?", "Who am I?", "What model is the iPhone?")) assertNull(frase, identityAnswer(frase, "gemini-helium", antes))
    }

    @Test fun unNombreQueAcabaEnUnEquipoNoEsElDestino() {
        nadie("Take me to the Museum of the Watch", "Open the camera of my phone", "Call the owner of my phone")
        assertEquals("phone", dato("Call Ana from my phone", "device")); assertEquals("Ana", dato("Call Ana from my phone", "target"))
        fun destino(frase: String) = constrainToolDestination("create_reminder", JSONObject().put("device", "watch"), frase).arguments.getString("device")
        assertEquals("watch", destino("Remind me to fix the screen of my phone at 5")); assertEquals("watch", destino("Remind me on my watch to charge my phone's battery"))
        assertEquals("watch", destino("Remind me to talk to Ana on the phone")); assertEquals("phone", destino("Remind me on my phone to call the bank at 9"))
    }
}

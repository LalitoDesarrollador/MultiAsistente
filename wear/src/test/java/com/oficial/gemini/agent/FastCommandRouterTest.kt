package com.oficial.gemini.agent

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FastCommandRouterTest {
    @Test fun explicitColorPhraseUsesLocalHomeTool() {
        val command = FastCommandRouter.route("pon la luz en color blanco")!!
        assertEquals("control_home_device", command.toolName)
        assertEquals("color", command.arguments.getString("action"))
        assertEquals("blanco", command.arguments.getString("color"))
        assertEquals("luz", command.arguments.getString("target"))
    }
    @Test fun homeCommandsNeverOperateWatchMedia() {
        listOf("enciende la tv", "pon la luz en rojo", "sube la luz al 90%", "sube el volumen de la tele al 50%")
            .forEach { assertEquals(it, "control_home_device", FastCommandRouter.route(it)!!.toolName) }
        assertEquals("control_media", FastCommandRouter.route("sube el volumen")!!.toolName)
        assertTrue("control_home_device" in FastCommandRouter.relevantTools("pon la lámpara en verde"))
    }
    @Test fun ambiguousOrNegatedCommandsNeverExecuteLocally() {
        listOf("No pases a la siguiente canción", "No subas el volumen, sólo dime cómo se sube el volumen",
            "Cuánta batería consume escuchar música", "Abre WhatsApp y luego Maps", "Abre WhatsApp y Maps",
            "Pon un temporizador de dos minutos y dime la fecha", "Explícame cómo sube el volumen")
            .forEach { assertNull(it, FastCommandRouter.route(it)) }
    }

    @Test fun explicitPhoneTargetIsNeverSilentlyLost() {
        listOf("Pon un temporizador de dos minutos", "Pon una alarma a las 7",
            "Abre los ajustes de Bluetooth", "Cuánta batería tengo").forEach {
            val command = FastCommandRouter.route("$it en mi teléfono")!!
            assertEquals("phone", command.arguments.optString("device"))
            assertTrue(command.toolName in WATCH_ONLY_TOOLS)
        }
    }

    @Test fun synonymsAndCompoundRequestsOfferAllNeededTools() {
        mapOf("Despiértame mañana a las siete" to "set_alarm", "Reanuda la reproducción" to "control_media",
            "Activa una cuenta regresiva de dos minutos" to "set_timer",
            "Mándale a José que llego en cinco minutos" to "compose_message",
            "Recuérdame comprar leche el lunes" to "create_calendar_event").forEach { (prompt, tool) ->
            assertTrue(prompt, tool in FastCommandRouter.relevantTools(prompt))
        }
        val compound = FastCommandRouter.relevantTools("Pon una alarma y un temporizador")
        assertTrue(compound.containsAll(setOf("set_alarm", "set_timer")))
    }

    @Test fun durationCannotOverflowIntoAValidTimer() {
        assertNull(FastCommandRouter.route("Pon un temporizador de 2147483647 horas"))
    }
    @Test
    fun opensNamedAppOnRequestedDevice() {
        val command = FastCommandRouter.route("Abre WhatsApp en mi teléfono")!!
        assertEquals("open_app", command.toolName)
        assertEquals("WhatsApp", command.arguments.getString("app_name"))
        assertEquals("phone", command.arguments.getString("device"))
    }

    @Test
    fun createsTimerWithoutGemini() {
        val command = FastCommandRouter.route("Pon un temporizador de cinco minutos")!!
        assertEquals("set_timer", command.toolName)
        assertEquals(300, command.arguments.getInt("seconds"))
        for (frase in listOf("Inicia el temporizador de 5 minutos", "Pon el temporizador de cinco minutos", "Activa la cuenta regresiva de 5 minutos")) {
            val otro = FastCommandRouter.route(frase)!!
            assertEquals(frase, "set_timer", otro.toolName); assertEquals(frase, 300, otro.arguments.getInt("seconds"))
        }
        assertNull(FastCommandRouter.route("Inicia el temporizador de la pasta"))
        assertEquals("open_app", FastCommandRouter.route("Abre el temporizador")!!.toolName)
    }

    @Test
    fun understandsMorningAndAfternoonAlarm() {
        val morning = FastCommandRouter.route("Pon una alarma a las 7:30 de la mañana")!!
        val afternoon = FastCommandRouter.route("Crea una alarma para las 7 de la tarde")!!
        assertEquals(7, morning.arguments.getInt("hour"))
        assertEquals(30, morning.arguments.getInt("minute"))
        assertEquals(19, afternoon.arguments.getInt("hour"))
    }

    @Test
    fun preservesMessageTextAndContactAccents() {
        val command = FastCommandRouter.route(
            "Envía un mensaje a José que diga ¿Llegarás a las ocho? en mi teléfono"
        )!!
        assertEquals("compose_message", command.toolName)
        assertEquals("José", command.arguments.getString("target"))
        assertEquals("¿Llegarás a las ocho?", command.arguments.getString("message"))
        assertEquals("phone", command.arguments.getString("device"))
    }

    @Test
    fun whatIsDictatedIsNotTheDestination() {
        assertNull(FastCommandRouter.route("Manda un mensaje a Ana que diga estoy en el teléfono"))
        assertNull(FastCommandRouter.route("Abre eso"))
        val front = FastCommandRouter.route("En mi teléfono manda un mensaje a Ana que diga ya llegué")!!
        assertEquals("phone", front.arguments.getString("device")); assertEquals("ya llegué", front.arguments.getString("message"))
        val beside = FastCommandRouter.route("Manda un mensaje a Ana en mi teléfono que diga ya llegué")!!
        assertEquals("phone", beside.arguments.getString("device")); assertEquals("Ana", beside.arguments.getString("target"))
        val chosen = constrainToolDestination("compose_message", org.json.JSONObject().put("device", "watch"), "Mándale a Ana que borré las fotos del teléfono")
        assertEquals("watch", chosen.arguments.getString("device"))
    }

    @Test
    fun recognizesWhatWasSaidBeforeChangingLanguage() {
        assertEquals("control_media", FastCommandRouter.recognize("Pause the music")?.toolName)
        assertEquals("control_media", FastCommandRouter.recognize("Pausa la música")?.toolName)
    }

    @Test
    fun routesCommonMediaAndSettingsCommands() {
        assertEquals("pause", FastCommandRouter.route("Pausa la música")!!.arguments.getString("action"))
        assertEquals(
            "bluetooth",
            FastCommandRouter.route("Abre los ajustes de Bluetooth")!!.arguments.getString("screen")
        )
    }

    @Test
    fun normalConversationDoesNotTriggerLocalAction() {
        assertNull(FastCommandRouter.route("Explícame por qué el cielo es azul"))
        assertNull(FastCommandRouter.route("¿Qué opinas de WhatsApp?"))
    }

    @Test
    fun formatsStructuredLocalResults() {
        val command = FastCommandRouter.route("Cuánta batería tengo")!!
        val reply = FastCommandRouter.reply(
            command,
            JSONObject().put("status", "ok").put("battery_percent", 72).put("is_charging", true)
        )
        assertTrue(reply.contains("72"))
        assertTrue(reply.contains("cargando"))
    }

    @Test
    fun selectsNoToolsForOrdinaryChatAndFewForAmbiguousCommands() {
        assertTrue(FastCommandRouter.relevantTools("Cuéntame un chiste").isEmpty())
        assertEquals(
            setOf("get_current_datetime", "set_alarm", "show_alarms", "create_calendar_event"),
            FastCommandRouter.relevantTools("Despiértame con una alarma antes de salir")
        )
    }

    @Test
    fun alarmConsumesTheEntireTimeExpression() {
        assertEquals(30, FastCommandRouter.route("Pon una alarma a las 7 y media")!!.arguments.getInt("minute"))
        assertEquals(19, FastCommandRouter.route("Pon una alarma a las 7 y cuarto de la tarde")!!.arguments.getInt("hour"))
        assertEquals(15, FastCommandRouter.route("Pon una alarma a las 7 y cuarto")!!.arguments.getInt("minute"))
        assertEquals(0, FastCommandRouter.route("Pon una alarma a las 12 am")!!.arguments.getInt("hour"))
        for ((frase, hora) in listOf("las 12 de la noche" to 0, "las 12 y media de la noche" to 0, "la 1 de la noche" to 1, "las 11 de la noche" to 23,
            "las 8 de la noche" to 20, "las 12 pm" to 12, "las 12 de la tarde" to 12, "las 12 de la mañana" to 12, "las 7 de la mañana" to 7))
            assertEquals(frase, hora, FastCommandRouter.route("Pon una alarma a $frase")!!.arguments.getInt("hour"))
        listOf("7 dentro de tres dias", "7 el lunes", "7 y 20", "7 y luego abre WhatsApp", "25:30", "7:75", "19 pm")
            .forEach { time -> assertNull(time, FastCommandRouter.route("Pon una alarma a las $time")) }
    }

    @Test
    fun followUpRetainsToolsFromTheLastTurnButNotOlderTopics() {
        val history = listOf(
            com.oficial.gemini.core.network.GeminiProtocol.userTextContent("Envía un mensaje a José"),
            com.oficial.gemini.core.network.GeminiProtocol.modelTextContent("Abierto"),
            com.oficial.gemini.core.network.GeminiProtocol.userTextContent("Pon una alarma a las 7"),
            com.oficial.gemini.core.network.GeminiProtocol.modelTextContent("Creada")
        )
        val tools = FastCommandRouter.relevantTools("mejor ponla a las ocho", history)
        assertTrue("set_alarm" in tools)
        assertTrue("show_alarms" in tools)
        assertTrue("compose_message" !in tools)
    }
}

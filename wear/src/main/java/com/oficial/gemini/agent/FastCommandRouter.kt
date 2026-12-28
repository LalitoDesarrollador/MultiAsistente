package com.oficial.gemini.agent

import com.oficial.gemini.core.idioma.Idioma
import com.oficial.gemini.core.idioma.tr
import com.oficial.gemini.core.idioma.traducir
import java.text.Normalizer
import java.util.Locale
import org.json.JSONObject

data class FastCommand(
    val toolName: String,
    val arguments: JSONObject = JSONObject(),
    val replyMode: ReplyMode = ReplyMode.TOOL_MESSAGE
)

enum class ReplyMode { TOOL_MESSAGE, BATTERY, DATE_TIME }

object FastCommandRouter {
    fun route(prompt: String): FastCommand? {
        return if (Idioma.ingles) EnglishCommandRouter.route(prompt) else routeSpanish(prompt)
    }

    /** Qué orden fue algo que ya se dijo, quizá antes de cambiar de idioma. Solo para dibujarla: lo que se ejecuta pasa por [route]. */
    fun recognize(prompt: String): FastCommand? = route(prompt) ?: if (Idioma.ingles) routeSpanish(prompt) else EnglishCommandRouter.route(prompt)

    private fun routeSpanish(prompt: String): FastCommand? {
        val clean = prompt.trim().trimStart('¿', '¡').trimEnd('.', '!', '?')
            .replace(Regex("^(?:oye[, ]+)?(?:gemini|[óo]rbita)[, ]+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^por favor[, ]+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("[, ]+por favor$", RegexOption.IGNORE_CASE), "")
            .trimStart('¿', '¡')
        val front = Regex("^en (?:mi |el )?(tel[eé]fono|celular|m[oó]vil|reloj)[, ]+(.+)$", RegexOption.IGNORE_CASE).matchEntire(clean)
        val request = front?.groupValues?.get(2) ?: clean
        if (front != null && stripDeviceSuffix(request).first != request) return null
        val spoken = request.replace(
            Regex("^(?:me )?(?:puedes|podr[ií]as) (?=abrir |poner |iniciar |pausar |reanudar |subir |bajar |mostrar |reproducir )", RegexOption.IGNORE_CASE), ""
        )
        val trimmed = spoken + (front?.let { " en mi " + it.groupValues[1] } ?: "")
        if (trimmed.isBlank()) return null
        if (normalize(trimmed) in setOf("limpia el historial", "borra el historial", "limpia la conversacion", "borra la conversacion"))
            return FastCommand("clear_conversation")
        if (normalize(trimmed) in setOf("cierrate", "cierra el asistente", "cierra multi asistente", "cierra multi asistente del reloj", "cierra gemini assistant", "cierra gemini assistant del reloj"))
            return FastCommand("close_assistant")
        com.oficial.gemini.core.proxy.HomeVoiceRouter.parse(trimmed)?.let {
            return FastCommand("control_home_device", it.json())
        }
        val (withoutDevice, device) = stripDeviceSuffix(trimmed, "en|desde|de|del|a|al")
        // «La Torre del Reloj» o «Ana al celular»: donde hay un nombre libre, solo «en» y «desde» dicen con seguridad el equipo.
        val partOfName = withoutDevice != trimmed && !PLACED.containsMatchIn(trimmed)
        val normalized = normalize(withoutDevice)
            .replace(Regex("^poner "), "pon ").replace(Regex("^iniciar "), "inicia ")
            .replace(Regex("^mostrar "), "muestra ").replace(Regex("^pausar "), "pausa ")
            .replace(Regex("^reanudar "), "reanuda ").replace(Regex("^reproducir "), "reproduce ")
            .replace(Regex("^subir "), "sube ").replace(Regex("^bajar "), "baja ")
        if (Regex("[-−] *[0-9]|[0-9][.,][0-9]").containsMatchIn(withoutDevice) &&
            Regex("temporizador|timer|alarma|despiertame|volumen|cuenta regresiva").containsMatchIn(normalized)) return null

        // Ambiguous/compound requests belong to the model, not a greedy local match.
        if (Regex("\\b(no|nunca|tampoco|si|cuando|luego|despues)\\b").containsMatchIn(normalized) ||
            Regex("\\by\\s+(?:abre|pon|crea|dime|llama|manda|inicia|baja|sube|pausa)\\b")
                .containsMatchIn(normalized)) return null

        MESSAGE.matchEntire(spoken)?.let { return routeMessage(it, front?.let { stripDeviceSuffix(trimmed).second }) }
        if (!partOfName) routeCall(withoutDevice, device)?.let { return it }
        routeTimer(normalized)?.let { return it.copy(arguments = it.arguments.put("device", device)) }
        routeAlarm(normalized)?.let { return it.copy(arguments = it.arguments.put("device", device)) }

        if (
            normalized in setOf(
                "muestra mis alarmas",
                "muestrame mis alarmas",
                "abre mis alarmas",
                "ver alarmas", "muestra las alarmas", "abre las alarmas"
            )
        ) {
            return FastCommand("show_alarms", JSONObject().put("device", device))
        }

        routePlaylist(normalized)?.let {
            return it.copy(arguments = it.arguments.put("device", if (Regex("\\b(?:en|de|del|a|al) (?:mi |el )?reloj\\b").containsMatchIn(normalize(trimmed))) "watch" else "phone"))
        }
        val poweramp = Regex("\\bpower\\s*amp\\b").containsMatchIn(normalized)
        val mediaPrompt = normalized.replace(Regex("\\s+(?:en|con|de) power\\s*amp$"), "")
        routeMedia(mediaPrompt)?.let {
            val explicit = Regex("\\b(telefono|celular|movil|reloj)\\b").containsMatchIn(normalize(trimmed))
            val target = if (explicit) device else if (poweramp || it.arguments.optString("action") !in setOf("volume_up", "volume_down", "set_volume")) "phone" else "watch"
            if (poweramp) it.arguments.put("player", "poweramp")
            return it.copy(arguments = it.arguments.put("device", target))
        }
        routeSettings(normalized)?.let { return it.copy(arguments = it.arguments.put("device", device)) }

        if (
            normalized in setOf("nivel de bateria", "dime el nivel de bateria", "cuanta bateria tengo",
                "cuanta bateria queda", "cuanta bateria me queda", "que bateria me queda", "porcentaje de bateria", "dime el porcentaje de bateria")
        ) {
            return FastCommand("get_battery_level", JSONObject().put("device", device), ReplyMode.BATTERY)
        }
        if (
            normalized in setOf(
                "que hora es",
                "dime la hora",
                "que fecha es",
                "que dia es",
                "dime la fecha"
            )
        ) {
            return FastCommand("get_current_datetime", replyMode = ReplyMode.DATE_TIME)
        }

        if (partOfName) return null
        routeNavigation(withoutDevice, device)?.let { return it }
        routePlaceSearch(withoutDevice, device)?.let { return it }
        routeOpenApp(withoutDevice, device)?.let { return it }
        return null
    }

    fun relevantTools(prompt: String, history: List<JSONObject> = emptyList()): Set<String> {
        val current = relevantToolsForText(prompt)
        if (history.isEmpty()) return current
        // Keep tools from the most recent user turn available for elliptical follow-ups.
        val start = history.indexOfLast { content ->
            content.optString("role") == "user" &&
                content.optJSONArray("parts")?.optJSONObject(0)?.has("text") == true
        }
        if (start < 0) return current
        return current + buildSet {
            history.drop(start).forEach { content ->
                val parts = content.optJSONArray("parts") ?: return@forEach
                for (index in 0 until parts.length()) {
                    val part = parts.optJSONObject(index) ?: continue
                    if (content.optString("role") == "user" && part.has("text")) {
                        addAll(relevantToolsForText(part.optString("text")))
                    }
                    part.optJSONObject("functionCall")?.optString("name")
                        ?.takeIf { it != "record_voice_transcript" && it.isNotBlank() }
                        ?.let(::add)
                }
            }
        }
    }

    private fun relevantToolsForText(prompt: String): Set<String> {
        if (Idioma.ingles) return EnglishCommandRouter.relevantTools(prompt)
        val normalized = normalize(prompt)
        return buildSet {
            if ("cierra" in normalized) add("close_assistant")
            if (Regex("\\b(limpia|borra)\\b").containsMatchIn(normalized) &&
                Regex("\\b(historial|conversacion)\\b").containsMatchIn(normalized)) add("clear_conversation")
            if (listOf("alarma", "despierta", "despertar").any(normalized::contains))
                addAll(setOf("get_current_datetime", "set_alarm", "show_alarms", "create_calendar_event"))
            if (listOf("temporizador", "timer", "cuenta regresiva").any(normalized::contains)) add("set_timer")
            if ("recordatorio" in normalized || "recuerdame" in normalized) {
                addAll(setOf("get_current_datetime", "create_reminder", "create_calendar_event"))
            }
            if ("calendario" in normalized || "evento" in normalized || "cita" in normalized) {
                addAll(setOf("get_current_datetime", "create_calendar_event"))
            }
            if ("llama" in normalized || "marca" in normalized) add("dial_phone")
            if (listOf("mensaje", "escribele", "mandale", "enviale").any(normalized::contains)) add("compose_message")
            if (
                listOf("musica", "cancion", "pausa", "volumen", "siguiente", "anterior", "reanuda", "reproduccion", "reproduce", "play", "poweramp")
                    .any(normalized::contains)
            ) add("control_media")
            if (Regex("\\b(playlist|playlists|lista|listas|reproduce|poweramp)\\b").containsMatchIn(normalized)) add("poweramp_playlist")
            if ("abre" in normalized || "aplicacion" in normalized || " app " in " $normalized ") {
                add("open_app")
            }
            if ("ajustes" in normalized || "configuracion" in normalized) add("open_system_settings")
            if ("bateria" in normalized) add("get_battery_level")
            if ("hora" in normalized || "fecha" in normalized || "dia" in normalized) {
                add("get_current_datetime")
            }
            if ("navega" in normalized || "llevame" in normalized || "ruta" in normalized) {
                add("start_navigation")
            }
            if ("cerca" in normalized || "maps" in normalized || "mapas" in normalized) {
                add("search_places")
            }
            if ("google home" in normalized) add("open_google_home")
            if (Regex("\\b(luz|foco|lampara|enchufe|contacto|tele|tv|television|enciende|prende|apaga)\\b")
                    .containsMatchIn(normalized)) add("control_home_device")
        }
    }

    /** En el idioma elegido: es lo que se enseña, se lee en voz alta y se guarda en la conversación. */
    fun reply(command: FastCommand, result: JSONObject): String {
        val message = traducir(result.optString("message").trim())
        if (result.optString("status") == "error") {
            return message.ifBlank { tr("No se pudo completar la acción.") }
        }
        if (message.isNotBlank()) return message
        return when (command.replyMode) {
            ReplyMode.BATTERY -> {
                val percent = result.optInt("battery_percent", -1)
                val charging = result.optBoolean("is_charging")
                if (percent < 0) tr("No pude leer la batería.")
                else if (charging) tr("La batería está al {0} por ciento y está cargando.", percent)
                else tr("La batería está al {0} por ciento.", percent)
            }
            ReplyMode.DATE_TIME -> {
                val date = result.optString("date")
                val time = result.optString("time_24h")
                val day = result.optString("day_of_week")
                tr("Son las {0}. Hoy es {1}, {2}.", time, day, date)
            }
            ReplyMode.TOOL_MESSAGE -> tr("Acción completada.")
        }
    }

    private val MESSAGE = Regex(
        "^(?:env[ií]a|manda|escribe(?:le)?)\\s+(?:un\\s+)?mensaje\\s+(?:a\\s+)?" +
            "(.+?)\\s+(?:que\\s+diga|diciendo|con\\s+el\\s+texto)\\s+(.+)$",
        RegexOption.IGNORE_CASE
    )

    private fun routeMessage(match: MatchResult, front: String?): FastCommand? {
        val said = match.groupValues[1].trim(); val dictated = match.groupValues[2].trim()
        val (target, beside) = stripDeviceSuffix(said)
        val (body, last) = stripDeviceSuffix(dictated)
        // «…que diga estoy en el teléfono» es lo que se quiere decir. Al final solo es el destino si el texto ya había terminado.
        if (body != dictated && !endsSentence(body)) return null
        val devices = setOfNotNull(front, beside.takeIf { target != said }, last.takeIf { body != dictated })
        if (devices.size > 1) return null
        return FastCommand("compose_message", JSONObject().put("target", target).put("message", body.trimEnd(',', ';', ' ')).put("device", devices.singleOrNull() ?: "watch"))
    }

    internal fun endsSentence(text: String) = text.trimEnd().lastOrNull()?.let { it in ".?!…,;" } == true

    private fun routeCall(prompt: String, device: String): FastCommand? {
        val match = Regex(
            "^(?:llama|llamar|marca|marcar)\\s+(?:a\\s+)?(.+)$",
            RegexOption.IGNORE_CASE
        ).matchEntire(prompt) ?: return null
        return FastCommand(
            "dial_phone",
            JSONObject().put("target", match.groupValues[1].trim()).put("device", device)
        )
    }

    private fun routeTimer(prompt: String): FastCommand? {
        val match = Regex(
            "^(?:(?:pon|inicia|crea|configura|activa)(?:me)?\\s+(?:(?:un|una|el|la)\\s+)?)?(?:temporizador|timer|cuenta regresiva)" +
                "(?:\\s+de|\\s+por)?\\s+(.+)$"
        ).matchEntire(prompt) ?: return null
        val seconds = parseDurationSeconds(match.groupValues[1]) ?: return null
        return FastCommand("set_timer", JSONObject().put("seconds", seconds))
    }

    private fun routeAlarm(prompt: String): FastCommand? {
        val match = Regex(
            "^(?:(?:pon|crea|configura|establece)(?:me)?\\s+(?:una\\s+)?alarma|despiertame)" +
                "(?:\\s+para)?(?:\\s+a)?\\s+las?\\s+(.+)$"
        ).matchEntire(prompt) ?: return null
        val (hour, minute) = parseClock(match.groupValues[1]) ?: return null
        return FastCommand(
            "set_alarm",
            JSONObject().put("hour", hour).put("minute", minute)
        )
    }

    private fun routeMedia(prompt: String): FastCommand? {
        Regex("^(?:pon|ajusta|establece|sube|baja) el volumen (?:al|a) (\\d{1,3})\\s*(?:%|por ciento)$")
            .matchEntire(prompt)?.let { match ->
                val percent = match.groupValues[1].toInt().takeIf { it in 0..100 } ?: return null
                return FastCommand("control_media", JSONObject().put("action", "set_volume").put("percent", percent))
            }
        val action = when {
            prompt in setOf("pausa", "pausa la musica", "deten la musica", "pon pausa", "ponle pausa", "pausa la reproduccion") -> "pause"
            prompt in setOf("reproduce", "reanuda", "continua la musica", "reanuda la musica", "reanuda la reproduccion", "reproduce musica", "reproduce la musica", "pon musica", "ponle play", "dale play", "pon play") -> "play"
            prompt in setOf("deten la reproduccion", "para la reproduccion", "stop") -> "stop"
            prompt in setOf("alterna la reproduccion", "alterna play y pausa") -> "play_pause"
            prompt in setOf("salta esta cancion", "salta la cancion", "siguiente pista", "siguiente cancion", "siguiente", "pasa a la siguiente cancion") -> "next"
            prompt in setOf("regresa a la pista anterior", "pista anterior", "cancion anterior", "anterior", "vuelve a la cancion anterior") -> "previous"
            prompt in setOf("sube el volumen", "aumenta el volumen") -> "volume_up"
            prompt in setOf("baja el volumen", "reduce el volumen") -> "volume_down"
            else -> return null
        }
        return FastCommand("control_media", JSONObject().put("action", action))
    }

    private fun routePlaylist(prompt: String): FastCommand? {
        val clean = prompt.replace(Regex("\\s+(?:en|con|de) power\\s*amp$"), "")
        if (clean in setOf("lista mis playlists", "muestra mis playlists", "que playlists tengo", "muestra mis listas de reproduccion"))
            return FastCommand("poweramp_playlist", JSONObject().put("action", "list"))
        val match = Regex("^(?:reproduce|pon|ponme|escucha) (?:la |mi )?(?:playlist|lista de reproduccion|lista) (.+)$")
            .matchEntire(clean) ?: return null
        return FastCommand("poweramp_playlist", JSONObject().put("action", "play").put("playlist_name", match.groupValues[1]))
    }

    private fun routeSettings(prompt: String): FastCommand? {
        val match = Regex(
            "^(?:abre|muestra)\\s+(?:los\\s+)?(?:ajustes|configuracion)(?:\\s+de)?" +
                "(?:\\s+(wifi|wi fi|bluetooth|sonido|bateria))?$"
        ).matchEntire(prompt) ?: return null
        val screen = when (match.groupValues[1]) {
            "wifi", "wi fi" -> "wifi"
            "bluetooth" -> "bluetooth"
            "sonido" -> "sound"
            "bateria" -> "battery"
            else -> "general"
        }
        return FastCommand("open_system_settings", JSONObject().put("screen", screen))
    }

    private fun routeNavigation(prompt: String, device: String): FastCommand? {
        val match = Regex(
            "^(?:navega|ll[eé]vame|inicia\\s+la\\s+navegaci[oó]n)\\s+(?:a|hacia)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ).matchEntire(prompt) ?: return null
        return FastCommand(
            "start_navigation",
            JSONObject()
                .put("destination", match.groupValues[1].trim())
                .put("mode", "walking")
                .put("device", device)
        )
    }

    private fun routePlaceSearch(prompt: String, device: String): FastCommand? {
        val match = Regex(
            "^(?:busca|buscar|muestra)\\s+(.+?)\\s+(?:en\\s+)?(?:maps|mapas)$",
            RegexOption.IGNORE_CASE
        ).matchEntire(prompt) ?: return null
        return FastCommand(
            "search_places",
            JSONObject().put("query", match.groupValues[1].trim()).put("device", device)
        )
    }

    private fun routeOpenApp(prompt: String, device: String): FastCommand? {
        val match = Regex(
            "^(?:abre|abrir|inicia|lanza|ejecuta)\\s+" +
                "(?:(?:la\\s+)?(?:app|aplicaci[oó]n)\\s+(?:de\\s+)?)?(.+)$",
            RegexOption.IGNORE_CASE
        ).matchEntire(prompt) ?: return null
        val appName = match.groupValues[1].trim().replace(Regex("[, ]+por favor$", RegexOption.IGNORE_CASE), "")
        val normalizedName = normalize(appName)
        if (appName.isBlank() || Regex("\\b(y|e)\\b|^(?:eso|esa|ese|esto|esta|este|lo|la|el|una|uno|algo|alguna|otra|otro)$").containsMatchIn(normalizedName)) return null
        // «Inicia el temporizador de…» con una duración que no se entendió no es una app: lo resuelve el modelo.
        if (Regex("\\b(?:temporizador|timer|cuenta regresiva|alarma)\\b.*\\b(?:de|para|por|a las?)\\b").containsMatchIn(normalizedName)) return null
        return FastCommand(
            "open_app",
            JSONObject().put("app_name", appName).put("device", device)
        )
    }

    private val PLACED = Regex("\\s(?:en|desde)\\s+(?:mi\\s+|el\\s+)?(?:tel[eé]fono|celular|m[oó]vil|reloj)(?:[, ]+por favor)?$", RegexOption.IGNORE_CASE)

    private fun stripDeviceSuffix(prompt: String, prepositions: String = "en|de|del|a|al"): Pair<String, String> {
        val match = Regex(
            "^(.*?)\\s+(?:$prepositions)\\s+(?:mi\\s+|el\\s+)?(tel[eé]fono|celular|m[oó]vil|reloj)(?:[, ]+por favor)?$",
            RegexOption.IGNORE_CASE
        ).matchEntire(prompt) ?: return prompt to "watch"
        val device = if (normalize(match.groupValues[2]) == "reloj") "watch" else "phone"
        return match.groupValues[1].trim() to device
    }

    private fun parseClock(raw: String): Pair<Int, Int>? {
        val normalized = normalize(raw)
            .replace(Regex("^[a-z]+")) { NUMBER_WORDS[it.value]?.toString() ?: it.value }
        val match = Regex(
            "^(\\d{1,2})(?:(?::|\\s+)(\\d{2})|\\s+y\\s+(media|cuarto))?" +
                "(?:\\s+(am|pm|de la manana|de la tarde|de la noche))?$"
        )
            .matchEntire(normalized) ?: return null
        var hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: when (match.groupValues[3]) {
            "media" -> 30
            "cuarto" -> 15
            else -> 0
        }
        val suffix = match.groupValues[4]
        if (suffix.isNotEmpty() && hour !in 1..12) return null
        if (("pm" in suffix || "tarde" in suffix) && hour in 1..11) hour += 12
        // Las 12 de la noche son las 0:00, las 12 de la mañana son mediodía, y «la 1 de la noche» ya es de madrugada.
        if ("noche" in suffix && hour in 5..11) hour += 12
        if (("am" in suffix || "noche" in suffix) && hour == 12) hour = 0
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour to minute
    }

    private fun parseDurationSeconds(raw: String): Int? {
        val duration = normalize(raw)
            .replace(Regex("^media hora$"), "30 minutos")
            .replace(Regex("^un cuarto de hora$"), "15 minutos")
            .replace(Regex("(horas?) y media$"), "$1 y 30 minutos")
            .replace(Regex("(minutos?) y medio$"), "$1 y 30 segundos")
        var seconds = 0L
        var previous = Int.MAX_VALUE
        val part = Regex("([0-9]+|[a-z]+) *(segundos?|minutos?|horas?)")
        for (piece in duration.split(" y ")) {
            val (number, unit) = part.matchEntire(piece)?.destructured ?: return null
            val value = number.toIntOrNull() ?: NUMBER_WORDS[number] ?: return null
            val scale = when (unit.first()) { 'h' -> 3600; 'm' -> 60; else -> 1 }
            if (scale >= previous || value <= 0) return null
            previous = scale
            seconds += value.toLong() * scale
        }
        return seconds.takeIf { it in 1L..604_800L }?.toInt()
    }

    private fun normalize(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace("\\p{Mn}+".toRegex(), "")
            .lowercase(Locale.ROOT)
            .replace("%", " por ciento ")
            .replace("[^a-z0-9:]+".toRegex(), " ")
            .trim()

    private val NUMBER_WORDS = mapOf(
        "un" to 1, "uno" to 1, "una" to 1, "dos" to 2, "tres" to 3,
        "cuatro" to 4, "cinco" to 5, "seis" to 6, "siete" to 7, "ocho" to 8,
        "nueve" to 9, "diez" to 10, "once" to 11, "doce" to 12, "quince" to 15, "veinte" to 20,
        "treinta" to 30, "cuarenta" to 40, "cincuenta" to 50, "sesenta" to 60
    )
}

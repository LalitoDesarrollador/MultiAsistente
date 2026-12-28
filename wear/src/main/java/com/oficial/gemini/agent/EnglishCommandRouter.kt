package com.oficial.gemini.agent

import com.oficial.gemini.core.proxy.HomeVoiceRouter
import java.text.Normalizer
import java.util.Locale
import org.json.JSONObject

/**
 * Las órdenes que el reloj resuelve solo, dichas en inglés. Sigue la misma regla que las españolas de [FastCommandRouter]: solo se ejecuta
 * una orden única y completa; todo lo negado, condicionado, compuesto o a medio entender lo decide el modelo.
 */
internal object EnglishCommandRouter {
    private val I = RegexOption.IGNORE_CASE
    private const val DEVICE = "(phone|cell ?phone|cell|mobile phone|mobile|smart ?phone|watch|smart ?watch)"
    /** «the phone store» no es un destino. */
    private const val NOT_A_PLACE = "(?!['’]?s?\\s+(?:store|shop|number|book|case|charger|company|repair|call|strap|band|face))"
    // «watch» también es un verbo y «on the phone» una frase hecha: el destino necesita siempre su artículo o su posesivo.
    private val DESTINATION = Regex("\\b(?:on|in|from|of|to|at|using)\\s+(my|the|this|your)\\s+$DEVICE\\b$NOT_A_PLACE")
    private val OWNED = Regex("\\b(?:my|the|this|your)\\s+$DEVICE(?:['’]?s)?\\s+(volume|battery|music|settings|alarms)\\b(.*)$", I)
    private val SUFFIX = Regex("^(.*?)\\s+(?:on|in|from|of|to)\\s+(my|the|this|your)\\s+$DEVICE(?:[, ]+(?:please|right now|now))*$", I)
    /** «The Museum of the Watch»: con «of» o «to» puede ser parte de un nombre. */
    private val OF_DEVICE = Regex("\\b(?:of|to)\\s+(?:my|the|this|your)\\s+$DEVICE(?:[, ]+(?:please|right now|now))*$", I)
    private val PLACED = Regex("\\b(?:on|in|using)\\s+(my|this|your)\\s+$DEVICE\\b$NOT_A_PLACE")
    private val POWERAMP = Regex("\\s+(?:on|in|with|using|from) power\\s*amp$")

    private fun device(word: String) = if ("watch" in word.lowercase(Locale.ROOT)) "watch" else "phone"

    /** Los dispositivos que nombra [prompt] para la herramienta [tool]. En un mensaje, lo que va después de «saying» o «that» es su texto, no el lugar donde abrirlo. */
    fun destinations(prompt: String, tool: String): Set<String> {
        val message = tool == "compose_message"
        if (tool in FREE_TEXT_TOOLS) return PLACED.findAll(prompt.lowercase(Locale.ROOT)).map { device(it.groupValues[2]) }.toSet()
        val text = prompt.lowercase(Locale.ROOT).let { if (message) it.split(Regex(SAYS), 2).first() else it }
        return (DESTINATION.findAll(text).filterNot { message && it.groupValues[1] == "the" }.map { device(it.groupValues[2]) } +
            OWNED.findAll(text).map { device(it.groupValues[1]) }).toSet()
    }

    fun route(prompt: String): FastCommand? {
        val clean = prompt.trim().trimEnd('.', '!', '?')
            .replace(Regex("^(?:(?:hey|hi|ok|okay)[, ]+)?(?:gemini|assistant)[, ]+", I), "")
            .replace(Regex("^please[, ]+", I), "").replace(Regex("[, ]+please$", I), "")
            .replace(Regex("^(?:can|could|would|will) you (?:please )?(?=(?:open|launch|set|start|pause|resume|raise|lower|turn|show|play|skip|call|text|send|navigate|tell) )", I), "")
        val front = Regex("^on (?:my|the) $DEVICE[, ]+(.+)$", I).matchEntire(clean)
        val request = front?.groupValues?.get(2) ?: clean
        if (front != null && SUFFIX.matches(request)) return null
        // «turn up my phone's volume» es «turn up the volume on my phone».
        val said = (request + (front?.let { " on my " + it.groupValues[1] } ?: "")).replace(OWNED, "the $2$3 on my $1")
        if (said.isBlank()) return null
        val whole = normalize(said)
        if (Regex("(?:clear|delete|erase) (?:the |this |my |our )?(?:(?:chat|conversation) )?(?:history|conversation|chat)").matches(whole)) return FastCommand("clear_conversation")
        if (Regex("(?:close|exit|quit) (?:yourself|(?:the |this )?(?:(?:multi|gemini) )?assistant)(?: on (?:my|the) watch)?").matches(whole)) return FastCommand("close_assistant")
        HomeVoiceRouter.parseEnglish(said)?.let { return FastCommand("control_home_device", it.json()) }

        val suffix = SUFFIX.matchEntire(said)
        val bare = suffix?.groupValues?.get(1)?.trim() ?: said
        val device = suffix?.let { device(it.groupValues[3]) } ?: "watch"
        val text = normalize(bare)
        if (Regex("[-−] *[0-9]|[0-9][.,][0-9]").containsMatchIn(bare) && Regex("timer|countdown|alarm|wake|volume").containsMatchIn(text)) return null
        if (Regex("\\b(?:not|never|no|don t|dont|doesn t|didn t|isn t|won t|wouldn t|shouldn t|can t|cannot|without|if|when|whenever|while|until|unless|once|after|before|then|later|instead|except|how(?! much battery| s | is )|why)\\b").containsMatchIn(text) ||
            Regex("\\band\\s+(?:also |please )?(?:open|launch|set|create|make|add|tell|call|text|send|start|turn|pause|play|resume|stop|show|wake|remind|skip|raise|lower|navigate|find|search|close|clear|delete)\\b").containsMatchIn(text)) return null

        MESSAGES.firstNotNullOfOrNull { it.matchEntire(request) }?.let { return message(it, front?.let { f -> device(f.groupValues[1]) }) }
        val partOfName = suffix != null && OF_DEVICE.containsMatchIn(said)
        if (!partOfName) call(bare, device)?.let { return it }
        timer(text)?.let { return it.on(device) }
        alarm(text)?.let { return it.on(device) }
        if (Regex("(?:show|open|see|view|list|check)(?: me)?(?: my| the| all)* alarms|what alarms do i have").matches(text)) return FastCommand("show_alarms").on(device)
        playlist(text)?.let { return it.on(if (suffix != null) device else "phone") }
        val poweramp = Regex("\\bpower\\s*amp\\b").containsMatchIn(text)
        media(text.replace(POWERAMP, ""))?.let {
            if (poweramp) it.arguments.put("player", "poweramp")
            return it.on(if (suffix != null) device else if (poweramp || !it.arguments.getString("action").contains("volume")) "phone" else "watch")
        }
        settings(text)?.let { return it.on(device) }
        if (Regex("(?:(?:what s|what is|tell me|show me|check|how s|how is) )?(?:my |the )?battery(?: level| percentage| status| life)?|how much battery (?:do i have(?: left)?|is left|is there|is there left|have i got)").matches(text))
            return FastCommand("get_battery_level", replyMode = ReplyMode.BATTERY).on(device)
        if (Regex("what time is it(?: now)?|(?:what s|what is|tell me) the (?:time|date)(?: now| today)?|(?:what s|what is|tell me) today s date|what day is (?:it|today)(?: today)?").matches(text))
            return FastCommand("get_current_datetime", replyMode = ReplyMode.DATE_TIME)
        if (partOfName) return null
        navigation(bare, device)?.let { return it }
        places(bare, device)?.let { return it }
        return openApp(bare, device)
    }

    private fun FastCommand.on(device: String) = copy(arguments = arguments.put("device", device))

    private const val SAYS = "\\s+(?:saying|that says|that|telling (?:him|her|them)(?: that)?|with the text)[:,]?\\s+"
    private val MESSAGES = listOf("^(?:send|write)\\s+(?:a\\s+|an\\s+)?(?:text message|text|message|sms)\\s+to\\s+(.+?)$SAYS(.+)$", "^(?:text|message)\\s+(.+?)$SAYS(.+)$",
        "^send\\s+(.+?)\\s+a\\s+(?:text message|text|message|sms)$SAYS(.+)$").map { Regex(it, I) }

    private fun message(match: MatchResult, front: String?): FastCommand? {
        val beside = SUFFIX.matchEntire(match.groupValues[1].trim())
        val target = beside?.groupValues?.get(1)?.trim() ?: match.groupValues[1].trim()
        if (Regex("me|him|her|them|it|us|everyone|everybody", I).matches(target)) return null
        var text = match.groupValues[2].trim()
        val devices = mutableSetOf<String>()
        front?.let(devices::add); beside?.let { devices += device(it.groupValues[3]) }
        // «…that I'm on my phone» es lo que se quiere decir. Al final solo es el destino si el texto ya había terminado.
        SUFFIX.matchEntire(text)?.let { last ->
            if (FastCommandRouter.endsSentence(last.groupValues[1])) { text = last.groupValues[1].trimEnd(',', ';', ' '); devices += device(last.groupValues[3]) }
            else if (!last.groupValues[2].equals("the", true)) return null
        }
        if (devices.size > 1) return null
        return FastCommand("compose_message", JSONObject().put("target", target).put("message", text).put("device", devices.singleOrNull() ?: "watch"))
    }

    private fun call(prompt: String, device: String): FastCommand? {
        val target = Regex("^(?:call|dial)\\s+(?:up\\s+)?(.+?)(?:\\s+back)?$", I).matchEntire(prompt)?.groupValues?.get(1)?.trim() ?: return null
        // «Call me a taxi», «call it a day» o «call Ana on WhatsApp» no son una llamada por teléfono.
        if (Regex("^(?:me|it|this|that|him|her|them|us|an?|back|for|off|out|in)\\b|\\b(?:on|via|through|using|and|or)\\b", I).containsMatchIn(target)) return null
        return FastCommand("dial_phone", JSONObject().put("target", target).put("device", device))
    }

    private const val CREATE = "(?:set up|set|start|create|make|add|put|begin|run|give)(?: me)?"

    private fun timer(text: String): FastCommand? {
        val raw = Regex("(?:$CREATE )?(?:(?:a|an|the|another|new) )*(?:countdown timer|timer|countdown)(?: for| of| from)? (.+)").matchEntire(text)?.groupValues?.get(1)
            ?: Regex("(?:$CREATE )?(?:(?:a|another|new) )*(.+?) (?:countdown timer|timer|countdown)").matchEntire(text)?.groupValues?.get(1) ?: return null
        return FastCommand("set_timer", JSONObject().put("seconds", duration(raw) ?: return null))
    }

    private fun alarm(text: String): FastCommand? {
        // «My alarm» y «the alarm» hablan de una que ya existe, y esas no se pueden cambiar: lo explica el modelo.
        val raw = Regex("(?:$CREATE (?:an? )?(?:new )?alarm|alarm|wake me(?: up)?)(?: for| at)? (.+)").matchEntire(text)?.groupValues?.get(1)
            ?: Regex("$CREATE (?:an? )?(.+?) alarm").matchEntire(text)?.groupValues?.get(1) ?: return null
        val (hour, minute) = clock(raw) ?: return null
        return FastCommand("set_alarm", JSONObject().put("hour", hour).put("minute", minute))
    }

    private fun playlist(text: String): FastCommand? {
        val clean = text.replace(POWERAMP, "")
        if (Regex("(?:list|show|show me|open) (?:my|the|all my) playlists|what playlists do i have").matches(clean)) return FastCommand("poweramp_playlist", JSONObject().put("action", "list"))
        val play = "(?:play|start|put on|listen to) (?:(?:the|my) )?"
        val name = (Regex("${play}playlist (?:called |named )?(.+)").matchEntire(clean) ?: Regex("$play(.+?) playlist").matchEntire(clean))?.groupValues?.get(1) ?: return null
        // «Play the next song on the playlist» no nombra ninguna.
        if (Regex("(?:my|the|an?|some|this|that|another)|.*\\b(?:next|previous|first|last|song|track|(?:on|in|from) (?:the|my|this|that))\\b.*").matches(name)) return null
        return FastCommand("poweramp_playlist", JSONObject().put("action", "play").put("playlist_name", name))
    }

    private fun media(text: String): FastCommand? {
        Regex("(?:(?:set|turn|put|change|adjust|raise|lower|increase|decrease|bring)(?: up| down)? )?(?:the )?volume(?: up| down)?(?: to| at)? (\\d{1,3}) percent").matchEntire(text)?.let { match ->
            val percent = match.groupValues[1].toInt().takeIf { it in 0..100 } ?: return null
            // «turn up the volume 10 percent» es subir esa cantidad, no ponerlo ahí.
            if (Regex("^(?:turn|raise|lower|increase|decrease|bring)|volume (?:up|down)").containsMatchIn(text) && !Regex(" (?:to|at) \\d").containsMatchIn(text)) return null
            return FastCommand("control_media", JSONObject().put("action", "set_volume").put("percent", percent))
        }
        val song = "(?:music|song|track|playback)"
        val action = when {
            Regex("pause(?: (?:the |this |my )?$song)?|stop (?:the |this |my )?(?:music|song)").matches(text) -> "pause"
            Regex("play|resume|unpause|(?:hit|press) play|keep playing|(?:play|start) (?:the |my |some )?music|(?:resume|continue|unpause) (?:the |this |my )?$song").matches(text) -> "play"
            Regex("stop|stop playing|stop (?:the )?playback").matches(text) -> "stop"
            Regex("toggle (?:the )?playback|play pause|toggle play(?: and)? pause").matches(text) -> "play_pause"
            Regex("next|skip|(?:(?:play|skip to|go to) )?(?:the )?next (?:song|track)|skip (?:this |the )?(?:song|track)").matches(text) -> "next"
            Regex("previous|(?:(?:play|skip to|go to|go back to|return to) )?(?:the )?previous (?:song|track)|go back (?:a|one) (?:song|track)").matches(text) -> "previous"
            Regex("volume up|louder|make it louder|turn it up|turn up (?:the )?(?:volume|music)|turn (?:the )?(?:volume|music) up|(?:raise|increase) (?:the )?volume").matches(text) -> "volume_up"
            Regex("volume down|quieter|make it quieter|turn it down|turn down (?:the )?(?:volume|music)|turn (?:the )?(?:volume|music) down|(?:lower|decrease|reduce) (?:the )?volume").matches(text) -> "volume_down"
            else -> return null
        }
        return FastCommand("control_media", JSONObject().put("action", action))
    }

    private fun settings(text: String): FastCommand? {
        val name = "(wifi|wi fi|bluetooth|sound|battery)"
        val match = Regex("(?:open|show|show me|go to)(?: the| my)?(?: $name)? settings(?: for $name)?").matchEntire(text) ?: return null
        val screen = when (match.groupValues[1] + match.groupValues[2]) { "" -> "general"; "wi fi" -> "wifi"; else -> match.groupValues[1] + match.groupValues[2] }
        return FastCommand("open_system_settings", JSONObject().put("screen", screen))
    }

    private fun navigation(prompt: String, device: String): FastCommand? {
        val match = Regex("^(?:navigate|take me|walk me|guide me|start navigation|(?:give me |get |show me )?directions)\\s+to\\s+(.+)$", I).matchEntire(prompt) ?: return null
        return FastCommand("start_navigation", JSONObject().put("destination", match.groupValues[1].trim()).put("mode", "walking").put("device", device))
    }

    private fun places(prompt: String, device: String): FastCommand? {
        val match = Regex("^(?:find|search for|search|look for|look up|show me|show)\\s+(.+?)\\s+(?:on|in)\\s+(?:google\\s+)?maps$", I).matchEntire(prompt) ?: return null
        return FastCommand("search_places", JSONObject().put("query", match.groupValues[1].trim()).put("device", device))
    }

    private fun openApp(prompt: String, device: String): FastCommand? {
        val match = Regex("^(open(?:\\s+up)?|launch|start)\\s+(?:(?:the|my)\\s+)?(?:app\\s+)?(.+?)(?:\\s+app)?$", I).matchEntire(prompt) ?: return null
        val name = match.groupValues[2].trim(); val text = normalize(name)
        // «Start recording» o «start a workout» no nombran una app, y un temporizador que no se entendió tampoco lo es.
        if (text.isBlank() || Regex("\\b(?:and|or)\\b|^(?:it|that|this|them|these|those|one|something|anything|an?|some|over|again|with|by|from|to|recording|playing|talking|listening|navigation)\\b").containsMatchIn(text) ||
            Regex("\\b(?:timer|countdown|alarm)\\b" + if (match.groupValues[1].equals("start", true)) "" else ".*\\b(?:for|of|at|to|in|from)\\b").containsMatchIn(text)) return null
        return FastCommand("open_app", JSONObject().put("app_name", name).put("device", device))
    }

    fun relevantTools(prompt: String): Set<String> {
        val text = normalize(prompt)
        fun says(words: String) = Regex("\\b(?:$words)\\b").containsMatchIn(text)
        return buildSet {
            if (says("close|exit|quit")) add("close_assistant")
            if (says("clear|delete|erase|wipe") && says("history|conversation|chat")) add("clear_conversation")
            if (says("alarms?|wake")) addAll(setOf("get_current_datetime", "set_alarm", "show_alarms", "create_calendar_event"))
            if (says("timers?|countdown|count down")) add("set_timer")
            if (says("remind|reminders?|don t let me forget")) addAll(setOf("get_current_datetime", "create_reminder", "create_calendar_event"))
            if (says("calendar|events?|appointments?|meetings?|schedule")) addAll(setOf("get_current_datetime", "create_calendar_event"))
            if (says("call|dial|ring")) add("dial_phone")
            if (says("messages?|text|sms|send|reply|write to|tell (?!me\\b)\\w+|let \\w+ know")) add("compose_message")
            if (says("music|songs?|tracks?|pause|resume|unpause|volume|next|previous|playback|play|playing|skip|louder|quieter|mute|unmute|poweramp|power amp|turn it (?:up|down)|stop")) add("control_media")
            if (says("playlists?|play|poweramp|power amp")) add("poweramp_playlist")
            if (says("open|launch|start|run|apps?|application")) add("open_app")
            if (says("settings?")) add("open_system_settings")
            if (says("battery|charged?|charging")) add("get_battery_level")
            if (says("time|date|day|today|tomorrow|tonight|clock")) add("get_current_datetime")
            if (says("navigate|navigation|directions|route|take me|way to|get to|drive|walk")) add("start_navigation")
            if (says("near|nearby|nearest|closest|maps?|around here")) add("search_places")
            if ("google home" in text) add("open_google_home")
            if (says("lights?|lamps?|bulbs?|plugs?|outlets?|sockets?|tv|television|(?:turn|switch) (?:\\w+ ){0,4}(?:on|off)|brightness|dim|brighten")) add("control_home_device")
        }
    }

    /** «7:30 am», «seven thirty», «half past seven», «a quarter to eight», «noon»… Lo que no se entienda entero, null. */
    private fun clock(raw: String): Pair<Int, Int>? {
        val text = digits(raw.replace(Regex("\\b([ap]) m\\b"), "$1m").replace(Regex("(\\d)(am|pm)\\b"), "$1 $2"))
        if (text == "noon" || text == "midday") return 12 to 0
        if (text == "midnight") return 0 to 0
        val half = "(?: (am|pm|in the morning|in the afternoon|in the evening|at night))?"
        var hour: Int; val minute: Int; val moment: String
        val spoken = Regex("(?:(half|(?:a )?quarter|\\d{1,2})(?: minutes)? (past|after|to|till)) (\\d{1,2})$half").matchEntire(text)
        if (spoken != null) {
            val (part, side, whole, suffix) = spoken.destructured
            val amount = if (part == "half") 30 else if (part.endsWith("quarter")) 15 else part.toInt()
            hour = whole.toInt(); moment = suffix
            if (amount !in 1..30 || hour !in 1..12 || part == "half" && side != "past") return null
            // «A quarter to one» es la hora anterior; mañana o tarde se dicen de la hora nombrada, así que se resta al final.
            if (side == "past" || side == "after") minute = amount
            else return at(hour, moment)?.let { ((it + 23) % 24) to 60 - amount }
        } else {
            val (whole, colon, oh, suffix) = Regex("(\\d{1,2})(?:(?::| )(\\d{2})| oh? (\\d)| o clock)?$half").matchEntire(text)?.destructured ?: return null
            hour = whole.toInt(); minute = colon.toIntOrNull() ?: oh.toIntOrNull() ?: 0; moment = suffix
        }
        if (minute !in 0..59) return null
        hour = at(hour, moment) ?: return null
        return hour to minute
    }

    private fun at(hour: Int, moment: String): Int? = when {
        moment.isEmpty() -> hour.takeIf { it in 0..23 }
        hour !in 1..12 -> null
        moment == "am" || moment.endsWith("morning") -> hour % 12
        hour == 12 && moment.endsWith("evening") -> null
        moment.endsWith("night") -> if (hour == 12) 0 else if (hour >= 5) hour + 12 else hour // «1 at night» ya es de madrugada
        else -> hour % 12 + 12
    }

    private fun duration(raw: String): Int? {
        val hour = "hours?|hrs?|h"; val minute = "minutes?|mins?|m"
        val text = digits(raw.replace(Regex("^(?:a )?quarter (?:of )?(?:an )?hour$"), "15 minutes").replace(Regex("^half (?:an |a )?hour$"), "30 minutes").replace(Regex("^half (?:a )?minute$"), "30 seconds")
            .replace(Regex("^(?:an? )?(hour|minute)\\b"), "1 $1"))
            .replace(Regex("^(\\d+) and a half ($hour)$"), "$1 $2 30 minutes").replace(Regex("^(\\d+) and a half ($minute)$"), "$1 $2 30 seconds")
            .replace(Regex("^(\\d+ ?(?:$hour)) and a half$"), "$1 30 minutes").replace(Regex("^(\\d+ ?(?:$minute)) and a half$"), "$1 30 seconds")
        val piece = "(\\d+) ?($hour|$minute|seconds?|secs?|s)"
        if (!Regex("$piece(?:(?: and)? $piece)*").matches(text)) return null
        var seconds = 0L; var previous = Int.MAX_VALUE
        for (match in Regex("$piece\\b").findAll(text)) {
            val value = match.groupValues[1].toLongOrNull()?.takeIf { it in 1..604_800 } ?: return null
            val scale = when (match.groupValues[2].first()) { 'h' -> 3600; 'm' -> 60; else -> 1 }
            if (scale >= previous) return null
            previous = scale; seconds += value * scale
        }
        return seconds.takeIf { it in 1L..604_800L }?.toInt()
    }

    /** Los números dichos con palabras, hasta 99, en cifras: «six forty five» queda «6 45». */
    private fun digits(text: String): String {
        val out = mutableListOf<String>(); var tens = false
        for (word in text.split(' ')) {
            val value = NUMBERS[word]
            if (value != null && value < 10 && tens) out[out.lastIndex] = (out.last().toInt() + value).toString() else out += value?.toString() ?: word
            tens = value != null && value >= 20
        }
        return out.joinToString(" ")
    }

    private fun normalize(value: String) = Normalizer.normalize(value, Normalizer.Form.NFD).replace("\\p{Mn}+".toRegex(), "").lowercase(Locale.ROOT)
        .replace("%", " percent ").replace("[^a-z0-9:]+".toRegex(), " ").trim()

    private val NUMBERS = ("one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(' ').mapIndexed { i, w -> w to i + 1 } +
        "twenty thirty forty fifty sixty seventy eighty ninety".split(' ').mapIndexed { i, w -> w to (i + 2) * 10 }).toMap()
}

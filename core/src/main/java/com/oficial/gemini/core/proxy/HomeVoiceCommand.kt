package com.oficial.gemini.core.proxy

import java.text.Normalizer
import java.util.Locale
import org.json.JSONObject

data class HomeVoiceCommand(val action: String, val target: String, val value: Int? = null, val color: String? = null) {
    fun json(): JSONObject = JSONObject().put("action", action).put("target", target).apply {
        value?.let { put("value", it) }; color?.let { put("color", it) }
    }
    companion object {
        fun fromJson(args: JSONObject): HomeVoiceCommand {
            val action = args.getString("action")
            val target = args.getString("target").trim()
            require(action in setOf("on", "off", "brightness", "color", "volume"))
            require(target.isNotBlank() && target.length <= 100)
            val value = if (action in setOf("brightness", "volume")) {
                val number = args.get("value") as? Number ?: error("Porcentaje inválido")
                require(number.toDouble().isFinite() && number.toDouble() == number.toInt().toDouble())
                number.toInt().also { require(it in 0..100) }
            } else null
            val color = if (action == "color") normalizeHomeText(args.getString("color")).let { HomeVoiceRouter.englishColors[it] ?: it }.also {
                require(it in HomeVoiceRouter.colors)
            } else null
            return HomeVoiceCommand(action, target, value, color)
        }
    }
}

fun normalizeHomeText(text: String): String = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"), "").trim().replace(Regex("\\s+"), " ")

object HomeVoiceRouter {
    val whiteKelvins = mapOf("blanco" to 4000, "blanca" to 4000,
        "blanco neutro" to 4000, "blanca neutra" to 4000,
        "blanco calido" to 2700, "blanca calida" to 2700,
        "blanco frio" to 6500, "blanca fria" to 6500)
    val colors = setOf("rojo", "roja", "verde", "azul", "amarillo", "amarilla", "naranja",
        "morado", "morada", "violeta", "rosa", "cian", "turquesa") + whiteKelvins.keys
    /** El modelo o el usuario pueden decir el color en inglés; al teléfono viaja siempre el nombre de [colors]. */
    val englishColors = mapOf("red" to "rojo", "green" to "verde", "blue" to "azul", "yellow" to "amarillo", "orange" to "naranja",
        "purple" to "morado", "violet" to "violeta", "pink" to "rosa", "cyan" to "cian", "turquoise" to "turquesa", "white" to "blanco",
        "neutral white" to "blanco neutro", "warm white" to "blanco calido", "cool white" to "blanco frio", "cold white" to "blanco frio")
    private val nouns = Regex("\\b(luz|foco|lampara|tv|tele|television|enchufe|contacto)\\b")
    fun parse(text: String): HomeVoiceCommand? {
        val p = normalizeHomeText(text).trimEnd('.', '!', '?')
        // Local execution is deliberately limited to a single explicit imperative.
        if (Regex("\\b(no|nunca|tampoco|si|cuando|luego|despues|y|o)\\b").containsMatchIn(p)) return null
        if (!nouns.containsMatchIn(p) || Regex("\\b(?:telefono|celular|movil|reloj)\\b").containsMatchIn(p)) return null
        // «En 10 minutos» o «esta noche» no se pueden programar aquí: que lo explique el modelo.
        if (Regex("\\b(?:segundos?|minutos?|horas?|rato|momento|hoy|manana|a las? \\d+|(?:esta|en la|por la) noche)\\b").containsMatchIn(p)) return null
        Regex("^(enciende|prende|apaga) (?:el |la |mi )?(.+)$").matchEntire(p)?.let {
            // «Enciende la luz al 50 %» o «en rojo» piden algo más que encender: el resto no es el nombre del dispositivo.
            if (Regex("%|\\bpor ciento\\b|\\b(?:al|a|en) \\d| (?:en|a|(?:(?:en|de|al|a) )?color) (?:${colors.joinToString("|")})$").containsMatchIn(it.groupValues[2])) return null
            return HomeVoiceCommand(if (it.groupValues[1] == "apaga") "off" else "on", it.groupValues[2])
        }
        Regex("^(?:pon|ajusta|sube|baja|establece) (?:el )?volumen (?:de |del |de la )(.*?) (?:al|a) (\\d{1,3})\\s*(?:%|por ciento)$")
            .matchEntire(p)?.let {
                return it.groupValues[2].toInt().takeIf { n -> n in 0..100 }?.let { n ->
                    HomeVoiceCommand("volume", it.groupValues[1].removePrefix("la ").removePrefix("el "), n)
                }
            }
        Regex("^(?:pon|ajusta|sube|baja|establece) (?:el brillo de |el brillo del |el brillo de la )?(?:la |el |mi )?(.+?) (?:al|a) (\\d{1,3})\\s*(?:%|por ciento)$")
            .matchEntire(p)?.let {
                val target = it.groupValues[1]
                if (!Regex("\\b(luz|foco|lampara)\\b").containsMatchIn(target)) return null
                return it.groupValues[2].toInt().takeIf { n -> n in 0..100 }?.let { n -> HomeVoiceCommand("brightness", target, n) }
            }
        Regex("^(?:pon|cambia) (?:la |el |mi )?(.+?) (?:en(?: color)?|a(?: color)?|de color|al color) ([a-z]+(?: [a-z]+)?)$")
            .matchEntire(p)?.let {
                if (it.groupValues[2] in colors && Regex("\\b(luz|foco|lampara)\\b").containsMatchIn(it.groupValues[1]))
                    return HomeVoiceCommand("color", it.groupValues[1], color = it.groupValues[2])
            }
        return null
    }

    private const val LIGHT = "\\b(?:light|lamp|bulb)\\b"
    private val englishNouns = Regex("$LIGHT|\\b(?:tv|television|plug|outlet|socket)\\b")

    /** Lo mismo que [parse], dicho en inglés: una sola orden, explícita y completa. «The lights» son varias y lo decide el modelo. */
    fun parseEnglish(text: String): HomeVoiceCommand? {
        val p = normalizeHomeText(text).trimEnd('.', '!', '?').replace('’', '\'')
        if (Regex("\\b(?:not|never|no|don't|dont|if|when|whenever|while|until|unless|then|later|after|before|and|or|how|why|phone|watch)\\b").containsMatchIn(p)) return null
        if (!englishNouns.containsMatchIn(p)) return null
        if (Regex("\\b(?:seconds?|minutes?|hours?|moment|today|tonight|tomorrow|at (?:\\d+|noon|midnight|night))\\b").containsMatchIn(p)) return null
        val the = "(?:(?:the|my) )?"; val percent = "to (\\d{1,3})\\s*(?:%|percent)"
        (Regex("(?:turn|switch) (on|off) $the(.+)").matchEntire(p)?.let { it.groupValues[1] to it.groupValues[2] }
            ?: Regex("(?:turn|switch) $the(.+) (on|off)").matchEntire(p)?.let { it.groupValues[2] to it.groupValues[1] })
            ?.let { (action, target) ->
                // «To 50%», «in red» o «Netflix on the TV»: el resto no es el nombre del dispositivo.
                return if (Regex("%|\\b(?:percent|to|in|on|at|with|from|using)\\b").containsMatchIn(target)) null else HomeVoiceCommand(action, target)
            }
        val change = "(?:set|change|adjust|turn|raise|lower|increase|decrease|dim|brighten)(?: up| down)?"
        fun level(match: MatchResult, action: String, noun: String): HomeVoiceCommand? {
            val target = match.groupValues[1]; val value = match.groupValues[2].toInt()
            return if (value in 0..100 && Regex(noun).containsMatchIn(target)) HomeVoiceCommand(action, target, value) else null
        }
        (Regex("$change (?:the )?volume (?:of|on) $the(.+?) $percent").matchEntire(p) ?: Regex("$change $the(.+?)(?:'s)? volume $percent").matchEntire(p))
            ?.let { return level(it, "volume", "\\b(?:tv|television)\\b") }
        (Regex("$change (?:the )?brightness (?:of|on) $the(.+?) $percent").matchEntire(p) ?: Regex("$change $the(.+?)(?:'s)?(?: brightness)? $percent").matchEntire(p))
            ?.let { return level(it, "brightness", LIGHT) }
        Regex("(?:turn|make|set|change) $the(.+?) (?:to )?(${englishColors.keys.sortedByDescending(String::length).joinToString("|")})").matchEntire(p)?.let {
            if (Regex(LIGHT).containsMatchIn(it.groupValues[1])) return HomeVoiceCommand("color", it.groupValues[1], color = englishColors.getValue(it.groupValues[2]))
        }
        return null
    }
}

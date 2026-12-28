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
            val color = if (action == "color") normalizeHomeText(args.getString("color")).also {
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
    private val nouns = Regex("\\b(luz|foco|lampara|tv|tele|television|enchufe|contacto)\\b")
    fun parse(text: String): HomeVoiceCommand? {
        val p = normalizeHomeText(text).trimEnd('.', '!', '?')
        // Local execution is deliberately limited to a single explicit imperative.
        if (Regex("\\b(no|nunca|tampoco|si|cuando|luego|despues|y|o)\\b").containsMatchIn(p)) return null
        if (!nouns.containsMatchIn(p)) return null
        Regex("^(enciende|prende|apaga) (?:el |la |mi )?(.+)$").matchEntire(p)?.let {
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
}

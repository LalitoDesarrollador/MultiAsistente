package com.oficial.gemini.home

import com.oficial.gemini.core.proxy.normalizeHomeText
import kotlin.math.roundToInt

internal data class HomeTarget(val id: String, val name: String, val kind: String)
internal fun selectHomeTargets(target: String, action: String, devices: List<HomeTarget>): List<HomeTarget> {
    val text = normalizeHomeText(target).replace(Regex("^(el|la|mi) "), "")
    val allowed = devices.filter { when(action) { "brightness", "color" -> it.kind == "light"; "volume" -> it.kind == "tv"; else -> true } }
    val exact = allowed.filter { normalizeHomeText(it.name) == text }
    if (exact.isNotEmpty()) return exact
    val kind = when(text) {
        "luz", "foco", "lampara" -> "light"
        "tv", "tele", "television" -> "tv"
        "enchufe", "contacto" -> "plug"
        else -> null
    }
    if (kind != null) return allowed.filter { it.kind == kind }
    val prefix = Regex("^(luz|foco|lampara|television|tele|tv|enchufe|contacto) (?:de la |de |del )?").find(text)
        ?: return emptyList()
    val prefixKind = when (prefix.groupValues[1]) {
        "luz", "foco", "lampara" -> "light"
        "television", "tele", "tv" -> "tv"
        else -> "plug"
    }
    val stripped = text.removeRange(prefix.range)
    return allowed.filter { it.kind == prefixKind && normalizeHomeText(it.name) == stripped }
}

internal fun homePercentToLevel(percent: Int, min: Int, max: Int): Int {
    require(percent in 0..100 && min in 0..254 && max in min..254)
    return (max * percent / 100.0).roundToInt().coerceIn(min, max)
}
internal data class HomeColor(val red: Int, val green: Int, val blue: Int, val hue: Int, val saturation: Int = 254)
internal fun whiteMireds(name: String, min: Int?, max: Int?): Int? {
    val kelvin = com.oficial.gemini.core.proxy.HomeVoiceRouter.whiteKelvins[normalizeHomeText(name)] ?: return null
    val low = min?.takeIf { it > 0 } ?: 1
    val high = max?.takeIf { it > 0 } ?: 65534
    require(low <= high && high <= 65534)
    return (1_000_000.0 / kelvin).roundToInt().coerceIn(low, high)
}
internal fun homeColor(name: String): HomeColor? = when(normalizeHomeText(name)) {
    "rojo", "roja" -> HomeColor(255,0,0,0)
    "verde" -> HomeColor(0,255,0,85)
    "azul" -> HomeColor(0,0,255,169)
    "amarillo", "amarilla" -> HomeColor(255,255,0,42)
    "naranja" -> HomeColor(255,128,0,21)
    "morado", "morada", "violeta" -> HomeColor(128,0,255,191)
    "rosa" -> HomeColor(255,0,128,233)
    "cian", "turquesa" -> HomeColor(0,255,255,127)
    else -> null
}

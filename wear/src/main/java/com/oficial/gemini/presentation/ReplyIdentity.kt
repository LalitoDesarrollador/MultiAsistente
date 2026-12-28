package com.oficial.gemini.presentation

import com.oficial.gemini.agent.RequestSource
import com.oficial.gemini.core.network.GeminiModelPolicy
import com.oficial.gemini.core.proxy.normalizeHomeText

internal fun modelTitle(id: String): String = when (id) {
    "gemini-helium" -> "Gemini Helium"
    else -> id.removePrefix("gemini-").replace("flash-lite", "Flash-Lite")
        .replace("flash", "Flash").replaceFirst("-", " ").let { "Gemini $it" }
}

internal fun ChatMessage.author(): String {
    if (isUser) return "Tú"
    val device = when (source) {
        RequestSource.PHONE -> " en el teléfono"
        RequestSource.WATCH -> " en el reloj"
        null -> ""
    }
    return when (modelUsed) {
        null -> "Asistente"
        "local" -> when (origin.action) {
            "identity" -> "Asistente en el reloj"
            "control_home_device" -> "Google Home en el teléfono"
            "poweramp_playlist" -> "Poweramp en el teléfono"
            "control_media" -> "Multimedia$device"
            "set_timer" -> "Temporizador$device"
            "set_alarm" -> "Alarma$device"
            "create_reminder" -> "Recordatorio$device"
            else -> "Acción$device"
        }
        else -> if (GeminiModelPolicy.isConversationModel(modelUsed)) modelTitle(modelUsed) + device else "Asistente$device"
    }
}

internal fun identityAnswer(prompt: String, configured: String, history: List<ChatMessage>): String? {
    val query = normalizeHomeText(prompt).replace(",", "").trim('¿', '?', '.', '!', '¡', ' ')
        .removePrefix("oye ").removePrefix("gemini ").removePrefix("dime ").trimStart('¿')
    val previous = history.lastOrNull { !it.isUser && it.origin.action != "identity" }
    return when (query) {
        "con quien estoy hablando", "con quien hablo", "que modelo usas", "que modelo estas usando",
        "que modelo estas utilizando", "que modelo de ia estoy usando", "que modelo eres",
        "con que modelo estoy hablando", "con que modelo de ia estoy hablando", "con quien estoy interactuando" ->
            "Soy tu asistente privado. Para preguntas uso ${modelTitle(configured)}. " +
                (previous?.let { "Última respuesta: ${it.author()}." } ?: "Aún no hay respuestas.")
        "quien me respondio", "quien me respondio la pregunta anterior", "quien contesto",
        "quien me contesto", "que modelo me respondio", "quien respondio", "quien me acaba de responder" ->
            previous?.let { "Última respuesta: ${it.author()}." } ?: "Aún no hay respuestas."
        else -> null
    }
}

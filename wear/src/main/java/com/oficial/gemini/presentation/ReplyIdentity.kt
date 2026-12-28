package com.oficial.gemini.presentation

import com.oficial.gemini.agent.RequestSource
import com.oficial.gemini.core.idioma.Idioma
import com.oficial.gemini.core.idioma.tr
import com.oficial.gemini.core.idioma.traducir
import com.oficial.gemini.core.network.GeminiModelPolicy
import com.oficial.gemini.core.proxy.normalizeHomeText

internal fun modelTitle(id: String): String = when (id) {
    "gemini-helium" -> "Gemini Helium"
    else -> id.removePrefix("gemini-").replace("flash-lite", "Flash-Lite")
        .replace("flash", "Flash").replaceFirst("-", " ").let { "Gemini $it" }
}

/** Un mensaje de voz sin transcribir se guarda con un texto de la app, que se traduce; lo demás lo dijeron el usuario o el modelo. */
internal fun ChatMessage.visible() = if (isUser && text in VOICE_MESSAGES) traducir(text) else text

internal fun ChatMessage.author(): String {
    if (isUser) return tr("Tú")
    val device = when (source) {
        RequestSource.PHONE -> tr(" en el teléfono")
        RequestSource.WATCH -> tr(" en el reloj")
        null -> ""
    }
    return when (modelUsed) {
        null -> tr("Asistente")
        "local" -> when (origin.action) {
            "identity" -> tr("Asistente") + tr(" en el reloj")
            "control_home_device" -> "Google Home" + tr(" en el teléfono")
            "poweramp_playlist" -> "Poweramp" + tr(" en el teléfono")
            "control_media" -> tr("Multimedia") + device
            "set_timer" -> tr("Temporizador") + device
            "set_alarm" -> tr("Alarma") + device
            "create_reminder" -> tr("Recordatorio") + device
            else -> tr("Acción") + device
        }
        else -> if (GeminiModelPolicy.isConversationModel(modelUsed)) modelTitle(modelUsed) + device else tr("Asistente") + device
    }
}

private val QUIEN_ES = Regex("(?:who am i (?:talking|speaking|chatting) (?:to|with)|(?:what|which) (?:ai )?model (?:are you(?: using)?|do you use|am i (?:using|talking to|speaking to)|is this))(?: right now| now)?")
private val QUIEN_RESPONDIO = Regex("(?:who|(?:what|which) (?:ai )?model) (?:just )?(?:answered|replied|responded)(?: to)?(?: me| that| my (?:last |previous )?question| the (?:last|previous) question)?(?: just now)?")

internal fun identityAnswer(prompt: String, configured: String, history: List<ChatMessage>): String? {
    val query = normalizeHomeText(prompt).replace(",", "").trim('¿', '?', '.', '!', '¡', ' ')
        .removePrefix("oye ").removePrefix("gemini ").removePrefix("dime ").trimStart('¿')
    val (es, respondio) = if (Idioma.ingles) query.removePrefix("hey ").removePrefix("gemini ").removePrefix("tell me ").let { QUIEN_ES.matches(it) to QUIEN_RESPONDIO.matches(it) }
        else (query in setOf("con quien estoy hablando", "con quien hablo", "que modelo usas", "que modelo estas usando",
            "que modelo estas utilizando", "que modelo de ia estoy usando", "que modelo eres",
            "con que modelo estoy hablando", "con que modelo de ia estoy hablando", "con quien estoy interactuando")) to
            (query in setOf("quien me respondio", "quien me respondio la pregunta anterior", "quien contesto",
                "quien me contesto", "que modelo me respondio", "quien respondio", "quien me acaba de responder"))
    if (!es && !respondio) return null
    val ultima = history.lastOrNull { !it.isUser && it.origin.action != "identity" }?.let { tr("Última respuesta: {0}.", it.author()) } ?: tr("Aún no hay respuestas.")
    return if (es) tr("Soy tu asistente privado. Para preguntas uso {0}. ", modelTitle(configured)) + ultima else ultima
}

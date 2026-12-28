package com.oficial.gemini.agent

import com.oficial.gemini.core.idioma.Idioma
import com.oficial.gemini.core.network.GeminiFunctionCall
import com.oficial.gemini.core.proxy.normalizeHomeText
import org.json.JSONObject

internal const val VOICE_TRANSCRIPT_TOOL = "record_voice_transcript"

/** En estas, «la funda del teléfono» o «al celular» son parte de lo pedido: solo «en mi teléfono» dice dónde hacerlo. */
internal val FREE_TEXT_TOOLS = setOf("create_reminder", "create_calendar_event", "search_places", "start_navigation", "dial_phone")

internal fun spokenTranscript(calls: List<GeminiFunctionCall>): String? =
    calls.firstNotNullOfOrNull { call -> call.arguments.optString("transcript").trim().takeIf { call.name == VOICE_TRANSCRIPT_TOOL && it.isNotEmpty() } }

/** Lo que dijo el usuario. En un turno de audio, el texto del mensaje es una instrucción de la app: vale [transcript], o null si no llegó. */
internal fun saidByUser(content: JSONObject, transcript: String?): String? {
    val parts = content.optJSONArray("parts") ?: return transcript
    val all = (0 until parts.length()).mapNotNull(parts::optJSONObject)
    return if (all.any { it.has("inlineData") }) transcript else all.joinToString(" ") { it.optString("text") }.ifBlank { transcript }
}

/** Explicit user destination wins over missing or contradictory model arguments. Sin saber qué se dijo ([prompt] null) no se corrige nada. */
internal fun constrainToolDestination(name: String, arguments: JSONObject, prompt: String?): FastCommand {
    val normalized = normalizeHomeText(prompt.orEmpty())
    val destinations = if (Idioma.ingles) EnglishCommandRouter.destinations(prompt.orEmpty(), name) else Regex(if (name in FREE_TEXT_TOOLS) "\\b(?:en|desde)\\s+(?:(?:mi|el)\\s+)?(telefono|celular|movil|reloj)\\b" else "\\b(?:en|desde|de|del|a|al)\\s+(?:(?:mi|el)\\s+)?(telefono|celular|movil|reloj)\\b")
        // En un mensaje, lo que va después de «que diga» es su texto, no el lugar donde abrirlo.
        .findAll(if (name == "compose_message") normalized.split(Regex("\\b(?:que|diciendo|con el texto)\\b"), 2).first() else normalized).map { if (it.groupValues[1] == "reloj") "watch" else "phone" }.toSet()
    val args = JSONObject(arguments.toString())
    if (prompt != null && name == "open_google_home" && !normalized.contains("google home"))
        throw AgentException("No confundí la pantalla de inicio con Google Home. Indica qué aplicación quieres abrir y en qué dispositivo.")
    if (name == "control_home_device") return FastCommand(name, args)
    if (destinations.size > 1) throw AgentException("La instrucción menciona teléfono y reloj. Indica en cuál quieres ejecutar esta acción.")
    destinations.singleOrNull()?.let { args.put("device", it) }
    if (name == "control_media" && Regex("\\bpower\\s*amp\\b").containsMatchIn(normalized)) {
        args.put("player", "poweramp")
        if (destinations.isEmpty()) args.put("device", "phone")
    }
    if (name == "open_google_home" && args.optString("device") == "phone")
        return FastCommand("open_app", args.put("app_name", "Google Home"))
    return FastCommand(name, args)
}

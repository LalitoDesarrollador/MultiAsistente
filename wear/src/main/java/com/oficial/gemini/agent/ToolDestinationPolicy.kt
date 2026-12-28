package com.oficial.gemini.agent

import com.oficial.gemini.core.proxy.normalizeHomeText
import org.json.JSONObject

/** Explicit user destination wins over missing or contradictory model arguments. */
internal fun constrainToolDestination(name: String, arguments: JSONObject, prompt: String): FastCommand {
    val normalized = normalizeHomeText(prompt)
    val destinations = Regex("\\b(?:en|de|del|a|al)\\s+(?:(?:mi|el)\\s+)?(telefono|celular|movil|reloj)\\b")
        .findAll(normalized).map { if (it.groupValues[1] == "reloj") "watch" else "phone" }.toSet()
    val args = JSONObject(arguments.toString())
    if (name == "open_google_home" && !normalized.contains("google home"))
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

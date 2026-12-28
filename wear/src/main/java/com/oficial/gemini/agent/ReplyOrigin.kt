package com.oficial.gemini.agent

// Derived from the executed tool, never from generated text.
data class ReplyOrigin(val action: String? = null)

internal fun FastCommand.destination(): RequestSource {
    val phone = when (toolName) {
        "control_home_device", "poweramp_playlist" -> true
        "control_media" -> arguments.optString("device").ifBlank {
            if (arguments.optString("action") in setOf("volume_up", "volume_down", "set_volume")) "watch" else "phone"
        } == "phone"
        "create_calendar_event", "create_reminder", "dial_phone", "compose_message",
        "open_app", "search_places", "start_navigation" -> arguments.optString("device").equals("phone", true)
        else -> false
    }
    return if (phone) RequestSource.PHONE else RequestSource.WATCH
}

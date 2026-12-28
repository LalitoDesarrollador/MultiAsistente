package com.oficial.gemini.presentation

internal enum class GenerationRoute { WATCH, PHONE, OFFLINE }
internal data class AutomaticChoice(val mode: VoiceInputMode, val generation: GenerationRoute,
    val phoneNode: String? = null, val reason: String) {
    val label: String get() = when {
        mode == VoiceInputMode.TRANSCRIBE_LIVE && phoneNode != null -> "Automático · Live por teléfono"
        mode == VoiceInputMode.TRANSCRIBE_LIVE -> "Automático · Live por reloj"
        generation == GenerationRoute.OFFLINE -> "Automático · Gboard / comandos locales"
        else -> "Automático · Gboard de respaldo"
    }
}

internal object AutomaticInputPolicy {
    fun choose(watchOnline: Boolean, watchKey: Boolean, phone: PhoneInternet,
        watchLiveAllowed: Boolean = true, phoneLiveAllowed: Boolean = true): AutomaticChoice {
        val generation = when {
            watchOnline && watchKey -> GenerationRoute.WATCH
            phone.online && phone.hasKey -> GenerationRoute.PHONE
            else -> GenerationRoute.OFFLINE
        }
        if (watchOnline && watchKey && watchLiveAllowed)
            return AutomaticChoice(VoiceInputMode.TRANSCRIBE_LIVE, generation, reason = "watch_validated")
        if (phone.online && phone.hasKey && phone.live && phone.node != null && phoneLiveAllowed)
            return AutomaticChoice(VoiceInputMode.TRANSCRIBE_LIVE, generation, phone.node, "phone_validated")
        return AutomaticChoice(VoiceInputMode.FAST_SYSTEM, generation, reason = if (generation == GenerationRoute.OFFLINE)
            "no_available_internet_or_key" else "live_cooling_down")
    }
}

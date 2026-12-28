package com.oficial.gemini.presentation

enum class VoiceInputMode(val storedValue: String) {
    FAST_SYSTEM("fast_system"),
    HANDS_FREE("hands_free"),
    TRANSCRIBE_LIVE("transcribe_live");

    fun next(): VoiceInputMode = entries[(ordinal + 1) % entries.size]
    val label: String get() = when (this) {
        FAST_SYSTEM -> "rápida con Gboard"
        HANDS_FREE -> "manos libres"
        TRANSCRIBE_LIVE -> "Transcribe Live"
    }

    companion object {
        fun fromStoredValue(value: String?): VoiceInputMode =
            values().firstOrNull { it.storedValue == value } ?: FAST_SYSTEM
    }
}

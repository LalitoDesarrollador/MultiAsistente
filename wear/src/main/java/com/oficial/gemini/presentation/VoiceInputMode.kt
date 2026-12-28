package com.oficial.gemini.presentation

enum class VoiceInputMode(val storedValue: String) {
    FAST_SYSTEM("fast_system"),
    HANDS_FREE("hands_free"),
    TRANSCRIBE_LIVE("transcribe_live");

    companion object {
        fun fromStoredValue(value: String?): VoiceInputMode =
            values().firstOrNull { it.storedValue == value } ?: FAST_SYSTEM
    }
}

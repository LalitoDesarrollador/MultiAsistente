package com.oficial.gemini.presentation

internal fun shouldAnimateVoiceOrb(resumed: Boolean, systemDictationInFlight: Boolean): Boolean =
    resumed && !systemDictationInFlight

/** The recognizer's return is not a new user visit. No fixed sleep is needed. */
internal class DictationAutoStartGate(initiallyReturning: Boolean = false) {
    var returningFromDictation = initiallyReturning
        private set
    fun launched() { returningFromDictation = true }
    fun launchFailed() { returningFromDictation = false }
    fun shouldStartOnResume(): Boolean {
        if (!returningFromDictation) return true
        returningFromDictation = false
        return false
    }
}

/** Kept by the ViewModel so recomposition/recreation cannot replay an old reply. */
internal class AutomaticSpeechGate {
    private var consumedId: String? = null
    fun consume(id: String): Boolean {
        if (consumedId == id) return false
        consumedId = id
        return true
    }
}

/** A completion is consumed once, including when it happened outside the chat. */
internal class LiveContinuationGate(private var consumed: Long) {
    fun consume(token: Long, live: Boolean, resumed: Boolean, busy: Boolean): Boolean {
        if (token <= consumed) return false
        consumed = token
        return live && resumed && !busy
    }
}

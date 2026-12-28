package com.oficial.gemini.presentation

/** Main-thread session generation: late results cannot repopulate a cleared chat. */
internal class TurnSession {
    var current: Long = 0L
        private set

    fun invalidate() { current += 1 }
    fun accepts(generation: Long): Boolean = generation == current
}

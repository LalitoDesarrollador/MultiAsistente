package com.oficial.gemini.presentation

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceInputModeTest {
    @Test
    fun missingPreferenceDefaultsToFastSystemDictation() {
        assertEquals(VoiceInputMode.FAST_SYSTEM, VoiceInputMode.fromStoredValue(null))
    }

    @Test
    fun storedHandsFreePreferenceIsRestored() {
        assertEquals(
            VoiceInputMode.HANDS_FREE,
            VoiceInputMode.fromStoredValue(VoiceInputMode.HANDS_FREE.storedValue)
        )
    }
}

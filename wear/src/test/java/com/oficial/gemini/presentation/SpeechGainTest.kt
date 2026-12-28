package com.oficial.gemini.presentation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechGainTest {
    @Test
    fun gainUsesDecibelsOnlyAboveOneHundredPercent() {
        assertEquals(0, speechGainMillibels(0.5f))
        assertEquals(0, speechGainMillibels(1.0f))
        assertTrue(speechGainMillibels(2.0f) in 600..605)
        assertTrue(speechGainMillibels(4.0f) in 1_200..1_210)
    }
}

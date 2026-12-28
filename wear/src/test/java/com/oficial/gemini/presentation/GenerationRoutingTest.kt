package com.oficial.gemini.presentation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GenerationRoutingTest {
    @Test
    fun phonePreferenceIsIndependentOfVoiceInputMode() {
        assertFalse(shouldUsePhoneForGeneration(false, false, true))
        assertTrue(shouldUsePhoneForGeneration(true, false, true))
        assertFalse(shouldUsePhoneForGeneration(false, true, true))
        assertTrue(shouldUsePhoneForGeneration(true, true, true))
    }

    @Test
    fun missingWatchKeyUsesPhoneAsAutomaticFallback() {
        assertTrue(shouldUsePhoneForGeneration(false, false, false))
        assertTrue(shouldUsePhoneForGeneration(false, true, false))
    }
}

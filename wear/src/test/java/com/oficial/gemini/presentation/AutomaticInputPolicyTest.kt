package com.oficial.gemini.presentation

import org.junit.Assert.*
import org.junit.Test

class AutomaticInputPolicyTest {
    private val phone = PhoneInternet("phone", true, true, true)
    @Test fun validatedWatchWinsWithoutBluetoothHop() {
        val choice = AutomaticInputPolicy.choose(true, true, phone)
        assertEquals(VoiceInputMode.TRANSCRIBE_LIVE, choice.mode)
        assertNull(choice.phoneNode)
        assertEquals(GenerationRoute.WATCH, choice.generation)
    }
    @Test fun phoneCanKeepLiveWhenWatchHasNoInternet() {
        val choice = AutomaticInputPolicy.choose(false, true, phone)
        assertEquals("phone", choice.phoneNode)
        assertEquals(GenerationRoute.PHONE, choice.generation)
    }
    @Test fun neitherNetworkMeansGboardAndNoRemoteGeneration() {
        val choice = AutomaticInputPolicy.choose(false, true, PhoneInternet())
        assertEquals(VoiceInputMode.FAST_SYSTEM, choice.mode)
        assertEquals(GenerationRoute.OFFLINE, choice.generation)
    }
    @Test fun liveFailureDoesNotDisableOnlineText() {
        val choice = AutomaticInputPolicy.choose(true, true, PhoneInternet(), false)
        assertEquals(VoiceInputMode.FAST_SYSTEM, choice.mode)
        assertEquals(GenerationRoute.WATCH, choice.generation)
    }
    @Test fun missingKeyDoesNotSelectUnusableLive() {
        assertEquals(VoiceInputMode.FAST_SYSTEM, AutomaticInputPolicy.choose(true, false, PhoneInternet()).mode)
        assertEquals("phone", AutomaticInputPolicy.choose(true, false, phone).phoneNode)
    }
    @Test fun phoneWithoutLiveStillSupportsText() {
        val choice = AutomaticInputPolicy.choose(false, true, phone.copy(live = false))
        assertEquals(VoiceInputMode.FAST_SYSTEM, choice.mode)
        assertEquals(GenerationRoute.PHONE, choice.generation)
    }
    @Test fun recoverySelectsLiveAgain() {
        assertEquals(VoiceInputMode.FAST_SYSTEM, AutomaticInputPolicy.choose(false, true, PhoneInternet()).mode)
        assertEquals(VoiceInputMode.TRANSCRIBE_LIVE, AutomaticInputPolicy.choose(true, true, PhoneInternet()).mode)
    }
}

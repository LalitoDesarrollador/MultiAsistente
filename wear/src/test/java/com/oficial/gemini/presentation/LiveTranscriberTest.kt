package com.oficial.gemini.presentation

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class LiveTranscriberTest {
    @Test fun ignoresPartialTranscripts() {
        assertNull(liveFinalTranscript(JSONObject("""{"serverContent":{"interimInputTranscription":{"text":"enciende"}}}""")))
    }
    @Test fun acceptsOnlyNonemptyFinalText() {
        assertEquals("hola", liveFinalTranscript(JSONObject("""{"serverContent":{"inputTranscription":{"text":" hola "}}}""")))
        assertNull(liveFinalTranscript(JSONObject("""{"serverContent":{"inputTranscription":{"text":" "}}}""")))
    }
    @Test fun thirdModePreservesOldModes() {
        assertEquals(VoiceInputMode.HANDS_FREE, VoiceInputMode.FAST_SYSTEM.next())
        assertEquals(VoiceInputMode.TRANSCRIBE_LIVE, VoiceInputMode.HANDS_FREE.next())
        assertEquals(VoiceInputMode.FAST_SYSTEM, VoiceInputMode.TRANSCRIBE_LIVE.next())
        assertEquals(VoiceInputMode.TRANSCRIBE_LIVE, VoiceInputMode.fromStoredValue("transcribe_live"))
    }
    @Test fun configIsTranscriptionOnly() {
        val setup = liveSetup().getJSONObject("setup")
        assertEquals("models/gemini-transcribe-live-1", setup.getString("model"))
        assertFalse(setup.has("tools"))
        assertEquals("TEXT", setup.getJSONObject("generationConfig").getJSONArray("responseModalities").getString(0))
    }
}

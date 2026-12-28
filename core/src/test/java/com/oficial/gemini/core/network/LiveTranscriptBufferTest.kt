package com.oficial.gemini.core.network

import org.junit.Assert.*
import org.junit.Test

class LiveTranscriptBufferTest {
    @Test fun neverDispatchBeforeMicrophoneEndsAndKeepsDestination() {
        val buffer = LiveTranscriptBuffer()
        assertNull(buffer.accept("Abre WhatsApp"))
        buffer.endAudio()
        assertEquals("Abre WhatsApp en mi teléfono", buffer.accept("en mi teléfono"))
    }
    @Test fun normalSingleFinalRequiresNoExtraDelay() {
        val buffer = LiveTranscriptBuffer()
        buffer.endAudio()
        assertEquals("hola", buffer.accept("hola"))
    }
    @Test(expected = IllegalArgumentException::class) fun memoryIsBounded() {
        LiveTranscriptBuffer().accept("x".repeat(8001))
    }
}

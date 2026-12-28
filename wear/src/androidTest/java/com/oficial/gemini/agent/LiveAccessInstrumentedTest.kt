package com.oficial.gemini.agent

import androidx.test.platform.app.InstrumentationRegistry
import com.oficial.gemini.presentation.LiveTranscriber
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class LiveAccessInstrumentedTest {
    @Test fun realSetupWithoutMicrophoneOrActions() = runBlocking {
        assertEquals("ready", LiveTranscriber.transcribe(InstrumentationRegistry.getInstrumentation().targetContext,
            onStage = { _, _ -> }, onLevel = {}, probeOnly = true))
    }
}

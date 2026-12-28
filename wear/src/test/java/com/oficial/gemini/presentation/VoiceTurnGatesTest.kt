package com.oficial.gemini.presentation

import org.junit.Assert.*
import org.junit.Test

class VoiceTurnGatesTest {
    @org.junit.Test fun liveContinuesOnceAndOnlyInForeground() {
        val gate = LiveContinuationGate(0)
        org.junit.Assert.assertTrue(gate.consume(1, true, true, false))
        org.junit.Assert.assertFalse(gate.consume(1, true, true, false))
        org.junit.Assert.assertFalse(gate.consume(2, true, false, false))
        org.junit.Assert.assertFalse(gate.consume(2, true, true, false))
        org.junit.Assert.assertFalse(gate.consume(3, false, true, false))
        org.junit.Assert.assertFalse(gate.consume(4, true, true, true))
        org.junit.Assert.assertTrue(gate.consume(5, true, true, false))
    }
    @org.junit.Test fun returningToChatDoesNotReplayOldSpeechCompletion() {
        org.junit.Assert.assertFalse(LiveContinuationGate(8).consume(8, true, true, false))
    }
    @Test fun recreationPreservesRecognizerReturnSuppression() {
        val gate = DictationAutoStartGate()
        gate.launched()
        val restored = DictationAutoStartGate(gate.returningFromDictation)
        assertFalse(restored.shouldStartOnResume())
        assertTrue(restored.shouldStartOnResume())
    }
    @Test fun orbDoesNotAnimateDuringGboardOrOutsideForeground() {
        assertTrue(shouldAnimateVoiceOrb(true, false))
        assertFalse(shouldAnimateVoiceOrb(true, true))
        assertFalse(shouldAnimateVoiceOrb(false, false))
        assertFalse(shouldAnimateVoiceOrb(false, true))
    }
    @Test fun dictationReturnDoesNotOpenAnotherDictationButNextVisitDoes() {
        val gate = DictationAutoStartGate()
        assertTrue(gate.shouldStartOnResume())
        gate.launched()
        assertFalse(gate.shouldStartOnResume())
        assertTrue(gate.shouldStartOnResume())
    }

    @Test fun failedLaunchDoesNotSuppressNextVisit() {
        val gate = DictationAutoStartGate()
        gate.launched()
        gate.launchFailed()
        assertTrue(gate.shouldStartOnResume())
    }

    @Test fun automaticSpeechPlaysEachTurnOnceEvenWithIdenticalText() {
        val gate = AutomaticSpeechGate()
        val first = GeminiUiState.Success("Listo")
        val second = GeminiUiState.Success("Listo")
        assertTrue(gate.consume(first.id))
        assertFalse(gate.consume(first.id))
        assertTrue(gate.consume(second.id))
        assertFalse(gate.consume(second.id))
    }
}

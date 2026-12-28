package com.oficial.gemini.presentation

import org.junit.Assert.*
import org.junit.Test

class RecordedAudioTailTest {
    @Test fun retainsQuarterSecondAfterSpeech() {
        val pcm = ByteArray(64_000) { (it % 127).toByte() }
        assertArrayEquals(pcm.copyOf(48_000), trimRecordedTail(pcm, 750))
    }
    @Test fun leavesShortOrMissingQuietUnchanged() {
        val pcm = ByteArray(3200)
        listOf(-1L, 0L, 100L, 250L).forEach { assertSame(pcm, trimRecordedTail(pcm, it)) }
    }
    @Test fun boundsInvalidDurations() {
        assertEquals(0, trimRecordedTail(ByteArray(3200), Long.MAX_VALUE).size)
    }
}

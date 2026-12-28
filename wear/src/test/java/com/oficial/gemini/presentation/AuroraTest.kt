package com.oficial.gemini.presentation
import org.json.*
import org.junit.Assert.*
import org.junit.Test

class AuroraTest {
    @Test fun logLimitsAndUnicode() {
        val log = BoundedLog(JSONArray())
        repeat(300) { log.append(JSONObject().put("text", "á".repeat(500)).put("i", it)) }
        val raw = log.json()
        assertTrue(raw.toByteArray().size <= 48000)
        val events = JSONArray(raw)
        assertTrue(events.length() in 1..160)
        assertEquals(299, events.getJSONObject(events.length()-1).getInt("i"))
    }
    @Test fun noSwitchAfterOneSlowTurn() {
        val latency = LiveLatency()
        assertFalse(latency.slow(3000))
        assertFalse(latency.slow(900))
        assertFalse(latency.slow(3100))
        assertTrue(latency.slow(3000))
        latency.reset()
        assertFalse(latency.preferAlternative)
    }
    @Test fun monthlyEquivalent() {
        assertEquals(1.245, approximateUsd(4500000, 1800000, 90000), 0.00001)
    }
}

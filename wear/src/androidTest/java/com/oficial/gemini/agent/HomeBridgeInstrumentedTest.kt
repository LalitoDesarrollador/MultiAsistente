package com.oficial.gemini.agent

import android.os.Bundle
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Real watch -> phone -> watch transport. Invalid input MUST fail before any Home API action. */
class HomeBridgeInstrumentedTest {
    @Test fun phoneRejectsInvalidCommandAndReturnsResponseWithoutPhysicalAction() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val start = SystemClock.elapsedRealtime()
        val result = PhoneActionClient(instrumentation.targetContext).execute("home_control", JSONObject())
        val duration = SystemClock.elapsedRealtime() - start
        instrumentation.sendStatus(0, Bundle().apply { putString("stream", "HOME_BRIDGE roundTripMs=$duration\n") })
        assertEquals("error", result.optString("status"))
        assertEquals("Indica un dispositivo y un color o porcentaje válido de 0 a 100.", result.optString("message"))
        assertTrue("Bounded transport", duration < 12_500)
    }
}

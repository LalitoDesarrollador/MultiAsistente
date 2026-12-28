package com.oficial.gemini.agent

import android.app.Application
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneDestinationSafetyTest {
    @Test fun phoneVolumeRequestNeverTouchesWatchAudio() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        val audio = app.getSystemService(android.media.AudioManager::class.java)
        val before = audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
        val constrained = constrainToolDestination("control_media", JSONObject().put("action", "invalid_action"),
            "Sube el volumen de mi teléfono al 50%.")
        assertEquals("phone", constrained.arguments.getString("device"))
        val result = WearToolRegistry(app).execute(constrained.toolName, constrained.arguments)
        assertEquals("error", result.getString("status"))
        assertEquals(before, audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC))
    }
}

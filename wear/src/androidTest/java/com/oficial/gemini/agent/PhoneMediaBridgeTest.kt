package com.oficial.gemini.agent

import android.app.Application
import android.os.Bundle
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class PhoneMediaBridgeTest {
    /** Explicit run only, after externally muting the phone; leaves playback paused. */
    @Test fun playbackThroughRealPhoneService() {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("allowPlayback") == "true")
        val inst = InstrumentationRegistry.getInstrumentation()
        val registry = WearToolRegistry(inst.targetContext.applicationContext as Application)
        try {
            val command = FastCommandRouter.route("reproduce la playlist Concentración en mi teléfono")!!
            val start = SystemClock.elapsedRealtime()
            val result = registry.execute(command.toolName, command.arguments)
            assertEquals(result.toString(), "ok", result.optString("status"))
            inst.sendStatus(0, Bundle().apply { putString("stream", "PHONE_PLAYLIST_PLAY elapsedMs=${SystemClock.elapsedRealtime() - start}\n") })
            Thread.sleep(8000)
        } finally {
            val pause = FastCommandRouter.route("pausa en Poweramp en mi teléfono")!!
            assertEquals("ok", registry.execute(pause.toolName, pause.arguments).optString("status"))
        }
    }

    @Test fun watchResolvesRealPhonePlaylistWithoutPlayback() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val registry = WearToolRegistry(inst.targetContext.applicationContext as Application)
        val command = FastCommandRouter.route("muestra mis playlists")!!
        command.arguments.put("playlist_name", "Favoritas")
        val start = SystemClock.elapsedRealtime()
        val result = registry.execute(command.toolName, command.arguments)
        assertEquals(result.toString(), "ok", result.optString("status"))
        assertTrue(result.optString("message").contains("Favoritas"))
        inst.sendStatus(0, Bundle().apply { putString("stream", "PHONE_PLAYLIST_BRIDGE elapsedMs=${SystemClock.elapsedRealtime() - start}\n") })
    }
}

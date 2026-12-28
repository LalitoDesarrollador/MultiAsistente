package com.oficial.gemini

import android.content.ComponentName
import android.media.AudioManager
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import com.oficial.gemini.media.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/** Explicit manual run only. Uses real Poweramp, mutes temporarily and leaves playback paused. */
class PowerampPlaybackTest {
    @Test fun realPlaylistAndAllPhoneControls() {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("allowPlayback") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val handler = Handler(Looper.getMainLooper())
        val connected = CompletableFuture<MediaController>()
        val service = context.packageManager.resolveService(android.content.Intent("android.media.browse.MediaBrowserService").setPackage(PowerampCatalog.PACKAGE), 0)!!.serviceInfo
        lateinit var browser: MediaBrowser
        handler.post {
            browser = MediaBrowser(context, ComponentName(service.packageName, service.name), object : MediaBrowser.ConnectionCallback() {
                override fun onConnected() { connected.complete(MediaController(context, browser.sessionToken)) }
                override fun onConnectionFailed() { connected.completeExceptionally(IllegalStateException("Poweramp browser refused")) }
            }, null)
            browser.connect()
        }
        val audio = context.getSystemService(AudioManager::class.java)
        val volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        var playbackTestStarted = false
        try {
            val controller = connected.get(5, TimeUnit.SECONDS)
            assertTrue("Do not interrupt existing playback", controller.playbackState?.state != PlaybackState.STATE_PLAYING)
            playbackTestStarted = true
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
            fun execute(action: String, player: String = "poweramp") {
                val result = PhoneMediaExecutor.execute(context, JSONObject().put("action", action).put("player", player))
                assertEquals(result.toString(), "ok", result.optString("status"))
            }
            fun awaitState(expected: Int) {
                val end = SystemClock.elapsedRealtime() + 3500
                while (controller.playbackState?.state != expected && SystemClock.elapsedRealtime() < end) Thread.sleep(40)
                assertEquals(expected, controller.playbackState?.state)
            }
            val playlist = PhoneMediaExecutor.playlist(context, JSONObject().put("action", "play").put("playlist_name", "Concentración"))
            assertEquals(playlist.toString(), "ok", playlist.optString("status"))
            awaitState(PlaybackState.STATE_PLAYING)
            val metadataEnd = SystemClock.elapsedRealtime() + 2500
            while (controller.metadata?.description?.title == null && SystemClock.elapsedRealtime() < metadataEnd) Thread.sleep(40)
            val first = controller.metadata?.description?.title?.toString()
            assertNotNull(first)
            execute("pause"); awaitState(PlaybackState.STATE_PAUSED)
            execute("play"); awaitState(PlaybackState.STATE_PLAYING)
            execute("next")
            val end = SystemClock.elapsedRealtime() + 3500
            while (controller.metadata?.description?.title?.toString() == first && SystemClock.elapsedRealtime() < end) Thread.sleep(40)
            assertNotEquals(first, controller.metadata?.description?.title?.toString())
            execute("previous"); Thread.sleep(350)
            execute("play_pause"); awaitState(PlaybackState.STATE_PAUSED)
            execute("play", "active"); awaitState(PlaybackState.STATE_PLAYING)
            execute("pause", "active"); awaitState(PlaybackState.STATE_PAUSED)
            execute("volume_up")
            assertTrue(audio.getStreamVolume(AudioManager.STREAM_MUSIC) > 0)
            execute("volume_down")
            assertEquals(0, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
            assertEquals("ok", PhoneMediaExecutor.execute(context, JSONObject().put("action", "set_volume").put("percent", 0)).optString("status"))
            assertEquals("error", PhoneMediaExecutor.execute(context, JSONObject().put("action", "set_volume").put("percent", 101)).optString("status"))
            assertEquals("error", PhoneMediaExecutor.execute(context, JSONObject().put("action", "invalid")).optString("status"))
            execute("stop")
        } finally {
            if (playbackTestStarted) {
                PhoneMediaExecutor.execute(context, JSONObject().put("action", "pause").put("player", "poweramp"))
                Thread.sleep(300)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0)
            }
            handler.post { browser.disconnect() }
        }
    }
}

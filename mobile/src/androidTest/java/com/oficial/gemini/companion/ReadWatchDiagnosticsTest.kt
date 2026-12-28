package com.oficial.gemini.companion

import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** Read-only export explicitly requested for the current diagnosis. */
class ReadWatchDiagnosticsTest {
    @Test fun readWithoutChangingSettings() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val data = WatchCompanionClient(instrumentation.targetContext).loadDiagnostics()
        val events = data.optJSONArray("events") ?: error("No events")
        for (index in 0 until events.length()) instrumentation.sendStatus(0, Bundle().apply {
            putString("stream", "WATCH_EVENT ${events.getJSONObject(index)}\n")
        })
    }
}

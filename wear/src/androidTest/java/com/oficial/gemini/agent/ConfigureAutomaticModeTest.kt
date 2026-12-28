package com.oficial.gemini.agent

import androidx.test.platform.app.InstrumentationRegistry
import com.oficial.gemini.presentation.WatchSettingsStore
import com.oficial.gemini.core.proxy.CompanionProtocol
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Explicit deployment step: enable the requested master switch, preserving every manual setting. */
class ConfigureAutomaticModeTest {
    @Test fun enableAutomaticWithoutChangingManualChoices() {
        val store = WatchSettingsStore(InstrumentationRegistry.getInstrumentation().targetContext)
        val before = store.load()
        store.applyJson(JSONObject().put(CompanionProtocol.SETTING_AUTOMATIC_MODE, true))
        val after = store.load()
        assertTrue(after.automaticMode)
        assertEquals(before.voiceInputMode, after.voiceInputMode)
        assertEquals(before.usePhoneForGemini, after.usePhoneForGemini)
        assertEquals(before.manualModel, after.manualModel)
    }
}

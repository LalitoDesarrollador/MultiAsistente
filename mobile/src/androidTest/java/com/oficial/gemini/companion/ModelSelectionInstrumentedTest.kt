package com.oficial.gemini.companion

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.oficial.gemini.core.network.GeminiModelCatalog
import com.oficial.gemini.core.network.GeminiModelPolicy
import com.oficial.gemini.core.security.ApiKeyStore
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ModelSelectionInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun catalogIsFetchedWithThePhonesStoredKey() {
        val models = GeminiModelCatalog.fetch(ApiKeyStore(context).load().orEmpty())
        assertTrue("No conversation models returned", models.isNotEmpty())
        assertTrue(models.any { it.id == GeminiModelPolicy.PRIMARY })
        assertTrue(models.any { it.id == GeminiModelPolicy.FALLBACK })
    }
}

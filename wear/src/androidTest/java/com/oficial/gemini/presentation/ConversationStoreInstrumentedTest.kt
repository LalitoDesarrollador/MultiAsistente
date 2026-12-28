package com.oficial.gemini.presentation

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.oficial.gemini.core.network.GeminiProtocol
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConversationStoreInstrumentedTest {
    private val store by lazy {
        ConversationStore(
            InstrumentationRegistry.getInstrumentation().targetContext,
            preferencesName = "gemini_conversation_instrumented_test"
        )
    }

    @After
    fun cleanUp() {
        store.clear()
    }

    @Test
    fun inactivityUnderThirtyMinutesKeepsStoredConversation() {
        store.save(
            modelHistory = listOf(GeminiProtocol.userTextContent("contexto")),
            chatMessages = listOf(ChatMessage("contexto", isUser = true))
        )
        store.markInactive(nowMillis = 1_000L)

        assertFalse(store.resumeAfterInactivity(nowMillis = 1_800_999L))
        assertTrue(store.load(nowMillis = 1_801_000L).modelHistory.isNotEmpty())
    }

    @Test
    fun thirtyMinutesInactivityDeletesStoredConversation() {
        store.save(
            modelHistory = listOf(GeminiProtocol.userTextContent("contexto")),
            chatMessages = listOf(ChatMessage("contexto", isUser = true))
        )
        store.markInactive(nowMillis = 1_000L)

        assertTrue(store.resumeAfterInactivity(nowMillis = 1_801_000L))
        assertTrue(store.load(nowMillis = 1_801_000L).modelHistory.isEmpty())
    }
}

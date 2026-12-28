package com.oficial.gemini.presentation

import com.oficial.gemini.agent.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ReplyIdentityTest {
    private val answer = ChatMessage("Soy otro modelo", false, "gemini-3.1-flash-lite", RequestSource.PHONE)
    @Test fun modelAndRouteNotDeducedFromProse() {
        assertEquals("Gemini 3.1 Flash-Lite en el teléfono", answer.author())
        assertEquals("Gemini Helium en el reloj",answer.copy(modelUsed="gemini-helium",source=RequestSource.WATCH).author())
        assertEquals("Tú",answer.copy(isUser=true).author())
    }
    @Test fun identityQueriesDistinguishPreferenceAndLastReply() {
        val earlier = listOf(answer, ChatMessage("Otra", false, "local", origin=ReplyOrigin(action="identity")))
        val text = identityAnswer("¿Con quién estoy hablando?", "gemini-helium", earlier)!!
        assertTrue("Gemini Helium" in text && answer.author() in text)
        assertTrue(answer.author() in identityAnswer("¿Quién me respondió?", "gemini-helium", earlier)!!)
        assertNull(identityAnswer("¿Qué modelo de reloj me recomiendas?", "gemini-helium", earlier))
    }
    @Test fun actionIdentitySurvivesRestoration() {
        val msg = answer.copy(modelUsed = "local", origin = ReplyOrigin("poweramp_playlist"))
        val restored = ConversationSnapshotCodec.decode(ConversationSnapshotCodec.encode(emptyList(), listOf(msg)))
        assertEquals("Poweramp en el teléfono", restored.chatMessages.single().author())
    }
    @Test fun toolsUseActualDefaults() {
        assertEquals(RequestSource.PHONE, FastCommand("control_home_device").destination())
        assertEquals(RequestSource.PHONE, FastCommand("poweramp_playlist").destination())
        assertEquals(RequestSource.PHONE, FastCommand("control_media",JSONObject().put("action","play")).destination())
        assertEquals(RequestSource.WATCH, FastCommand("control_media",JSONObject().put("action","volume_up")).destination())
        assertEquals(RequestSource.WATCH, FastCommand("set_timer").destination())
    }
}

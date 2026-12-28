package com.oficial.gemini.presentation

import com.oficial.gemini.agent.RequestSource
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationStoreTest {
    @Test fun repeatedRepliesKeepDistinctScrollKeysAfterHistoryReachesLimit() {
        val first = List(20) { ChatMessage("Listo", false) }
        val next = (first + ChatMessage("Listo", false)).takeLast(20)
        assertEquals(first.size, next.size)
        assertTrue(first.last().id != next.last().id)
        val restored = ConversationSnapshotCodec.decode(ConversationSnapshotCodec.encode(emptyList(), next))
        assertEquals(next.last().id, restored.chatMessages.last().id)
    }
    @Test
    fun snapshotRoundTripPreservesModelContextAndVisibleChat() {
        val modelHistory = listOf(
            content("user", "Mi color favorito es verde."),
            content("model", "Lo recordaré.")
        )
        val messages = listOf(
            ChatMessage("Mi color favorito es verde.", isUser = true),
            ChatMessage(
                "Lo recordaré.",
                isUser = false,
                modelUsed = "gemini-test",
                source = RequestSource.WATCH
            )
        )

        val restored = ConversationSnapshotCodec.decode(
            ConversationSnapshotCodec.encode(modelHistory, messages)
        )

        assertEquals(2, restored.modelHistory.size)
        assertEquals("Mi color favorito es verde.", firstText(restored.modelHistory.first()))
        assertEquals(messages, restored.chatMessages)
    }

    @Test
    fun snapshotKeepsOnlyBoundedRecentHistory() {
        val modelHistory = (0 until 26).map { content("user", "modelo-$it") }
        val messages = (0 until 25).map { ChatMessage("visible-$it", isUser = true) }

        val restored = ConversationSnapshotCodec.decode(
            ConversationSnapshotCodec.encode(modelHistory, messages)
        )

        assertEquals(20, restored.modelHistory.size)
        assertEquals("modelo-6", firstText(restored.modelHistory.first()))
        assertEquals(20, restored.chatMessages.size)
        assertEquals("visible-5", restored.chatMessages.first().text)
    }

    @Test
    fun mathResultSurvivesFourFollowingExchangesAndReload() {
        val history = listOf(content("user", "Cuánto es 12 por 12"), content("model", "144")) +
            (1..4).flatMap { listOf(content("user", "Pregunta $it"), content("model", "Respuesta $it")) }
        val restored = ConversationSnapshotCodec.decode(ConversationSnapshotCodec.encode(history, emptyList()))
        assertEquals(10, restored.modelHistory.size)
        assertEquals("144", firstText(restored.modelHistory[1]))
    }

    @Test
    fun corruptedSnapshotFallsBackToEmptyConversation() {
        val restored = ConversationSnapshotCodec.decode("not-json")

        assertTrue(restored.modelHistory.isEmpty())
        assertTrue(restored.chatMessages.isEmpty())
    }

    @Test
    fun inactiveSessionExpiresAtThirtyMinutesWithoutBackgroundTimer() {
        val inactiveAt = 1_000L

        assertTrue(
            !ConversationSessionPolicy.shouldExpire(inactiveAt, inactiveAt + 1_799_999L)
        )
        assertTrue(
            ConversationSessionPolicy.shouldExpire(inactiveAt, inactiveAt + 1_800_000L)
        )
    }

    @Test
    fun missingOrInvalidInactiveMarkerDoesNotDiscardConversation() {
        assertTrue(!ConversationSessionPolicy.shouldExpire(0L, 100_000L))
        assertTrue(!ConversationSessionPolicy.shouldExpire(100_000L, 99_000L))
    }

    private fun content(role: String, text: String): JSONObject = JSONObject()
        .put("role", role)
        .put("parts", JSONArray().put(JSONObject().put("text", text)))

    private fun firstText(content: JSONObject): String =
        content.getJSONArray("parts").getJSONObject(0).getString("text")
}

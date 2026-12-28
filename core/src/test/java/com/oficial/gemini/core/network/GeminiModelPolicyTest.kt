package com.oficial.gemini.core.network

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class GeminiModelPolicyTest {
    @Test fun automaticChainNeverEscalatesToFullFlash() {
        assertEquals(listOf("gemini-3.5-flash-lite", "gemini-3.1-flash-lite"), GeminiModelPolicy.automaticAt(java.time.Instant.EPOCH))
        assertEquals(listOf(GeminiModelPolicy.PRIMARY), GeminiModelPolicy.automaticAt(java.time.Instant.parse("2027-05-07T00:00:00Z")))
        assertEquals(GeminiModelPolicy.automaticChain, GeminiModelPolicy.chain(null))
    }

    @Test fun manualSelectionNeverAddsAnAutomaticBackup() {
        listOf("gemini-3.6-flash", "gemini-3.7-flash", "gemini-3.8-flash").forEach {
            assertEquals(listOf(it), GeminiModelPolicy.chain(it))
        }
        assertEquals("LOW", GeminiModelPolicy.thinkingLevel("gemini-3.8-flash"))
        assertNull(GeminiModelPolicy.thinkingLevel("gemini-9-flash"))
    }

    @Test fun unsafeNamesAndSpecializedModelsAreRejected() {
        listOf("../other", "gemini-3.5-transcribe", "gemini-live", "gemini-3.1-flash-image", "gemini-tts", "gemini-x?key=abc")
            .forEach { assertFalse(it, GeminiModelPolicy.isConversationModel(it)) }
    }

    @Test fun catalogFollowsPaginationFiltersAndDeduplicates() {
        val tokens = mutableListOf<String?>()
        val models = GeminiModelCatalog.readAllPages { token ->
            tokens.add(token)
            if (token == null) JSONObject("""{"models":[
                {"name":"models/gemini-3.5-flash-lite","supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemini-3.5-transcribe","supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemini-embedding","supportedGenerationMethods":["embedContent"]}
            ],"nextPageToken":"next"}""") else JSONObject("""{"models":[
                {"name":"models/gemini-3.5-flash-lite","supportedGenerationMethods":["generateContent"]},
                {"name":"models/gemini-3.8-flash","supportedGenerationMethods":["generateContent"],"displayName":"Flash 3.8"}
            ]}""")
        }
        assertEquals(listOf(null, "next"), tokens)
        assertEquals(2, models.size)
        assertEquals("Flash 3.8", models.last().displayName)
    }

    @Test(expected = IllegalStateException::class)
    fun repeatedPaginationIsRejectedInsteadOfLooping() {
        GeminiModelCatalog.readAllPages { JSONObject("""{"nextPageToken":"same"}""") }
    }
}

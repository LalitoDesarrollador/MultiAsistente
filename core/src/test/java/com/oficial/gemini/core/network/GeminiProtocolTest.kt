package com.oficial.gemini.core.network

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiProtocolTest {
    @Test
    fun parseResponse_combinesTextParts() {
        val response = GeminiProtocol.parseResponse(
            """
            {
              "candidates": [{
                "content": {
                  "role": "model",
                  "parts": [
                    {"text": "Hola"},
                    {"text": "desde el reloj"}
                  ]
                }
              }]
            }
            """.trimIndent()
        )

        assertEquals("Hola\ndesde el reloj", response.text)
        assertTrue(response.functionCalls.isEmpty())
    }

    @Test
    fun parseResponse_preservesFunctionCallIdAndArguments() {
        val response = GeminiProtocol.parseResponse(
            """
            {
              "candidates": [{
                "content": {
                  "role": "model",
                  "parts": [{
                    "functionCall": {
                      "id": "call-123",
                      "name": "set_timer",
                      "args": {"seconds": 300}
                    }
                  }]
                }
              }]
            }
            """.trimIndent()
        )

        assertEquals(1, response.functionCalls.size)
        assertEquals("call-123", response.functionCalls.single().id)
        assertEquals("set_timer", response.functionCalls.single().name)
        assertEquals(300, response.functionCalls.single().arguments.getInt("seconds"))
    }

    @Test
    fun createRequest_disablesStorageAndLimitsOutput() {
        val request = GeminiProtocol.createRequest(
            contents = JSONArray().put(GeminiProtocol.userTextContent("Hola")),
            systemInstruction = "Sé breve.",
            functionDeclarations = JSONArray()
        )

        assertFalse(request.getBoolean("store"))
        assertFalse(request.has("tools"))
        assertEquals(512, request.getJSONObject("generationConfig").getInt("maxOutputTokens"))
        assertEquals(
            "Hola",
            request.getJSONArray("contents")
                .getJSONObject(0)
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
        )
    }

    @Test
    fun knownModelsUseMinimalThinkingWithoutChangingLegacyRequests() {
        listOf("gemini-3.5-flash-lite", "gemini-3.6-flash").forEach { model ->
            val config = GeminiProtocol.createRequest(JSONArray(), "", JSONArray(), model)
                .getJSONObject("generationConfig")
            assertEquals("MINIMAL", config.getJSONObject("thinkingConfig").getString("thinkingLevel"))
        }
        assertFalse(GeminiProtocol.createRequest(JSONArray(), "", JSONArray(), "gemini-2.5-flash-lite")
            .getJSONObject("generationConfig").has("thinkingConfig"))
    }

    @Test
    fun incompleteCandidatesNeverReturnExecutableCalls() {
        listOf("MAX_TOKENS", "MALFORMED_FUNCTION_CALL", "SAFETY").forEach { reason ->
            val body = """{"candidates":[{"finishReason":"$reason","content":{"role":"model","parts":[{"functionCall":{"name":"set_alarm","args":{"hour":7}}}]}}]}"""
            try {
                GeminiProtocol.parseResponse(body)
                org.junit.Assert.fail("Accepted $reason")
            } catch (error: GeminiApiException) {
                assertEquals(422, error.statusCode)
            }
        }
    }

    @Test
    fun thoughtsAreNotPresentedAsTheAnswer() {
        val response = GeminiProtocol.parseResponse("""{"candidates":[{"finishReason":"STOP","content":{"role":"model","parts":[{"text":"internal","thought":true},{"text":"Hola"}]}}]}""")
        assertEquals("Hola", response.text)
    }

    @Test
    fun userAudioContent_embedsWavWithoutLosingInstruction() {
        val content = GeminiProtocol.userAudioContent(byteArrayOf(1, 2, 3))
        val parts = content.getJSONArray("parts")
        val inlineData = parts.getJSONObject(1).getJSONObject("inlineData")

        assertTrue(parts.getJSONObject(0).getString("text").contains("instrucción"))
        assertEquals("audio/wav", inlineData.getString("mimeType"))
        assertEquals("AQID", inlineData.getString("data"))
    }

    @Test
    fun containsWavAudio_parsesEscapedJsonInsteadOfMatchingRawText() {
        val request = GeminiProtocol.createRequest(
            contents = JSONArray().put(GeminiProtocol.userAudioContent(byteArrayOf(1, 2, 3))),
            systemInstruction = "Escucha.",
            functionDeclarations = JSONArray()
        ).toString()

        assertTrue(GeminiProtocol.containsWavAudio(request))
        assertTrue(GeminiProtocol.containsWavAudio(request.replace("audio/wav", "audio\\/wav")))
        assertFalse(GeminiProtocol.containsWavAudio("{\"contents\":[]}"))
    }

    @Test
    fun quotaErrorParser_preservesRetryDelayAndDimension() {
        val body = """
            {
              "error": {
                "message": "Quota exceeded for requests per minute",
                "details": [{"retryDelay": "12s"}]
              }
            }
        """.trimIndent()

        assertEquals(12_000L, GeminiErrorDetails.parseRetryAfterMillis(null, body))
        assertTrue(GeminiErrorDetails.quotaMessage(body).contains("por minuto"))
    }
}

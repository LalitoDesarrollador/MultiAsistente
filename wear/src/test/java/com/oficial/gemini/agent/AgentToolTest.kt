package com.oficial.gemini.agent

import com.oficial.gemini.core.network.GeminiFunctionCall
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentToolTest {
    @Test
    fun quotaIsRegisteredBeforeAnErrorIsPropagated() {
        val recorded = mutableListOf<Long?>()
        registerQuotaError(429, 12_000L, recorded::add)
        registerQuotaError(429, null, recorded::add)
        registerQuotaError(503, 3_000L, recorded::add)
        assertEquals(listOf(12_000L, null), recorded)
        assertTrue(shouldTryNextModel(429))
    }
    @Test
    fun voiceTextAlongsideTranscriptAvoidsSecondModelRound() {
        val transcriptCall = GeminiFunctionCall(
            id = "voice-1",
            name = "record_voice_transcript",
            arguments = JSONObject().put("transcript", "cuéntame un chiste")
        )

        assertEquals(
            "Aquí tienes un chiste.",
            directVoiceTextReply(
                "Aquí tienes un chiste.",
                listOf(transcriptCall to JSONObject().put("status", "ok"))
            )
        )
    }

    @Test
    fun declarationKeepsRequiredPropertiesInGeminiSchema() {
        val declaration = functionDeclaration(
            name = "set_alarm",
            description = "Sets an alarm.",
            properties = JSONObject()
                .put("hour", integerProperty("Hour"))
                .put("minute", integerProperty("Minute")),
            required = listOf("hour", "minute")
        )

        val parameters = declaration.getJSONObject("parameters")
        val properties = parameters.getJSONObject("properties")
        val required = parameters.getJSONArray("required")

        assertTrue(properties.has("hour"))
        assertTrue(properties.has("minute"))
        assertEquals("hour", required.getString(0))
        assertEquals("minute", required.getString(1))
    }

    @Test(expected = IllegalArgumentException::class)
    fun declarationRejectsDanglingRequiredProperty() {
        functionDeclaration(
            name = "broken",
            description = "Invalid schema.",
            properties = JSONObject().put("defined", stringProperty("Defined")),
            required = listOf("missing")
        )
    }

    @Test
    fun appSearchIgnoresVendorNameForGoogleKeep() {
        val requested = WearToolRegistry.normalizeForMatch("Google Keep")
        val variants = WearToolRegistry.appSearchVariants(requested)
        val bestScore = variants.minOf {
            WearToolRegistry.appNameMatchScore(it, "keep notes")
        }

        assertTrue(variants.contains("keep"))
        assertTrue(bestScore < Int.MAX_VALUE)
    }

    @Test
    fun quotaCanUseTheConfiguredBackupButAmbiguousPhoneDeliveryCannotChangeRoute() {
        assertTrue(shouldTryNextModel(404))
        assertTrue(shouldTryNextModel(429))
        assertTrue(shouldTryNextModel(500))
        assertTrue(shouldTryNextModel(503))
        assertTrue(!shouldTryNextModel(400))
        assertTrue(canFallbackToWatch("phone_unavailable"))
        assertTrue(!canFallbackToWatch("phone_timeout"))
        assertTrue(!canFallbackToWatch("phone_network_error"))
        assertTrue(!canFallbackToWatch("gemini_api_error"))
    }

    @Test
    fun completedActionUsesToolMessageWithoutAnotherModelRound() {
        val transcript = GeminiFunctionCall(null, "record_voice_transcript", JSONObject())
        val openApp = GeminiFunctionCall(null, "open_app", JSONObject())
        val reply = directToolReply(
            listOf(
                transcript to JSONObject().put("status", "ok"),
                openApp to JSONObject()
                    .put("status", "ok")
                    .put("message", "Se abrió WhatsApp en el teléfono.")
            )
        )

        assertEquals("Se abrió WhatsApp en el teléfono.", reply)
    }

    @Test
    fun structuredReadOnlyToolStillNeedsModelFormatting() {
        val battery = GeminiFunctionCall(null, "get_battery_level", JSONObject())
        assertEquals(
            null,
            directToolReply(
                listOf(battery to JSONObject().put("status", "ok").put("battery_percent", 75))
            )
        )
    }

    @Test
    fun aShortNameNeverOpensAnotherApp() {
        assertEquals(Int.MAX_VALUE, WearToolRegistry.appNameMatchScore("it", "fitness"))
        assertEquals(Int.MAX_VALUE, WearToolRegistry.appNameMatchScore("fedex", "x"))
        assertEquals(0, WearToolRegistry.appNameMatchScore("x", "x"))
        assertEquals(2, WearToolRegistry.appNameMatchScore("whatsapp", "com whatsapp"))
    }
}

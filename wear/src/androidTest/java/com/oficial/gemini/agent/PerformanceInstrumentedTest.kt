package com.oficial.gemini.agent

import android.app.Application
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.oficial.gemini.core.network.GeminiHttpTransport
import com.oficial.gemini.core.network.GeminiProtocol
import com.oficial.gemini.core.security.ApiKeyStore
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PerformanceInstrumentedTest {
    @Test
    fun aacEncodingOnWatchIsCompactAndFast() {
        val wav = sineWaveWav(seconds = 3)
        val startedAt = SystemClock.elapsedRealtime()
        val encoded = AacAudioEncoder.encodeOrKeepWav(wav)
        val elapsed = SystemClock.elapsedRealtime() - startedAt

        assertEquals("audio/aac", encoded.mimeType)
        assertTrue("AAC must be at least 5x smaller than WAV", encoded.bytes.size < wav.size / 5)
        assertTrue("AAC encoding took ${elapsed}ms", elapsed < 2_000L)
        assertTrue(encoded.bytes.size > 7)
        assertEquals(0xFF, encoded.bytes[0].toInt() and 0xFF)
        assertEquals(0xF0, encoded.bytes[1].toInt() and 0xF0)
    }

    @Test
    fun encodedAacPayloadIsAcceptedByGemini() {
        val app = application()
        val key = ApiKeyStore(app).load().orEmpty()
        assertTrue("The watch API key is missing", key.isNotBlank())
        val encoded = AacAudioEncoder.encodeOrKeepWav(sineWaveWav(seconds = 1))
        assertEquals("audio/aac", encoded.mimeType)
        val userContent = GeminiProtocol.userAudioContent(encoded.bytes, encoded.mimeType)
        userContent.getJSONArray("parts").getJSONObject(0).put(
            "text",
            "Esta es una prueba técnica del formato. Responde únicamente OK."
        )
        val request = GeminiProtocol.createRequest(
            contents = JSONArray().put(userContent),
            systemInstruction = "Responde de forma mínima.",
            functionDeclarations = JSONArray()
        )

        val rawResponse = GeminiHttpTransport().generate(
            "gemini-3.5-flash-lite",
            key,
            request.toString()
        )
        val response = GeminiProtocol.parseResponse(rawResponse)
        assertTrue(response.text, response.text.contains("ok", ignoreCase = true))
    }

    @Test
    fun localCommandCompletesWithoutGemini() = runBlocking {
        val result = AgentEngine(application()).runTurn(
            prompt = "Cuánta batería tengo",
            committedHistory = emptyList(),
            preferPhone = false
        )

        assertEquals("local", result.modelUsed)
        assertEquals(0L, result.metrics.remoteMillis)
        assertTrue("Local command took ${result.metrics.totalMillis}ms", result.metrics.totalMillis < 500L)
        assertTrue(result.replyText.isNotBlank())
    }

    @Test
    fun phoneCommandRoundTripCompletesWithoutGemini() = runBlocking {
        val result = AgentEngine(application()).runTurn(
            prompt = "Abre WhatsApp en mi teléfono",
            committedHistory = emptyList(),
            preferPhone = false
        )

        assertEquals("local", result.modelUsed)
        assertEquals(RequestSource.PHONE, result.source)
        assertEquals(0L, result.metrics.remoteMillis)
        assertTrue(result.replyText, result.replyText.contains("teléfono", ignoreCase = true))
        assertTrue("Phone round trip took ${result.metrics.totalMillis}ms", result.metrics.totalMillis < 3_000L)
    }

    @Test
    fun directWatchChatCompletesWithinNetworkBudget() = runBlocking {
        val startedAt = SystemClock.elapsedRealtime()
        val result = AgentEngine(application()).runTurn(
            prompt = "Responde únicamente con la palabra listo.",
            committedHistory = emptyList(),
            preferPhone = false
        )

        assertEquals(RequestSource.WATCH, result.source)
        assertTrue(result.replyText, result.replyText.contains("listo", ignoreCase = true))
        val wallMillis = SystemClock.elapsedRealtime() - startedAt
        android.util.Log.i("GeminiPerformanceTest", "direct wallMs=$wallMillis internalMs=${result.metrics.totalMillis}")
        assertTrue("Direct Gemini call took ${wallMillis}ms", wallMillis < 16_000L)
        assertTrue("Metrics must cover the full model chain", wallMillis - result.metrics.totalMillis < 1_000L)
    }

    @Test
    fun followUpQuestionUsesCommittedConversationContext() = runBlocking {
        val engine = AgentEngine(application())
        val first = engine.runTurn(
            prompt = "Recuerda que mi palabra de prueba es jacaranda. Responde sólo: entendido.",
            committedHistory = emptyList(),
            preferPhone = false
        )
        val followUp = engine.runTurn(
            prompt = "¿Cuál era mi palabra de prueba? Responde sólo con esa palabra.",
            committedHistory = first.committedHistory,
            preferPhone = false
        )

        assertTrue(
            "Context was not preserved: ${followUp.replyText}",
            followUp.replyText.contains("jacaranda", ignoreCase = true)
        )
    }

    @Test
    fun phoneProxyChatCompletesWithinNetworkBudget() = runBlocking {
        val startedAt = SystemClock.elapsedRealtime()
        val result = AgentEngine(application()).runTurn(
            prompt = "Responde únicamente con la palabra preparado.",
            committedHistory = emptyList(),
            preferPhone = true
        )

        assertEquals(RequestSource.PHONE, result.source)
        assertTrue(result.replyText, result.replyText.contains("preparado", ignoreCase = true))
        val wallMillis = SystemClock.elapsedRealtime() - startedAt
        android.util.Log.i("GeminiPerformanceTest", "phone wallMs=$wallMillis internalMs=${result.metrics.totalMillis}")
        assertTrue("Phone Gemini call took ${wallMillis}ms", wallMillis < 16_000L)
    }

    private fun application(): Application {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        return context.applicationContext as Application
    }

    private fun sineWaveWav(seconds: Int): ByteArray {
        val samples = 16_000 * seconds
        val pcm = ByteArray(samples * 2)
        for (index in 0 until samples) {
            val sample = (sin(2.0 * PI * 440.0 * index / 16_000.0) * Short.MAX_VALUE * 0.25)
                .toInt()
                .toShort()
            pcm[index * 2] = sample.toByte()
            pcm[index * 2 + 1] = (sample.toInt() shr 8).toByte()
        }
        return ByteBuffer.allocate(44 + pcm.size)
            .order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray(Charsets.US_ASCII))
            .putInt(36 + pcm.size)
            .put("WAVE".toByteArray(Charsets.US_ASCII))
            .put("fmt ".toByteArray(Charsets.US_ASCII))
            .putInt(16)
            .putShort(1.toShort())
            .putShort(1.toShort())
            .putInt(16_000)
            .putInt(32_000)
            .putShort(2.toShort())
            .putShort(16.toShort())
            .put("data".toByteArray(Charsets.US_ASCII))
            .putInt(pcm.size)
            .put(pcm)
            .array()
    }
}

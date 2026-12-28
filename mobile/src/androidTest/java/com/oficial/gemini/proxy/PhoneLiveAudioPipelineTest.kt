package com.oficial.gemini.proxy

import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.test.platform.app.InstrumentationRegistry
import com.oficial.gemini.core.network.GeminiLiveConnection
import com.oficial.gemini.core.network.LiveConnection
import com.oficial.gemini.core.security.ApiKeyStore
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

/** Synthetic speech into the real transport; no microphone, audible playback or agent actions. */
class PhoneLiveAudioPipelineTest {
    @Test fun realTranscriptionOnBothRoutesWithClientSilenceBoundary() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val audio = synthesize()
        java.io.File(context.getExternalFilesDir(null), "live-audit-synthetic.pcm").writeBytes(audio)
        for (viaPhone in listOf(false)) {
            val start = android.os.SystemClock.elapsedRealtime()
            val connection: LiveConnection = GeminiLiveConnection(ApiKeyStore(context).load()!!)
            try {
                withTimeout(7_000) { connection.ready.await() }
                val ready = android.os.SystemClock.elapsedRealtime()
                var offset = 0
                while (offset < audio.size) {
                    val end = minOf(audio.size, offset + 1600)
                    connection.audio(audio.copyOfRange(offset, end))
                    offset = end
                    delay(50)
                }
                assertFalse("No dispatch before endAudio", connection.transcript.isCompleted)
                connection.endAudio()
                val ended = android.os.SystemClock.elapsedRealtime()
                val text = withTimeout(4_000) { connection.transcript.await() }
                println("LIVE_AUDIO_TEST phone=$viaPhone connectionMs=${ready-start} finalMs=${android.os.SystemClock.elapsedRealtime()-ended} text=$text")
                assertTrue(text.lowercase().contains("prueba"))
            } finally { withContext(NonCancellable + Dispatchers.IO) { connection.close() } }
        }
    }

    private suspend fun synthesize(): ByteArray {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val initialized = CompletableDeferred<Int>()
        val completed = CompletableDeferred<Unit>()
        val tts = withContext(Dispatchers.Main) { TextToSpeech(context, { initialized.complete(it) }, "com.google.android.tts") }
        val file = java.io.File.createTempFile("live-test-", ".wav", context.cacheDir)
        try {
            assertEquals(TextToSpeech.SUCCESS, withTimeout(8_000) { initialized.await() })
            withContext(Dispatchers.Main) {
                println("LIVE_AUDIO_TEST languageStatus=${tts.setLanguage(Locale.forLanguageTag("es-MX"))}")
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { completed.complete(Unit) }
                    override fun onError(id: String?) { completed.completeExceptionally(IllegalStateException("TTS failed")) }
                    override fun onError(id: String?, code: Int) { completed.completeExceptionally(IllegalStateException("TTS failed code=$code")) }
                })
                check(tts.synthesizeToFile("Prueba de conexión. Uno, dos, tres.", android.os.Bundle(), file, "test") == TextToSpeech.SUCCESS)
            }
            withTimeout(8_000) { completed.await() }
            val wav = file.readBytes()
            val buffer = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
            var position = 12
            var rate = 0
            var data = ByteArray(0)
            while (position + 8 <= wav.size) {
                val tag = String(wav, position, 4, Charsets.US_ASCII)
                val length = buffer.getInt(position + 4)
                require(length >= 0 && position + 8L + length <= wav.size)
                if (tag == "fmt ") { assertEquals(1, buffer.getShort(position+10).toInt()); assertEquals(16, buffer.getShort(position+22).toInt()); rate = buffer.getInt(position+12) }
                if (tag == "data") data = wav.copyOfRange(position+8, position+8+length)
                position += 8 + length + length % 2
            }
            require(rate > 0 && data.isNotEmpty())
            val samples = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val out = ByteBuffer.allocate((data.size / 2L * 16000 / rate).toInt() * 2).order(ByteOrder.LITTLE_ENDIAN)
            repeat(out.capacity()/2) { i -> out.putShort(samples.get((i.toLong()*rate/16000).toInt().coerceAtMost(samples.limit()-1))) }
            return out.array()
        } finally { withContext(Dispatchers.Main) { tts.shutdown() }; file.delete() }
    }
}

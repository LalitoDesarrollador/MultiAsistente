package com.oficial.gemini.core.network
import org.junit.Assert.*
import org.junit.Test
class StreamTest {
    @Test fun preservesVersionAcrossChunks() {
        val raw = readGeminiStream("""data: {"modelVersion":"gemini-helium"}
data: {"candidates":[{"content":{"parts":[{"text":"Listo"}]},"finishReason":"STOP"}]}""".reader().buffered()) {}
        assertEquals("gemini-helium", GeminiProtocol.parseResponse(raw).modelVersion)
    }
    private val start = """data: {"candidates":[{"content":{"parts":[{"text":"privado","thought":true},{"text":"Uno "}]}}]}"""
    @Test fun previewAndFinalAreSeparate() {
        val chunks = mutableListOf<String>()
        val raw = readGeminiStream((start + "\n" + """data: {"candidates":[{"content":{"parts":[{"text":"dos"}]},"finishReason":"STOP"}]}""").reader().buffered()) { chunks.add(it) }
        assertEquals(listOf("Uno ", "Uno dos"), chunks)
        assertEquals("Uno dos", GeminiProtocol.parseResponse(raw).text)
    }
    @Test(expected=GeminiApiException::class) fun truncatedNeverAccepted() {
        readGeminiStream(start.reader().buffered()) {}
    }
    @Test fun speculativeNeverCommitted() {
        val buf = LiveTranscriptBuffer()
        assertEquals("hola",buf.preview("hola"))
        buf.endAudio()
        assertNull(buf.completed())
        assertEquals("adiós",buf.accept("adiós"))
    }
}

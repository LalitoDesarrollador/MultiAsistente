package com.oficial.gemini.proxy

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneAudioDecoderInstrumentedTest {
    @Test fun decodesWatchFormatToMonoPcmWithoutPlayingAudio() {
        val aac = encodeSilence()
        val started = SystemClock.elapsedRealtime()
        val pcm = PhoneAudioDecoder.decode(aac, "audio/aac")!!
        assertTrue(pcm.size >= 2_048)
        assertEquals(0, pcm.size % 2)
        assertTrue("Decode exceeded budget", SystemClock.elapsedRealtime() - started < 1_500)
    }

    @Test fun rejectsUnknownAndBrokenAudio() {
        assertNull(PhoneAudioDecoder.decode(byteArrayOf(1, 2), "audio/unknown"))
        assertNull(PhoneAudioDecoder.decode(byteArrayOf(1, 2), "audio/wav"))
        assertTrue(runCatching { PhoneAudioDecoder.decode(byteArrayOf(1, 2), "audio/aac") }.isFailure)
    }

    private fun encodeSilence(): ByteArray {
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, 16_000, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 24_000)
        }
        val result = ByteArrayOutputStream()
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            var inputEnded = false
            val info = MediaCodec.BufferInfo()
            val deadline = SystemClock.elapsedRealtime() + 3_000
            while (SystemClock.elapsedRealtime() < deadline) {
                if (!inputEnded) {
                    val index = codec.dequeueInputBuffer(10_000)
                    if (index >= 0) {
                        codec.getInputBuffer(index)!!.apply { clear(); put(ByteArray(2_048)) }
                        codec.queueInputBuffer(index, 0, 2_048, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputEnded = true
                    }
                }
                val index = codec.dequeueOutputBuffer(info, 10_000)
                if (index >= 0) {
                    if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        val length = info.size + 7
                        result.write(byteArrayOf(0xff.toByte(), 0xf1.toByte(), 0x60,
                            (0x40 or (length shr 11)).toByte(), (length shr 3).toByte(),
                            (((length and 7) shl 5) or 0x1f).toByte(), 0xfc.toByte()))
                        val bytes = ByteArray(info.size)
                        codec.getOutputBuffer(index)!!.apply { position(info.offset); limit(info.offset + info.size); get(bytes) }
                        result.write(bytes)
                    }
                    val done = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    codec.releaseOutputBuffer(index, false)
                    if (done) return result.toByteArray()
                }
            }
            error("Test encoder timeout")
        } finally {
            runCatching { codec.stop() }
            codec.release()
        }
    }
}

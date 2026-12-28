package com.oficial.gemini.agent

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.os.SystemClock
import android.util.Log
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal data class EncodedAudio(
    val bytes: ByteArray,
    val mimeType: String
)

/** Converts the recorder's PCM WAV into a compact AAC/ADTS stream accepted by Gemini. */
internal object AacAudioEncoder {
    fun encodeOrKeepWav(wav: ByteArray): EncodedAudio {
        val pcm = extractPcm16(wav) ?: return EncodedAudio(wav, WAV_MIME)
        return runCatching { encodePcm(pcm) }
            .onFailure { Log.w(LOG_TAG, "AAC encoding unavailable; keeping WAV", it) }
            .map { encoded ->
                Log.i(LOG_TAG, "encoded wavBytes=${wav.size} aacBytes=${encoded.size}")
                EncodedAudio(encoded, AAC_MIME)
            }
            .getOrElse { EncodedAudio(wav, WAV_MIME) }
    }

    private fun encodePcm(pcm: ByteArray): ByteArray {
        val format = MediaFormat.createAudioFormat(CODEC_MIME, SAMPLE_RATE, CHANNELS).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, INPUT_CHUNK_BYTES)
        }
        val codec = MediaCodec.createEncoderByType(CODEC_MIME)
        val output = ByteArrayOutputStream((pcm.size / 4).coerceAtLeast(1024))
        val info = MediaCodec.BufferInfo()
        var inputOffset = 0
        var inputEnded = false
        var outputEnded = false
        val deadline = SystemClock.elapsedRealtime() + ENCODING_DEADLINE_MS

        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            while (!outputEnded && SystemClock.elapsedRealtime() < deadline) {
                if (!inputEnded) {
                    val inputIndex = codec.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                            ?: error("AAC encoder returned no input buffer")
                        inputBuffer.clear()
                        val count = minOf(inputBuffer.remaining(), pcm.size - inputOffset)
                        if (count > 0) {
                            inputBuffer.put(pcm, inputOffset, count)
                            codec.queueInputBuffer(inputIndex, 0, count, inputOffset / 2L * 1_000_000L / SAMPLE_RATE, 0)
                            inputOffset += count
                        } else {
                            codec.queueInputBuffer(
                                inputIndex,
                                0,
                                0,
                                inputOffset / 2L * 1_000_000L / SAMPLE_RATE,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputEnded = true
                        }
                    }
                }

                var outputIndex = codec.dequeueOutputBuffer(info, DEQUEUE_TIMEOUT_US)
                while (outputIndex >= 0) {
                    if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        val buffer = codec.getOutputBuffer(outputIndex)
                            ?: error("AAC encoder returned no output buffer")
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        val frame = ByteArray(info.size)
                        buffer.get(frame)
                        output.write(adtsHeader(frame.size))
                        output.write(frame)
                    }
                    outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    codec.releaseOutputBuffer(outputIndex, false)
                    if (outputEnded) break
                    outputIndex = codec.dequeueOutputBuffer(info, 0)
                }
            }
        } finally {
            runCatching { codec.stop() }
            codec.release()
        }

        check(outputEnded) { "AAC encoder timed out" }
        return output.toByteArray().also { check(it.isNotEmpty()) { "AAC encoder produced no audio" } }
    }

    private fun adtsHeader(payloadSize: Int): ByteArray {
        val frameLength = payloadSize + ADTS_HEADER_BYTES
        val profile = MediaCodecInfo.CodecProfileLevel.AACObjectLC - 1
        return byteArrayOf(
            0xFF.toByte(),
            0xF1.toByte(),
            ((profile shl 6) or (FREQUENCY_INDEX shl 2) or (CHANNELS shr 2)).toByte(),
            (((CHANNELS and 3) shl 6) or (frameLength shr 11)).toByte(),
            ((frameLength shr 3) and 0xFF).toByte(),
            (((frameLength and 7) shl 5) or 0x1F).toByte(),
            0xFC.toByte()
        )
    }

    private fun extractPcm16(wav: ByteArray): ByteArray? {
        if (wav.size < 12 || ascii(wav, 0) != "RIFF" || ascii(wav, 8) != "WAVE") return null
        var offset = 12
        while (offset + 8 <= wav.size) {
            val chunkId = ascii(wav, offset)
            val chunkSize = ByteBuffer.wrap(wav, offset + 4, 4)
                .order(ByteOrder.LITTLE_ENDIAN)
                .int
            if (chunkSize < 0) return null
            val start = offset + 8
            val end = start + chunkSize
            if (end > wav.size) return null
            if (chunkId == "data") return wav.copyOfRange(start, end)
            offset = end + (chunkSize and 1)
        }
        return null
    }

    private fun ascii(bytes: ByteArray, offset: Int): String =
        String(bytes, offset, 4, Charsets.US_ASCII)

    private const val LOG_TAG = "GeminiAudioEncoder"
    private const val CODEC_MIME = MediaFormat.MIMETYPE_AUDIO_AAC
    private const val AAC_MIME = "audio/aac"
    private const val WAV_MIME = "audio/wav"
    private const val SAMPLE_RATE = 16_000
    private const val FREQUENCY_INDEX = 8
    private const val CHANNELS = 1
    private const val BIT_RATE = 24_000
    private const val INPUT_CHUNK_BYTES = 16 * 1024
    private const val ADTS_HEADER_BYTES = 7
    private const val DEQUEUE_TIMEOUT_US = 10_000L
    private const val ENCODING_DEADLINE_MS = 4_000L
}

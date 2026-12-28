package com.oficial.gemini.proxy

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import java.io.ByteArrayOutputStream

/** Decodes the watch's AAC/ADTS in memory. No microphone or persistent audio file. */
internal object PhoneAudioDecoder {
    fun decode(audio: ByteArray, mimeType: String): ByteArray? = when (mimeType) {
        "audio/wav" -> extractPcm16(audio)
        "audio/aac" -> decodeAac(audio)
        else -> null
    }

    private fun decodeAac(audio: ByteArray): ByteArray {
        require(audio.size in 1..1_048_576)
        val source = object : MediaDataSource() {
            override fun getSize() = audio.size.toLong()
            override fun close() = Unit
            override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
                if (position < 0 || position >= audio.size) return -1
                val count = minOf(size, audio.size - position.toInt())
                audio.copyInto(buffer, offset, position.toInt(), position.toInt() + count)
                return count
            }
        }
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(source)
            require(extractor.trackCount > 0)
            val format = extractor.getTrackFormat(0)
            require(format.getInteger(MediaFormat.KEY_SAMPLE_RATE) == 16_000)
            require(format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) == 1)
            extractor.selectTrack(0)
            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()
            val output = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var inputEnded = false
            val deadline = SystemClock.elapsedRealtime() + 1_500L
            while (SystemClock.elapsedRealtime() < deadline) {
                if (!inputEnded) {
                    val index = decoder.dequeueInputBuffer(5_000)
                    if (index >= 0) {
                        val buffer = decoder.getInputBuffer(index)!!
                        buffer.clear()
                        val count = extractor.readSampleData(buffer, 0)
                        if (count < 0) {
                            decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEnded = true
                        } else {
                            decoder.queueInputBuffer(index, 0, count, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val index = decoder.dequeueOutputBuffer(info, 5_000)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val decodedFormat = decoder.outputFormat
                    require(decodedFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) == 16_000)
                    require(decodedFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) == 1)
                    require(!decodedFormat.containsKey(MediaFormat.KEY_PCM_ENCODING) ||
                        decodedFormat.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_16BIT)
                } else if (index >= 0) {
                    try {
                        if (info.size > 0) {
                            require(output.size() + info.size <= 512_000)
                            val buffer = decoder.getOutputBuffer(index)!!
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            val bytes = ByteArray(info.size)
                            buffer.get(bytes)
                            output.write(bytes)
                        }
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            return output.toByteArray().also { require(it.isNotEmpty()) }
                        }
                    } finally {
                        decoder.releaseOutputBuffer(index, false)
                    }
                }
            }
            error("AAC decoding timed out")
        } finally {
            codec?.let { runCatching { it.stop() }; it.release() }
            extractor.release()
            source.close()
        }
    }
}

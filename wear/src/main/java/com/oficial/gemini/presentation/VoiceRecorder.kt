package com.oficial.gemini.presentation

import android.Manifest
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.sqrt
import androidx.annotation.RequiresPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

object VoiceRecorder {
    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    suspend fun captureUntilSilence(
        onPcm: ((ByteArray) -> Unit)? = null,
        retainWav: Boolean = true,
        onReady: () -> Unit = {},
        onLevel: (Float) -> Unit = {}
    ): ByteArray = withContext(Dispatchers.IO) {
        val minimumBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minimumBuffer <= 0) throw VoiceCaptureException("El micrófono no está disponible.")

        val bufferBytes = max(minimumBuffer, SAMPLE_RATE / 2)
        val recorder = AudioRecord.Builder()
            .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufferBytes)
            .build()

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            throw VoiceCaptureException("No se pudo iniciar el micrófono.")
        }

        val pcm = ByteArrayOutputStream()
        // Read short frames independently of the hardware buffer capacity.
        val buffer = ShortArray(SAMPLE_RATE / 20)
        var totalMillis = 0L
        var speechCandidateMillis = 0L
        var silenceMillis = 0L
        var speechStarted = false
        var noiseFloor = INITIAL_NOISE_FLOOR

        try {
            recorder.startRecording()
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                throw VoiceCaptureException("El reloj no permitió capturar audio.")
            }
            onReady()

            while (totalMillis < MAX_RECORDING_MILLIS) {
                coroutineContext.ensureActive()
                val count = recorder.read(buffer, 0, buffer.size, AudioRecord.READ_BLOCKING)
                if (count <= 0) throw VoiceCaptureException("Falló la captura de audio.")

                val frameMillis = count * 1_000L / SAMPLE_RATE
                totalMillis += frameMillis
                if (retainWav) appendPcm16(pcm, buffer, count)
                onPcm?.invoke(ByteBuffer.allocate(count * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
                    for (index in 0 until count) putShort(buffer[index])
                }.array())

                val rms = rms(buffer, count)
                val speechThreshold = max(MIN_SPEECH_RMS, noiseFloor * NOISE_MULTIPLIER)
                onLevel((rms / LEVEL_RMS_REFERENCE).toFloat().coerceIn(0f, 1f))
                if (!speechStarted) {
                    if (rms >= speechThreshold) {
                        speechCandidateMillis += frameMillis
                        if (speechCandidateMillis >= SPEECH_START_MILLIS) {
                            speechStarted = true
                            silenceMillis = 0L
                        }
                    } else {
                        speechCandidateMillis = 0L
                        noiseFloor = noiseFloor * 0.9 + rms * 0.1
                    }
                    if (totalMillis >= WAIT_FOR_SPEECH_MILLIS && !speechStarted) {
                        throw NoSpeechCapturedException()
                    }
                } else if (rms < max(MIN_SILENCE_RMS, speechThreshold * 0.55)) {
                    silenceMillis += frameMillis
                    val endAfter = if (!retainWav && totalMillis < 3_500 && noiseFloor < 240) 600L else END_OF_SPEECH_MILLIS
                    if (silenceMillis >= endAfter) break
                } else {
                    silenceMillis = 0L
                }
            }
        } finally {
            onLevel(0f)
            runCatching { recorder.stop() }
            recorder.release()
        }

        if (!speechStarted) throw NoSpeechCapturedException()
        if (retainWav) createWav(trimRecordedTail(pcm.toByteArray(), silenceMillis)) else ByteArray(0)
    }

    private fun appendPcm16(output: ByteArrayOutputStream, samples: ShortArray, count: Int) {
        for (index in 0 until count) {
            val sample = samples[index].toInt()
            output.write(sample and 0xFF)
            output.write(sample shr 8 and 0xFF)
        }
    }

    private fun rms(samples: ShortArray, count: Int): Double {
        var sum = 0.0
        for (index in 0 until count) {
            val value = samples[index].toDouble()
            sum += value * value
        }
        return sqrt(sum / count.coerceAtLeast(1))
    }

    private fun createWav(pcm: ByteArray): ByteArray {
        val header = ByteBuffer.allocate(WAV_HEADER_BYTES)
            .order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray(Charsets.US_ASCII))
            .putInt(36 + pcm.size)
            .put("WAVE".toByteArray(Charsets.US_ASCII))
            .put("fmt ".toByteArray(Charsets.US_ASCII))
            .putInt(16)
            .putShort(1)
            .putShort(1)
            .putInt(SAMPLE_RATE)
            .putInt(SAMPLE_RATE * BYTES_PER_SAMPLE)
            .putShort(BYTES_PER_SAMPLE.toShort())
            .putShort(BITS_PER_SAMPLE.toShort())
            .put("data".toByteArray(Charsets.US_ASCII))
            .putInt(pcm.size)
            .array()
        return header + pcm
    }

    private const val SAMPLE_RATE = 16_000
    private const val BITS_PER_SAMPLE = 16
    private const val BYTES_PER_SAMPLE = BITS_PER_SAMPLE / 8
    private const val WAV_HEADER_BYTES = 44
    private const val MAX_RECORDING_MILLIS = 12_000L
    private const val WAIT_FOR_SPEECH_MILLIS = 5_000L
    private const val SPEECH_START_MILLIS = 100L
    private const val END_OF_SPEECH_MILLIS = 750L
    private const val INITIAL_NOISE_FLOOR = 180.0
    private const val MIN_SPEECH_RMS = 550.0
    private const val MIN_SILENCE_RMS = 300.0
    private const val NOISE_MULTIPLIER = 2.8
    private const val LEVEL_RMS_REFERENCE = 4_000.0
}

open class VoiceCaptureException(message: String) : Exception(message)

class NoSpeechCapturedException : VoiceCaptureException(
    "No escuché una instrucción. Toca la órbita para intentar otra vez."
)

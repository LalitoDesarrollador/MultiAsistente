package com.oficial.gemini.proxy

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Base64
import android.util.Log
import androidx.annotation.RequiresApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.resume

object PhoneSpeechTranscriber {
    suspend fun transcribeAndReplace(
        context: Context,
        requestBody: String,
        language: String
    ): LocalTranscription? {
        if (Build.VERSION.SDK_INT < 33) {
            Log.w(LOG_TAG, "transcription unavailable reason=android-version")
            return null
        }
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Log.w(LOG_TAG, "transcription unavailable reason=permission")
            return null
        }
        val request = runCatching { JSONObject(requestBody) }.getOrNull()
        if (request == null) {
            Log.w(LOG_TAG, "transcription unavailable reason=invalid-json")
            return null
        }
        val contents = request.optJSONArray("contents")
        if (contents == null) {
            Log.w(LOG_TAG, "transcription unavailable reason=no-contents")
            return null
        }
        var audioPart: JSONObject? = null
        var audioContent: JSONObject? = null
        for (contentIndex in contents.length() - 1 downTo 0) {
            val content = contents.optJSONObject(contentIndex) ?: continue
            val parts = content.optJSONArray("parts") ?: continue
            for (partIndex in 0 until parts.length()) {
                val part = parts.optJSONObject(partIndex) ?: continue
                val inlineData = part.optJSONObject("inlineData") ?: continue
                if (inlineData.optString("mimeType") in setOf("audio/wav", "audio/aac")) {
                    audioPart = inlineData
                    audioContent = content
                    break
                }
            }
            if (audioPart != null) break
        }
        val wav = runCatching { Base64.decode(audioPart?.optString("data"), Base64.DEFAULT) }
            .getOrNull()
        if (wav == null) {
            Log.w(LOG_TAG, "transcription unavailable reason=no-audio")
            return null
        }
        val pcm = runCatching {
            PhoneAudioDecoder.decode(wav, audioPart?.optString("mimeType").orEmpty())
        }.getOrNull()
        if (pcm == null) {
            Log.w(LOG_TAG, "transcription unavailable reason=invalid-audio bytes=${wav.size}")
            return null
        }
        Log.i(LOG_TAG, "local transcription started pcmBytes=${pcm.size}")
        val transcript = withTimeoutOrNull(TRANSCRIPTION_TIMEOUT_MS) {
            transcribePcm(context, pcm, language)
        }
            ?.trim()
            ?.takeIf(String::isNotBlank)
        if (transcript == null) {
            Log.w(LOG_TAG, "transcription unavailable reason=no-result")
            return null
        }
        Log.i(LOG_TAG, "local transcription completed")

        audioContent?.put(
            "parts",
            JSONArray().put(
                JSONObject().put("text", transcript)
            )
        )
        removeVoiceTranscriptTool(request)
        removeAudioInstruction(request)
        return LocalTranscription(request.toString(), transcript)
    }

    private fun removeVoiceTranscriptTool(request: JSONObject) {
        val tools = request.optJSONArray("tools") ?: return
        for (toolIndex in 0 until tools.length()) {
            val tool = tools.optJSONObject(toolIndex) ?: continue
            val declarations = tool.optJSONArray("functionDeclarations") ?: continue
            val filtered = JSONArray()
            for (index in 0 until declarations.length()) {
                val declaration = declarations.optJSONObject(index) ?: continue
                if (declaration.optString("name") != VOICE_TRANSCRIPT_TOOL) {
                    filtered.put(JSONObject(declaration.toString()))
                }
            }
            tool.put("functionDeclarations", filtered)
        }
    }

    private fun removeAudioInstruction(request: JSONObject) {
        val parts = request.optJSONObject("systemInstruction")?.optJSONArray("parts") ?: return
        for (index in 0 until parts.length()) {
            val part = parts.optJSONObject(index) ?: continue
            val text = part.optString("text")
            part.put(
                "text",
                text.replace(
                    Regex(
                        "\\s*\\[\\[VOICE_AUDIO_START]] .*? \\[\\[VOICE_AUDIO_END]]",
                        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.COMMENTS)
                    ),
                    ""
                ).trim()
            )
        }
    }

    @RequiresApi(33)
    private suspend fun transcribePcm(context: Context, pcm: ByteArray, language: String): String? =
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { continuation ->
                val pipe = ParcelFileDescriptor.createPipe()
                val readSide = pipe[0]
                val writeSide = pipe[1]
                // Let Android select the installed engine. Services advertised as on-device
                // can still reject the language at runtime with ERROR_LANGUAGE_NOT_SUPPORTED.
                Log.i(LOG_TAG, "recognizer service=system-default")
                val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
                var completed = false

                fun finish(value: String?) {
                    if (completed) return
                    completed = true
                    runCatching { recognizer.destroy() }
                    runCatching { readSide.close() }
                    runCatching { writeSide.close() }
                    if (continuation.isActive) continuation.resume(value)
                }

                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onResults(results: Bundle) {
                        val values = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        Log.i(LOG_TAG, "recognizer results count=${values?.size ?: 0}")
                        finish(values?.firstOrNull())
                    }

                    override fun onError(error: Int) {
                        Log.w(LOG_TAG, "local transcription failed code=$error")
                        finish(null)
                    }
                    override fun onReadyForSpeech(params: Bundle?) {
                        Log.i(LOG_TAG, "recognizer ready")
                    }
                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() = Unit
                    override fun onPartialResults(partialResults: Bundle?) = Unit
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, com.oficial.gemini.core.idioma.Idioma.etiqueta(language))
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, readSide)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                    .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, SAMPLE_RATE)
                recognizer.startListening(intent)

                kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                    runCatching {
                        ParcelFileDescriptor.AutoCloseOutputStream(writeSide).use { it.write(pcm) }
                    }.onFailure { error ->
                        Log.w(LOG_TAG, "audio pipe failed", error)
                        withContext(Dispatchers.Main.immediate) { finish(null) }
                    }
                }
                continuation.invokeOnCancellation { finish(null) }
            }
        }

    private const val SAMPLE_RATE = 16_000
    private const val TRANSCRIPTION_TIMEOUT_MS = 5_000L
    private const val VOICE_TRANSCRIPT_TOOL = "record_voice_transcript"
    private const val LOG_TAG = "GeminiPhoneSpeech"
}

internal fun extractPcm16(wav: ByteArray): ByteArray? {
    if (wav.size < 12 || String(wav, 0, 4, Charsets.US_ASCII) != "RIFF") return null
    if (String(wav, 8, 4, Charsets.US_ASCII) != "WAVE") return null
    var offset = 12
    while (offset + 8 <= wav.size) {
        val id = String(wav, offset, 4, Charsets.US_ASCII)
        val size = ByteBuffer.wrap(wav, offset + 4, 4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .int
        if (size < 0) return null
        val dataStart = offset + 8
        val dataEnd = dataStart + size
        if (dataEnd > wav.size) return null
        if (id == "data") return wav.copyOfRange(dataStart, dataEnd)
        offset = dataEnd + (size and 1)
    }
    return null
}

data class LocalTranscription(
    val requestBody: String,
    val transcript: String
)

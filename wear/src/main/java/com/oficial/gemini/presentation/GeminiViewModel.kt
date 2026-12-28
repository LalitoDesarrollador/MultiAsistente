package com.oficial.gemini.presentation

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.oficial.gemini.agent.AgentEngine
import com.oficial.gemini.agent.AgentException
import com.oficial.gemini.agent.RequestSource
import com.oficial.gemini.agent.ReplyOrigin
import com.oficial.gemini.core.network.GeminiModelPolicy
import com.oficial.gemini.core.network.GeminiApiException
import com.oficial.gemini.core.security.ApiKeyStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import org.json.JSONObject

class GeminiViewModel(application: Application) : AndroidViewModel(application) {
    private val agentEngine = AgentEngine(application)
    private val keyStore = ApiKeyStore(application)
    private val settings = WatchSettingsStore(application).preferences
    private val conversationStore = ConversationStore(application)
    private val diagnostics = DiagnosticStore(application)
    private val restoredConversation = conversationStore.load()

    private val _uiState = MutableStateFlow<GeminiUiState>(GeminiUiState.Idle)
    private val _preview = MutableStateFlow("")
    val preview = _preview.asStateFlow()
    private fun defaultModel() = settings.getString(WatchSettingsStore.KEY_MANUAL_MODEL, null)
        ?.takeIf(GeminiModelPolicy::isConversationModel) ?: GeminiModelPolicy.PRIMARY
    private val _configured = MutableStateFlow(defaultModel())
    val configured = _configured.asStateFlow()
    private val _activeModel = MutableStateFlow<String?>(null)
    val activeModel = _activeModel.asStateFlow()
    val uiState = _uiState.asStateFlow()

    private val _chatHistory = MutableStateFlow(restoredConversation.chatMessages)
    val chatHistory = _chatHistory.asStateFlow()

    private val _hasLocalApiKey = MutableStateFlow(keyStore.hasKey())
    val hasLocalApiKey = _hasLocalApiKey.asStateFlow()

    private val _preferPhone = MutableStateFlow(
        settings.getBoolean(WatchSettingsStore.KEY_USE_PHONE_FOR_GEMINI, false)
    )
    val preferPhone = _preferPhone.asStateFlow()

    private var conversationHistory: List<JSONObject> = restoredConversation.modelHistory
    private var activeTurn: Job? = null
    private var pendingVoice: String? = null // el «Transcribiendo…» que aún no tiene su texto
    private val turnSession = TurnSession()
    private val automaticSpeechGate = AutomaticSpeechGate()
    private var submittedAt = 0L
    internal var automaticGenerationRoute: GenerationRoute? = null

    fun consumeAutomaticSpeech(id: String): Boolean {
        return automaticSpeechGate.consume(id)
    }

    fun recordVoiceTiming(event: String, elapsedMillis: Long) {
        if (event == "live_audio_ms") UsageMeter(getApplication()).add(audioMs = elapsedMillis)
        val metadata = mutableMapOf<String, Any?>("elapsedMs" to elapsedMillis.coerceAtLeast(0L))
        if (event == "tts_started" && submittedAt > 0L) {
            metadata["sinceSubmissionMs"] = android.os.SystemClock.elapsedRealtime() - submittedAt
        }
        diagnostics.record(event, metadata)
    }
    fun beginVoiceInput(mode: VoiceInputMode) { diagnostics.beginInput(mode.storedValue) }
    private val settingsListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener {
            preferences, key ->
        if (key == WatchSettingsStore.KEY_MANUAL_MODEL || key == null) _configured.value = defaultModel()
        if (key == WatchSettingsStore.KEY_USE_PHONE_FOR_GEMINI) {
            _preferPhone.value = preferences.getBoolean(key, false)
        }
    }

    /** El teléfono también puede guardar o borrar la clave. */
    private val keyListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> _hasLocalApiKey.value = keyStore.hasKey() }

    init {
        settings.registerOnSharedPreferenceChangeListener(settingsListener)
        keyStore.listen(keyListener)
        migrateLegacyPlaintextKey(application)
        _hasLocalApiKey.value = keyStore.hasKey()
    }

    fun saveApiKey(apiKey: String): Result<Unit> = runCatching {
        keyStore.save(apiKey)
        diagnostics.record("watch_api_key_updated_locally")
        _hasLocalApiKey.value = true
        _uiState.value = GeminiUiState.Idle
    }

    fun clearApiKey() {
        keyStore.clear()
        diagnostics.record("watch_api_key_cleared_locally")
        _hasLocalApiKey.value = false
    }

    fun setPreferPhone(enabled: Boolean) {
        _preferPhone.value = enabled
        settings.edit()
            .putBoolean(WatchSettingsStore.KEY_USE_PHONE_FOR_GEMINI, enabled)
            .apply()
    }

    fun clearConversation() {
        invalidatePendingTurn()
        conversationHistory = emptyList()
        _chatHistory.value = emptyList()
        conversationStore.clear()
        diagnostics.record("conversation_cleared_manually")
        _uiState.value = GeminiUiState.Idle
    }

    fun onInactive() {
        conversationStore.markInactive()
    }

    fun onActive() {
        if (conversationStore.resumeAfterInactivity()) {
            invalidatePendingTurn()
            conversationHistory = emptyList()
            _chatHistory.value = emptyList()
            _uiState.value = GeminiUiState.Idle
            Log.i(LOG_TAG, "Conversation expired after app/display inactivity")
            diagnostics.record("conversation_expired_after_inactivity")
        }
    }

    fun showError(message: String) {
        diagnostics.conversation("error", message)
        _uiState.value = GeminiUiState.Error(message)
    }

    fun sendMessage(prompt: String) {
        val normalizedPrompt = prompt.trim()
        if (normalizedPrompt.isEmpty() || activeTurn?.isActive == true) return
        val generationRoute = automaticGenerationRoute // Freeze this turn; network changes affect the next one.
        submittedAt = android.os.SystemClock.elapsedRealtime()
        _preview.value = ""
        _activeModel.value = null
        identityAnswer(normalizedPrompt, _configured.value, _chatHistory.value)?.let { answer ->
            val updated = boundedUiHistory(_chatHistory.value + listOf(
                ChatMessage(normalizedPrompt, true),
                ChatMessage(answer, false, "local", RequestSource.WATCH, origin = ReplyOrigin(action = "identity"))
            ))
            _chatHistory.value = updated
            conversationStore.save(conversationHistory, updated)
            _uiState.value = GeminiUiState.Success(answer)
            return
        }
        diagnostics.conversation("user", normalizedPrompt)
        diagnostics.record("text_submitted")

        _chatHistory.value = boundedUiHistory(
            _chatHistory.value + ChatMessage(normalizedPrompt, isUser = true)
        )
        _uiState.value = GeminiUiState.Loading

        val session = turnSession.current
        activeTurn = viewModelScope.launch {
            try {
                val result = agentEngine.runTurn(
                    prompt = normalizedPrompt,
                    onModel = { model -> viewModelScope.launch {
                        if (turnSession.accepts(session)) {
                            _preview.value = ""
                            _activeModel.value = model
                        }
                    } },
                    preview = { text -> viewModelScope.launch {
                        if (turnSession.accepts(session) && _uiState.value is GeminiUiState.Loading) _preview.value = text
                    } },
                    committedHistory = conversationHistory,
                    allowRemote = generationRoute != GenerationRoute.OFFLINE,
                    preferPhone = generationRoute?.let { it == GenerationRoute.PHONE } ?: shouldUsePhoneForGeneration(
                        preferPhone = _preferPhone.value,
                        isAudioTurn = false,
                        hasLocalKey = keyStore.hasKey()
                    )
                )
                ensureActive()
                if (!turnSession.accepts(session)) return@launch
                conversationHistory = result.committedHistory
                logMetrics(result)
                val updatedChatHistory = boundedUiHistory(
                    _chatHistory.value + ChatMessage(
                        text = result.replyText,
                        isUser = false,
                        modelUsed = result.modelUsed,
                        origin = result.origin,
                        source = result.source
                    )
                )
                _chatHistory.value = updatedChatHistory
                conversationStore.save(conversationHistory, updatedChatHistory)
                _uiState.value = GeminiUiState.Success(result.replyText)
                diagnostics.conversation("assistant", result.replyText)
            } catch (error: CancellationException) {
                throw error
            } catch (error: GeminiApiException) {
                if (!turnSession.accepts(session)) return@launch
                diagnostics.record(
                    "gemini_api_error",
                    mapOf("status" to error.statusCode, "route" to "text")
                )
                Log.w(LOG_TAG, "Gemini API error ${error.statusCode}: ${error.userMessage}")
                _uiState.value = GeminiUiState.Error(error.userMessage)
            } catch (error: AgentException) {
                if (!turnSession.accepts(session)) return@launch
                diagnostics.record("agent_error", mapOf("type" to error.javaClass.simpleName, "route" to "text"))
                _uiState.value = GeminiUiState.Error(
                    error.localizedMessage ?: "El asistente no pudo completar la solicitud."
                )
            } catch (error: Exception) {
                if (!turnSession.accepts(session)) return@launch
                diagnostics.record("unexpected_error", mapOf("type" to error.javaClass.simpleName, "route" to "text"))
                Log.e(LOG_TAG, "Unexpected assistant error type=${error.javaClass.simpleName}")
                _uiState.value = GeminiUiState.Error(
                    "Ocurrió un error inesperado. Intenta nuevamente."
                )
            } finally {
                if (turnSession.accepts(session)) {
                    (_uiState.value as? GeminiUiState.Error)?.let { diagnostics.conversation("error", it.message) }
                    recordVoiceTiming("text_turn_finished", android.os.SystemClock.elapsedRealtime() - submittedAt)
                }
            }
        }
    }

    fun sendAudioMessage(wavAudio: ByteArray) {
        if (wavAudio.isEmpty() || activeTurn?.isActive == true) return
        _preview.value = ""
        _activeModel.value = null
        submittedAt = android.os.SystemClock.elapsedRealtime()
        diagnostics.record("audio_submitted", mapOf("bytes" to wavAudio.size))

        val pending = ChatMessage(VOICE_MESSAGE_PENDING, isUser = true)
        pendingVoice = pending.id
        _chatHistory.value = boundedUiHistory(_chatHistory.value + pending)
        _uiState.value = GeminiUiState.Loading

        val session = turnSession.current
        activeTurn = viewModelScope.launch {
            try {
                val result = agentEngine.runAudioTurn(
                    wavAudio = wavAudio,
                    onModel = { model -> viewModelScope.launch {
                        if (turnSession.accepts(session)) _activeModel.value = model
                    } },
                    committedHistory = conversationHistory,
                    preferPhone = shouldUsePhoneForGeneration(
                        preferPhone = _preferPhone.value,
                        isAudioTurn = true,
                        hasLocalKey = keyStore.hasKey()
                    )
                )
                ensureActive()
                if (!turnSession.accepts(session)) return@launch
                conversationHistory = result.committedHistory
                logMetrics(result)
                val transcript = result.voiceTranscript?.trim()?.takeIf(String::isNotBlank)
                transcript?.let { diagnostics.conversation("user", it) }
                settleVoice(transcript ?: VOICE_MESSAGE)
                _chatHistory.value = boundedUiHistory(
                    _chatHistory.value + ChatMessage(
                        text = result.replyText,
                        isUser = false,
                        modelUsed = result.modelUsed,
                        origin = result.origin,
                        source = result.source
                    )
                )
                conversationStore.save(conversationHistory, _chatHistory.value)
                _uiState.value = GeminiUiState.Success(result.replyText)
                diagnostics.conversation("assistant", result.replyText)
            } catch (error: CancellationException) {
                throw error
            } catch (error: GeminiApiException) {
                if (!turnSession.accepts(session)) return@launch
                diagnostics.record(
                    "gemini_api_error",
                    mapOf("status" to error.statusCode, "route" to "audio")
                )
                Log.w(LOG_TAG, "Gemini API error ${error.statusCode}: ${error.userMessage}")
                settleVoice(null)
                _uiState.value = GeminiUiState.Error(error.userMessage)
            } catch (error: AgentException) {
                if (!turnSession.accepts(session)) return@launch
                diagnostics.record("agent_error", mapOf("type" to error.javaClass.simpleName, "route" to "audio"))
                settleVoice(null)
                _uiState.value = GeminiUiState.Error(
                    error.localizedMessage ?: "El asistente no pudo completar la solicitud."
                )
            } catch (error: Exception) {
                if (!turnSession.accepts(session)) return@launch
                diagnostics.record("unexpected_error", mapOf("type" to error.javaClass.simpleName, "route" to "audio"))
                Log.e(LOG_TAG, "Unexpected audio assistant error type=${error.javaClass.simpleName}")
                settleVoice(null)
                _uiState.value = GeminiUiState.Error(
                    "Ocurrió un error al procesar la instrucción de voz."
                )
            } finally {
                if (turnSession.accepts(session)) {
                    (_uiState.value as? GeminiUiState.Error)?.let { diagnostics.conversation("error", it.message) }
                    recordVoiceTiming("audio_turn_finished", android.os.SystemClock.elapsedRealtime() - submittedAt)
                }
            }
        }
    }

    private fun invalidatePendingTurn() {
        turnSession.invalidate()
        activeTurn?.cancel()
        activeTurn = null
        settleVoice(null)
    }

    /** Pone su texto al mensaje de voz pendiente o, si no hay nada que enseñar, lo quita. */
    private fun settleVoice(text: String?) {
        val id = pendingVoice ?: return
        pendingVoice = null
        _chatHistory.value = settleVoice(_chatHistory.value, id, text)
    }

    fun cancelForNewInput() {
        diagnostics.record("turn_cancelled_for_new_input", mapOf("wasRunning" to (activeTurn?.isActive == true)))
        invalidatePendingTurn()
        _uiState.value = GeminiUiState.Idle
        // Already-dispatched external actions cannot be undone. Never replay the old prompt.
    }

    private fun boundedUiHistory(messages: List<ChatMessage>): List<ChatMessage> =
        messages.takeLast(MAX_UI_MESSAGES)

    private fun logMetrics(result: com.oficial.gemini.agent.AgentTurnResult) {
        recordVoiceTiming("reply_ready", android.os.SystemClock.elapsedRealtime() - submittedAt)
        Log.i(
            PERFORMANCE_LOG_TAG,
            "source=${result.source} model=${result.modelUsed} " +
                "totalMs=${result.metrics.totalMillis} " +
                "transcriptionMs=${result.metrics.transcriptionMillis} " +
                "encodingMs=${result.metrics.audioEncodingMillis} " +
                "remoteMs=${result.metrics.remoteMillis} " +
                "toolMs=${result.metrics.toolMillis} rounds=${result.metrics.rounds}"
        )
        diagnostics.record(
            "assistant_turn",
            mapOf(
                "source" to result.source.name,
                "model" to result.modelUsed,
                "totalMs" to result.metrics.totalMillis,
                "transcriptionMs" to result.metrics.transcriptionMillis,
                "encodingMs" to result.metrics.audioEncodingMillis,
                "remoteMs" to result.metrics.remoteMillis,
                "toolMs" to result.metrics.toolMillis,
                "rounds" to result.metrics.rounds
            )
        )
    }

    private fun migrateLegacyPlaintextKey(context: Context) {
        val legacySettings = context.getSharedPreferences(
            LEGACY_SETTINGS_PREFERENCES,
            Context.MODE_PRIVATE
        )
        val legacyKey = legacySettings.getString(LEGACY_API_KEY, null)?.trim()
        if (!legacyKey.isNullOrEmpty() && !keyStore.hasKey()) {
            runCatching { keyStore.save(legacyKey) }
                .onFailure { Log.w(LOG_TAG, "Could not encrypt the legacy API key", it) }
        }
        if (legacySettings.contains(LEGACY_API_KEY) && !keyStore.load().isNullOrBlank()) {
            legacySettings.edit().remove(LEGACY_API_KEY).apply()
        }
    }

    override fun onCleared() {
        settings.unregisterOnSharedPreferenceChangeListener(settingsListener)
        keyStore.unlisten(keyListener)
    }

    private companion object {
        const val LOG_TAG = "GeminiAssistant"
        const val PERFORMANCE_LOG_TAG = "GeminiPerformance"
        const val MAX_UI_MESSAGES = 20
        const val LEGACY_SETTINGS_PREFERENCES = "gemini_settings"
        const val LEGACY_API_KEY = "custom_api_key"
    }
}

private const val VOICE_MESSAGE_PENDING = "🎤 Transcribiendo…"
private const val VOICE_MESSAGE = "🎤 Mensaje de voz"
/** Lo que se guarda en vez de las palabras de un mensaje de voz. */
internal val VOICE_MESSAGES = setOf(VOICE_MESSAGE_PENDING, VOICE_MESSAGE)

internal fun settleVoice(chat: List<ChatMessage>, id: String, text: String?): List<ChatMessage> =
    chat.mapNotNull { if (it.id != id) it else text?.let { said -> it.copy(text = said) } }

internal fun shouldUsePhoneForGeneration(
    preferPhone: Boolean,
    isAudioTurn: Boolean,
    hasLocalKey: Boolean
): Boolean = !hasLocalKey || preferPhone

data class ChatMessage(
    val text: String,
    val isUser: Boolean,
    val modelUsed: String? = null,
    val source: RequestSource? = null,
    val id: String = java.util.UUID.randomUUID().toString(),
    val origin: ReplyOrigin = ReplyOrigin()
)

sealed class GeminiUiState {
    data object Idle : GeminiUiState()
    data object Loading : GeminiUiState()
    data class Success(val replyText: String, val id: String = java.util.UUID.randomUUID().toString()) : GeminiUiState()
    data class Error(val message: String) : GeminiUiState()
}

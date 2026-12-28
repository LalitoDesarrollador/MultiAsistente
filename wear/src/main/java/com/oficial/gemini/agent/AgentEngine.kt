package com.oficial.gemini.agent

import android.app.Application
import android.os.SystemClock
import com.oficial.gemini.core.idioma.Idioma
import com.oficial.gemini.core.idioma.traducir
import com.oficial.gemini.core.network.GeminiApiException
import com.oficial.gemini.core.network.GeminiFunctionCall
import com.oficial.gemini.core.network.GeminiHttpTransport
import com.oficial.gemini.core.network.GeminiProtocol
import com.oficial.gemini.core.network.GeminiModelPolicy
import com.oficial.gemini.presentation.WatchSettingsStore
import com.oficial.gemini.core.security.ApiKeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import com.oficial.gemini.presentation.DiagnosticStore
import org.json.JSONArray
import org.json.JSONObject

class AgentEngine(application: Application) {
    private val keyStore = ApiKeyStore(application)
    private val phoneProxy = PhoneProxyClient(application)
    private val directTransport = GeminiHttpTransport()
    private val tools = WearToolRegistry(application)
    private val usage = com.oficial.gemini.presentation.UsageMeter(application)
    private val quotaGate = QuotaGate(application)
    private val settingsStore = WatchSettingsStore(application)
    private val diagnostics = DiagnosticStore(application)

    suspend fun runTurn(
        prompt: String,
        committedHistory: List<JSONObject>,
        preferPhone: Boolean,
        allowRemote: Boolean = true,
        onModel: (String) -> Unit = {},
        preview: ((String) -> Unit)? = null
    ): AgentTurnResult {
        if (prompt.isBlank()) throw AgentException("No escuché ninguna solicitud.")
        FastCommandRouter.route(prompt)?.let { command ->
            val constrained = constrainToolDestination(command.toolName, command.arguments, prompt)
            return executeFastCommand(
                prompt = prompt,
                command = command.copy(toolName = constrained.toolName, arguments = constrained.arguments),
                committedHistory = committedHistory
            )
        }
        if (!allowRemote) throw AgentException("No hay una conexión a internet disponible. Puedo ejecutar comandos locales como temporizadores, alarmas o abrir apps del reloj.")
        return runContentTurn(
            userContent = GeminiProtocol.userTextContent(prompt),
            committedHistory = committedHistory,
            preferPhone = preferPhone,
            modelChain = GeminiModelPolicy.chain(settingsStore.load().manualModel),
            isAudioTurn = false,
            selectedToolNames = FastCommandRouter.relevantTools(prompt, committedHistory),
            onModel = onModel,
            preview = preview
        )
    }

    suspend fun runAudioTurn(
        wavAudio: ByteArray,
        committedHistory: List<JSONObject>,
        preferPhone: Boolean,
        onModel: (String) -> Unit = {}
    ): AgentTurnResult {
        if (wavAudio.isEmpty()) throw AgentException("No se capturó audio.")
        val turnStartedAt = SystemClock.elapsedRealtime()
        val encodingStartedAt = SystemClock.elapsedRealtime()
        val encoded = withContext(Dispatchers.Default) {
            AacAudioEncoder.encodeOrKeepWav(wavAudio)
        }
        val encodingMillis = SystemClock.elapsedRealtime() - encodingStartedAt
        diagnostics.record("audio_encoded", mapOf("elapsedMs" to encodingMillis, "bytes" to encoded.bytes.size))

        val result = runContentTurn(
            userContent = GeminiProtocol.userAudioContent(encoded.bytes, encoded.mimeType),
            committedHistory = committedHistory,
            preferPhone = preferPhone || !keyStore.hasKey(),
            modelChain = GeminiModelPolicy.chain(settingsStore.load().manualModel),
            isAudioTurn = true,
            onModel = onModel,
            selectedToolNames = ALL_TOOL_NAMES
        )
        return result.copy(
            metrics = result.metrics.copy(
                totalMillis = SystemClock.elapsedRealtime() - turnStartedAt,
                audioEncodingMillis = encodingMillis
            )
        )
    }

    private suspend fun runContentTurn(
        userContent: JSONObject,
        committedHistory: List<JSONObject>,
        preferPhone: Boolean,
        modelChain: List<String>,
        isAudioTurn: Boolean,
        selectedToolNames: Set<String>,
        onModel: (String) -> Unit,
        initialVoiceTranscript: String? = null,
        preview: ((String) -> Unit)? = null
    ): AgentTurnResult = withContext(Dispatchers.IO) {
        val execution = TurnExecution(if (isAudioTurn) 20_000L else 15_000L, SystemClock::elapsedRealtime)
        var activeModel = modelChain.first()
        var activeSource = if (preferPhone) RequestSource.PHONE else RequestSource.WATCH
        fun partialResult() = AgentTurnResult(
            replyText = execution.partialReply(), modelUsed = activeModel, source = activeSource,
            committedHistory = trimHistory(committedHistory + listOf(
                if (isAudioTurn) GeminiProtocol.userTextContent("Solicitud de voz con resultado parcial") else userContent,
                GeminiProtocol.modelTextContent(execution.partialReply())), null),
            metrics = AgentTurnMetrics(execution.elapsedMillis, remoteMillis = execution.remoteMillis,
                toolMillis = execution.toolMillis, rounds = execution.rounds)
        )
        try {
            val result = withTimeoutOrNull(execution.remainingMillis) {
                runModelChain(modelChain, execution, shouldRetry = { error ->
                    when (error) {
                        is ModelCoolingDown -> true
                        is GeminiApiException -> {
                            registerQuotaError(error.statusCode, error.retryAfterMillis) { quotaGate.block(activeModel, it) }
                            shouldTryNextModel(error.statusCode)
                        }
                        is PhoneProxyException -> {
                            registerQuotaError(error.httpStatus, error.retryAfterMillis) { quotaGate.block(activeModel, it) }
                            shouldTryNextModel(error.httpStatus)
                        }
                        else -> false
                    }
                }) { modelName ->
                    activeModel = modelName
                    quotaGate.remainingMessage(modelName)?.let { throw ModelCoolingDown(it) }
                    onModel(modelName)
                    runWithModel(
                        modelName = modelName,
                        userContent = userContent,
                        committedHistory = committedHistory,
                        preferPhone = preferPhone,
                        isAudioTurn = isAudioTurn,
                        selectedToolNames = selectedToolNames,
                        initialVoiceTranscript = initialVoiceTranscript,
                        execution = execution,
                        preview = preview?.takeIf { selectedToolNames.isEmpty() && modelName == GeminiModelPolicy.PRIMARY },
                        onSource = { activeSource = it }
                    )
                }
            }
            if (result != null) return@withContext result
            throw AgentException("Se agotó el tiempo de respuesta. Intenta de nuevo en un momento.")
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            diagnostics.record("turn_incomplete", mapOf("model" to activeModel,
                "totalMs" to execution.elapsedMillis, "remoteMs" to execution.remoteMillis,
                "toolMs" to execution.toolMillis, "rounds" to execution.rounds,
                "actionStarted" to execution.actionStarted, "type" to error.javaClass.simpleName))
            if (execution.actionStarted) return@withContext partialResult()
            when (error) {
                is PhoneProxyException -> throw AgentException(error.message)
                is ModelCoolingDown -> throw AgentException(error.message.orEmpty())
                else -> throw error
            }
        }
    }

    private suspend fun runWithModel(
        modelName: String,
        userContent: JSONObject,
        committedHistory: List<JSONObject>,
        preferPhone: Boolean,
        isAudioTurn: Boolean,
        selectedToolNames: Set<String>,
        initialVoiceTranscript: String?,
        execution: TurnExecution,
        preview: ((String) -> Unit)?,
        onSource: (RequestSource) -> Unit
    ): AgentTurnResult {
        val workingHistory = committedHistory
            .map { JSONObject(it.toString()) }
            .toMutableList()
            .apply { add(JSONObject(userContent.toString())) }
        var source = if (preferPhone) RequestSource.PHONE else RequestSource.WATCH
        var voiceTranscript: String? = initialVoiceTranscript
        var needsVoiceTranscript = isAudioTurn

        repeat(MAX_TOOL_ROUNDS) {
            currentCoroutineContext().ensureActive()
            if (execution.remainingMillis < 2_000L) throw AgentException("Se agotó el tiempo disponible para Gemini.")
            execution.rounds += 1
            val declarations = tools.declarationsFor(selectedToolNames)
            if (needsVoiceTranscript) {
                declarations.put(JSONObject(VOICE_TRANSCRIPT_DECLARATION.toString()))
            }
            val request = GeminiProtocol.createRequest(
                contents = JSONArray().apply { workingHistory.forEach(::put) },
                systemInstruction = systemInstruction() +
                    if (needsVoiceTranscript) " $AUDIO_MARKER_START $AUDIO_INSTRUCTION $AUDIO_MARKER_END" else "",
                functionDeclarations = declarations,
                modelName = modelName
            ).toString()

            var rawResponse: String
            val remoteStartedAt = SystemClock.elapsedRealtime()
            diagnostics.record("generation_started", mapOf("model" to modelName, "viaPhone" to preferPhone, "round" to execution.rounds))
            try {
            if (preferPhone) {
                try {
                    val proxyResult = phoneProxy.generate(modelName, request)
                    rawResponse = proxyResult.body
                    source = RequestSource.PHONE
                    proxyResult.transcript?.let { transcript ->
                        voiceTranscript = transcript
                        needsVoiceTranscript = false
                        replaceAudioWithTranscript(workingHistory, transcript)
                    }
                } catch (proxyError: PhoneProxyException) {
                    if (!canFallbackToWatch(proxyError.code)) throw proxyError
                    val localKey = keyStore.load()
                    if (localKey.isNullOrBlank()) throw proxyError
                    rawResponse = directTransport.generateCancellable(modelName, localKey, request, execution.remainingMillis, preview)
                    source = RequestSource.WATCH
                }
            } else {
                val localKey = keyStore.load()
                if (localKey.isNullOrBlank()) {
                    throw AgentException(
                        if (keyStore.hasKey()) "No pude abrir la API key guardada. Desbloquea el reloj y vuelve a intentarlo; no se borró tu clave."
                        else "Configura tu API key en los ajustes o instala la app complementaria."
                    )
                }
                rawResponse = directTransport.generateCancellable(modelName, localKey, request, execution.remainingMillis, preview)
                source = RequestSource.WATCH
            }
            } finally {
                execution.remoteMillis += SystemClock.elapsedRealtime() - remoteStartedAt
                diagnostics.record("generation_finished", mapOf("elapsedMs" to (SystemClock.elapsedRealtime() - remoteStartedAt), "model" to modelName))
                onSource(source)
            }
            currentCoroutineContext().ensureActive()

            usage.add(model = modelName, raw = rawResponse)
            val response = GeminiProtocol.parseResponse(rawResponse)
            workingHistory.add(response.modelContent)

            if (response.functionCalls.isEmpty()) {
                val reply = response.text.ifBlank {
                    throw AgentException("Gemini terminó sin producir una respuesta.")
                }
                return AgentTurnResult(
                    replyText = reply,
                    modelUsed = response.modelVersion ?: modelName,
                    source = source,
                    committedHistory = trimHistory(workingHistory, voiceTranscript),
                    voiceTranscript = voiceTranscript,
                    metrics = AgentTurnMetrics(
                        totalMillis = execution.elapsedMillis,
                        remoteMillis = execution.remoteMillis,
                        toolMillis = execution.toolMillis,
                        rounds = execution.rounds
                    )
                )
            }

            val toolsStartedAt = SystemClock.elapsedRealtime()
            // La transcripción puede venir después de la acción, y la acción necesita saber qué se dijo.
            spokenTranscript(response.functionCalls)?.let { voiceTranscript = it }
            val prompt = saidByUser(userContent, voiceTranscript)
            val functionResults = try { response.functionCalls.map { call ->
                currentCoroutineContext().ensureActive()
                if (execution.remainingMillis == 0L) throw AgentException("Se agotó el tiempo disponible.")
                if (call.name == VOICE_TRANSCRIPT_TOOL) {
                    call to JSONObject().put("status", "ok")
                } else {
                    if (call.name == "control_home_device" && !execution.claimHomeAction(call.arguments.optString("action"),
                            call.arguments.optString("target"))) {
                        return@map call to JSONObject().put("status", "error").put("message", "No repetí la orden de Google Home en esta solicitud.")
                    }
                    val constrained = constrainToolDestination(call.name, call.arguments, prompt)
                    if (constrained.toolName !in setOf("get_current_datetime", "get_battery_level")) execution.actionStarted = true
                    val actionStartedAt = SystemClock.elapsedRealtime()
                    diagnostics.record("agent_tool_started", mapOf("tool" to call.name))
                    diagnostics.record("tool_destination", mapOf("tool" to constrained.toolName, "device" to constrained.arguments.optString("device", "default")))
                    val result = try { tools.execute(constrained.toolName, constrained.arguments) } finally {
                        diagnostics.record("agent_tool_finished", mapOf("tool" to call.name, "elapsedMs" to (SystemClock.elapsedRealtime() - actionStartedAt)))
                    }
                    result.optString("message").takeIf(String::isNotBlank)?.let(execution.actionMessages::add)
                    call to result
                }
            } } finally {
                execution.toolMillis += SystemClock.elapsedRealtime() - toolsStartedAt
            }
            workingHistory.add(GeminiProtocol.functionResponsesContent(functionResults))

            val immediateReply = directToolReply(functionResults)
                ?: directVoiceTextReply(response.text, functionResults)
            immediateReply?.let { reply ->
                return AgentTurnResult(
                    replyText = reply,
                    modelUsed = response.modelVersion ?: modelName,
                    source = source,
                    committedHistory = trimHistory(workingHistory, voiceTranscript),
                    voiceTranscript = voiceTranscript,
                    metrics = AgentTurnMetrics(
                        totalMillis = execution.elapsedMillis,
                        remoteMillis = execution.remoteMillis,
                        toolMillis = execution.toolMillis,
                        rounds = execution.rounds
                    )
                )
            }
        }

        throw AgentException("El asistente encadenó demasiadas acciones. Intenta simplificar la orden.")
    }

    private suspend fun executeFastCommand(
        prompt: String,
        command: FastCommand,
        committedHistory: List<JSONObject>,
        voiceTranscript: String? = null,
        turnStartedAt: Long = SystemClock.elapsedRealtime(),
        transcriptionMillis: Long = 0L
    ): AgentTurnResult = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        val toolStartedAt = SystemClock.elapsedRealtime()
        diagnostics.record("local_tool_started", mapOf("tool" to command.toolName))
        val result = try { tools.execute(command.toolName, command.arguments) } finally {
            diagnostics.record("local_tool_finished", mapOf("tool" to command.toolName, "elapsedMs" to (SystemClock.elapsedRealtime() - toolStartedAt)))
        }
        val toolMillis = SystemClock.elapsedRealtime() - toolStartedAt
        val reply = FastCommandRouter.reply(command, result)
        val history = committedHistory
            .map { JSONObject(it.toString()) }
            .toMutableList()
            .apply {
                add(GeminiProtocol.userTextContent(prompt))
                add(GeminiProtocol.modelTextContent(reply))
            }
        AgentTurnResult(
            replyText = reply,
            modelUsed = "local",
            source = command.destination(),
            origin = ReplyOrigin(action = command.toolName),
            committedHistory = trimHistory(history, voiceTranscript),
            voiceTranscript = voiceTranscript,
            metrics = AgentTurnMetrics(
                totalMillis = SystemClock.elapsedRealtime() - turnStartedAt,
                transcriptionMillis = transcriptionMillis,
                remoteMillis = 0L,
                toolMillis = toolMillis,
                rounds = 0
            )
        )
    }

    private fun replaceAudioWithTranscript(
        history: MutableList<JSONObject>,
        transcript: String
    ) {
        for (index in history.indices.reversed()) {
            val parts = history[index].optJSONArray("parts") ?: continue
            val containsAudio = (0 until parts.length()).any { partIndex ->
                parts.optJSONObject(partIndex)?.has("inlineData") == true
            }
            if (containsAudio) {
                history[index] = GeminiProtocol.userTextContent(transcript)
                return
            }
        }
    }

    private fun trimHistory(
        history: List<JSONObject>,
        voiceTranscript: String?
    ): List<JSONObject> {
        val trimmed = history
            .mapNotNull { sanitizeContent(it, voiceTranscript) }
            .takeLast(MAX_HISTORY_CONTENTS)
            .toMutableList()
        while (trimmed.isNotEmpty() && !isSafeHistoryStart(trimmed.first())) {
            trimmed.removeAt(0)
        }
        return trimmed.map { JSONObject(it.toString()) }
    }

    private fun sanitizeContent(
        content: JSONObject,
        voiceTranscript: String?
    ): JSONObject? {
        val copy = JSONObject(content.toString())
        val parts = copy.optJSONArray("parts") ?: return copy
        val containsInlineAudio = (0 until parts.length()).any { index ->
            parts.optJSONObject(index)?.has("inlineData") == true
        }
        if (containsInlineAudio && !voiceTranscript.isNullOrBlank()) {
            return GeminiProtocol.userTextContent(voiceTranscript)
        }

        val sanitizedParts = JSONArray()
        for (index in 0 until parts.length()) {
            val part = parts.optJSONObject(index) ?: continue
            val functionCallName = part.optJSONObject("functionCall")?.optString("name")
            val functionResponseName = part.optJSONObject("functionResponse")?.optString("name")
            if (
                !part.has("inlineData") &&
                functionCallName != VOICE_TRANSCRIPT_TOOL &&
                functionResponseName != VOICE_TRANSCRIPT_TOOL
            ) {
                sanitizedParts.put(JSONObject(part.toString()))
            }
        }
        if (sanitizedParts.length() == 0) return null
        copy.put("parts", sanitizedParts)
        return copy
    }

    private fun isSafeHistoryStart(content: JSONObject): Boolean {
        if (content.optString("role") != "user") return false
        val parts = content.optJSONArray("parts") ?: return false
        if (parts.length() == 0) return false
        return parts.optJSONObject(0)?.has("text") == true
    }

    /** Las instrucciones y las herramientas siguen en español: solo cambia el idioma en que debe contestar. */
    private fun systemInstruction() = if (!Idioma.ingles) SYSTEM_INSTRUCTION
        else SYSTEM_INSTRUCTION.replace("Responde en español", "Responde en inglés") + ENGLISH_INSTRUCTION

    private companion object {
        const val ENGLISH_INSTRUCTION = " The user speaks English. Always answer in English, even though these instructions, " +
            "the tools and their results are written in Spanish: translate results faithfully. Keep the names of contacts, apps, playlists and devices exactly as the user said them."
        const val MAX_TOOL_ROUNDS = 2
        const val MAX_HISTORY_CONTENTS = com.oficial.gemini.presentation.ConversationSessionPolicy.MAX_MODEL_CONTENTS
        val ALL_TOOL_NAMES = setOf(
            "get_current_datetime",
            "get_battery_level",
            "set_alarm",
            "set_timer",
            "show_alarms",
            "create_calendar_event",
            "open_system_settings",
            "create_reminder",
            "dial_phone",
            "compose_message",
            "control_media",
            "poweramp_playlist",
            "open_app",
            "open_google_home",
            "close_assistant",
            "clear_conversation",
            "control_home_device",
            "search_places",
            "start_navigation"
        )
        val VOICE_TRANSCRIPT_DECLARATION = functionDeclaration(
            name = VOICE_TRANSCRIPT_TOOL,
            description = "Registra la transcripción literal de la instrucción de voz actual.",
            properties = JSONObject().put(
                "transcript",
                stringProperty("Texto exacto pronunciado por el usuario, sin responderlo.")
            ),
            required = listOf("transcript")
        )
        const val AUDIO_INSTRUCTION =
            "Esta entrada contiene audio. En tu primera respuesta llama siempre a " +
                "record_voice_transcript con lo que escuchaste. Puedes llamar en paralelo a " +
                "las demás herramientas necesarias. Si no necesitas otra herramienta, incluye " +
                "también la respuesta final como texto en esta misma respuesta. No inventes " +
                "palabras que no sean audibles."
        const val AUDIO_MARKER_START = "[[VOICE_AUDIO_START]]"
        const val AUDIO_MARKER_END = "[[VOICE_AUDIO_END]]"
        const val SYSTEM_INSTRUCTION =
            "Eres un asistente de voz que funciona en un reloj Wear OS. Responde en español " +
                "de forma breve, clara y natural: normalmente una o dos frases. Usa las " +
                "herramientas cuando la petición implique datos o acciones del dispositivo. " +
                "Nunca inventes la fecha, hora, batería ni el resultado de una acción. Para " +
                "cada acción, describe fielmente el resultado devuelto por la herramienta: no " +
                "pidas confirmación si la herramienta indica que ya se ejecutó. Los recordatorios " +
                "por alarma ocurren la próxima vez que llegue esa hora; usa calendario si el " +
                "usuario pidió una fecha posterior. " +
                "No puedes modificar ni borrar alarmas existentes. Si el usuario pide cambiar una, " +
                "explica la limitación y ofrece abrir la lista; no crees otra fingiendo modificarla. " +
                "Cuando una herramienta acepte device, usa phone sólo si el usuario menciona el teléfono; en otro caso usa watch. " +
                "Excepciones: las playlists de Poweramp siempre usan phone; control_media sin destino usa phone para reproducción y watch para volumen. " +
                "Si pide Poweramp usa control_media con player=poweramp y phone. Para listas de reproducción usa poweramp_playlist; nunca inventes que una lista existe. " +
                "Salvo control_home_device, las herramientas sin parámetro device sólo actúan en el reloj: nunca las uses para actuar en el teléfono. " +
                "control_home_device actúa sobre la casa mediante el auxiliar; para la TV no uses control_media. " +
                "No uses formato Markdown complejo. No tienes acceso a datos meteorológicos actuales; " +
                "si te preguntan por ellos, indícalo claramente y no los inventes."
    }
}

internal fun shouldTryNextModel(statusCode: Int?): Boolean =
    statusCode in setOf(404, 429, 500, 503)

internal fun registerQuotaError(status: Int?, retryAfterMillis: Long?, block: (Long?) -> Unit) {
    if (status == 429) block(retryAfterMillis)
}

internal fun canFallbackToWatch(phoneErrorCode: String): Boolean =
    phoneErrorCode == "phone_unavailable"

internal fun directToolReply(
    functionResults: List<Pair<GeminiFunctionCall, JSONObject>>
): String? {
    val actionable = functionResults.filterNot { it.first.name == "record_voice_transcript" }
    if (actionable.isEmpty()) return null
    val messages = actionable.map { (_, result) ->
        result.optString("message").trim().takeIf(String::isNotBlank)?.let(::traducir) ?: return null
    }
    return messages.distinct().joinToString(" ")
}

internal fun directVoiceTextReply(
    responseText: String,
    functionResults: List<Pair<GeminiFunctionCall, JSONObject>>
): String? {
    if (functionResults.isEmpty()) return null
    if (functionResults.any { it.first.name != "record_voice_transcript" }) return null
    return responseText.trim().takeIf(String::isNotBlank)
}

private class QuotaGate(application: Application) {
    private val preferences = application.getSharedPreferences(
        PREFS,
        android.content.Context.MODE_PRIVATE
    )

    fun block(modelName: String, serverDelayMillis: Long?) {
        val delay = (serverDelayMillis ?: DEFAULT_COOLDOWN_MS)
            .coerceIn(MIN_COOLDOWN_MS, MAX_COOLDOWN_MS)
        val until = System.currentTimeMillis() + delay
        val key = "$KEY_UNTIL:$modelName"
        if (until > preferences.getLong(key, 0L)) {
            preferences.edit().putLong(key, until).apply()
        }
    }

    fun remainingMessage(modelName: String): String? {
        val now = System.currentTimeMillis()
        val key = "$KEY_UNTIL:$modelName"
        val storedUntil = preferences.getLong(key, 0L)
        var remaining = storedUntil - now
        if (remaining <= 0L) return null
        if (remaining > MAX_COOLDOWN_MS) {
            remaining = MAX_COOLDOWN_MS
            preferences.edit().putLong(key, now + remaining).apply()
        }
        val seconds = ((remaining + 999L) / 1_000L).coerceAtLeast(1L)
        return "$modelName pidió esperar. No se enviará otra solicitud a este modelo durante $seconds segundos."
    }

    private companion object {
        const val PREFS = "gemini_quota_guard"
        const val KEY_UNTIL = "blocked_until"
        const val DEFAULT_COOLDOWN_MS = 60_000L
        const val MIN_COOLDOWN_MS = 10_000L
        const val MAX_COOLDOWN_MS = 60_000L
    }
}

data class AgentTurnResult(
    val replyText: String,
    val modelUsed: String,
    val source: RequestSource,
    val committedHistory: List<JSONObject>,
    val voiceTranscript: String? = null,
    val metrics: AgentTurnMetrics,
    val origin: ReplyOrigin = ReplyOrigin()
)

data class AgentTurnMetrics(
    val totalMillis: Long,
    val transcriptionMillis: Long = 0L,
    val audioEncodingMillis: Long = 0L,
    val remoteMillis: Long,
    val toolMillis: Long,
    val rounds: Int
)

enum class RequestSource {
    WATCH,
    PHONE
}

class AgentException(message: String) : Exception(message)

private class ModelCoolingDown(message: String) : Exception(message)

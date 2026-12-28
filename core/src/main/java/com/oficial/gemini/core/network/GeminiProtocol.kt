package com.oficial.gemini.core.network

import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

data class GeminiFunctionCall(
    val id: String?,
    val name: String,
    val arguments: JSONObject
)

data class GeminiModelResponse(
    val modelContent: JSONObject,
    val text: String,
    val functionCalls: List<GeminiFunctionCall>,
    val modelVersion: String? = null
)

object GeminiProtocol {
    fun containsWavAudio(requestBody: String): Boolean =
        containsAudio(requestBody, "audio/wav")

    fun containsAudio(requestBody: String, mimeType: String? = null): Boolean {
        val contents = runCatching {
            JSONObject(requestBody).optJSONArray("contents")
        }.getOrNull() ?: return false
        for (contentIndex in 0 until contents.length()) {
            val parts = contents.optJSONObject(contentIndex)?.optJSONArray("parts") ?: continue
            for (partIndex in 0 until parts.length()) {
                val inlineMimeType = parts.optJSONObject(partIndex)
                    ?.optJSONObject("inlineData")
                    ?.optString("mimeType")
                if (
                    inlineMimeType?.startsWith("audio/") == true &&
                    (mimeType == null || inlineMimeType == mimeType)
                ) return true
            }
        }
        return false
    }

    fun createRequest(
        contents: JSONArray,
        systemInstruction: String,
        functionDeclarations: JSONArray,
        modelName: String? = null
    ): JSONObject = JSONObject()
        .put("contents", contents)
        .put(
            "systemInstruction",
            JSONObject()
                .put("role", "system")
                .put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
        )
        .apply {
            if (functionDeclarations.length() > 0) {
                put(
                    "tools",
                    JSONArray().put(
                        JSONObject().put("functionDeclarations", functionDeclarations)
                    )
                )
            }
        }
        .put(
            "generationConfig",
            JSONObject()
                .put("maxOutputTokens", 512)
                .apply {
                    GeminiModelPolicy.thinkingLevel(modelName)?.let { level ->
                        put("thinkingConfig", JSONObject().put("thinkingLevel", level))
                    }
                }
        )
        .put("store", false)

    fun parseResponse(rawResponse: String): GeminiModelResponse {
        val root = JSONObject(rawResponse)
        val candidates = root.optJSONArray("candidates")
        if (candidates == null || candidates.length() == 0) {
            val blocked = root.optJSONObject("promptFeedback")?.optString("blockReason")
            throw GeminiApiException(
                statusCode = 422,
                userMessage = if (blocked.isNullOrBlank()) {
                    "Gemini no devolvió una respuesta."
                } else {
                    "Gemini bloqueó la solicitud: $blocked."
                }
            )
        }

        val candidate = candidates.getJSONObject(0)
        val finishReason = candidate.optString("finishReason")
        // Never execute an action from a truncated or rejected candidate, even if it
        // contains a syntactically valid function call. Do not retry it automatically.
        if (finishReason.isNotBlank() && finishReason != "STOP") {
            throw GeminiApiException(
                422,
                if (finishReason == "MAX_TOKENS") {
                    "Gemini alcanzó el límite de respuesta. No se ejecutaron acciones de esta respuesta; prueba una petición más breve."
                } else {
                    "Gemini no pudo completar la respuesta ($finishReason)."
                }
            )
        }
        val content = candidate.optJSONObject("content")
            ?: throw GeminiApiException(422, "Gemini devolvió una respuesta incompleta.")
        val parts = content.optJSONArray("parts") ?: JSONArray()
        val text = buildString {
            for (index in 0 until parts.length()) {
                val part = parts.optJSONObject(index) ?: continue
                if (part.optBoolean("thought", false)) continue
                val value = part.optString("text")
                if (value.isNotBlank()) {
                    if (isNotEmpty()) append('\n')
                    append(value)
                }
            }
        }.trim()

        val calls = buildList {
            for (index in 0 until parts.length()) {
                val functionCall = parts.optJSONObject(index)
                    ?.optJSONObject("functionCall")
                    ?: continue
                val name = functionCall.optString("name")
                if (name.isBlank()) continue
                add(
                    GeminiFunctionCall(
                        id = functionCall.optString("id").takeIf { it.isNotBlank() },
                        name = name,
                        arguments = functionCall.optJSONObject("args") ?: JSONObject()
                    )
                )
            }
        }

        return GeminiModelResponse(
            modelContent = JSONObject(content.toString()),
            text = text,
            functionCalls = calls,
            modelVersion = root.optString("modelVersion").removePrefix("models/")
                .takeIf(GeminiModelPolicy::isConversationModel)
        )
    }

    fun userTextContent(text: String): JSONObject = JSONObject()
        .put("role", "user")
        .put("parts", JSONArray().put(JSONObject().put("text", text)))

    fun modelTextContent(text: String): JSONObject = JSONObject()
        .put("role", "model")
        .put("parts", JSONArray().put(JSONObject().put("text", text)))

    fun userAudioContent(wavAudio: ByteArray): JSONObject =
        userAudioContent(wavAudio, "audio/wav")

    fun userAudioContent(audio: ByteArray, mimeType: String): JSONObject = JSONObject()
        .put("role", "user")
        .put(
            "parts",
            JSONArray()
                .put(
                    JSONObject().put(
                        "text",
                        "Interpreta la siguiente grabación como una instrucción de voz del usuario. " +
                            "Respóndela o ejecuta las herramientas necesarias."
                    )
                )
                .put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", mimeType)
                            .put("data", Base64.getEncoder().encodeToString(audio))
                    )
                )
        )

    fun functionResponsesContent(
        responses: List<Pair<GeminiFunctionCall, JSONObject>>
    ): JSONObject {
        val parts = JSONArray()
        responses.forEach { (call, result) ->
            val functionResponse = JSONObject()
                .put("name", call.name)
                .put("response", result)
            call.id?.let { functionResponse.put("id", it) }
            parts.put(JSONObject().put("functionResponse", functionResponse))
        }
        return JSONObject().put("role", "user").put("parts", parts)
    }
}

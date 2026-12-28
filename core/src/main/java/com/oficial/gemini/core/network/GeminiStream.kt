package com.oficial.gemini.core.network

import org.json.JSONObject
import java.io.BufferedReader

/** Text-only SSE. A preview never enters history, speech or the action pipeline. */
internal fun readGeminiStream(reader: BufferedReader, preview: (String) -> Unit): String {
    val text = StringBuilder()
    var finish = ""
    var usage: JSONObject? = null
    var version: String? = null
    var bytes = 0
    while (true) {
        val line = reader.readLine() ?: break
        bytes += line.length
        require(bytes < 1_000_000)
        if (!line.startsWith("data:")) continue
        val data = line.drop(5).trim()
        if (data == "[DONE]") break
        val obj = JSONObject(data)
        if (obj.has("error")) throw GeminiApiException(422, "Gemini interrumpió la respuesta.")
        obj.optJSONObject("usageMetadata")?.let { usage = it }
        obj.optString("modelVersion").takeIf { it.isNotBlank() }?.let { version = it }
        val item = obj.optJSONArray("candidates")?.optJSONObject(0) ?: continue
        if (item.has("finishReason")) finish = item.optString("finishReason")
        val parts = item.optJSONObject("content")?.optJSONArray("parts") ?: continue
        for (i in 0 until parts.length()) {
            val part = parts.getJSONObject(i)
            require(!part.has("functionCall"))
            if (!part.optBoolean("thought")) text.append(part.optString("text"))
        }
        if (text.isNotBlank()) preview(text.toString())
    }
    if (finish.isEmpty()) throw GeminiApiException(422, "La respuesta se interrumpió. No se ejecutó ninguna acción.")
    val candidate = JSONObject().put("finishReason", finish).put("content", GeminiProtocol.modelTextContent(text.toString()))
    return JSONObject().put("candidates", org.json.JSONArray().put(candidate))
        .put("usageMetadata", usage).put("modelVersion", version).toString()
}

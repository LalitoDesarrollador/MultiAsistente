package com.oficial.gemini.core.network

import android.os.SystemClock
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONObject

data class GeminiCatalogModel(val id: String, val displayName: String)

object GeminiModelCatalog {
    /** On-demand metadata query only; never starts a model generation. */
    fun fetch(apiKey: String): List<GeminiCatalogModel> {
        require(apiKey.isNotBlank()) { "Guarda tu API key en el teléfono para consultar el catálogo." }
        val deadline = SystemClock.elapsedRealtime() + 12_000L
        return readAllPages { token ->
            val remaining = deadline - SystemClock.elapsedRealtime()
            check(remaining > 0) { "El catálogo tardó demasiado en responder." }
            val suffix = token?.let { "&pageToken=${URLEncoder.encode(it, "UTF-8")}" }.orEmpty()
            val connection = URL("https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000$suffix")
                .openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = minOf(3_000L, remaining).toInt()
                connection.readTimeout = minOf(5_000L, remaining).toInt()
                connection.setRequestProperty("x-goog-api-key", apiKey)
                val status = connection.responseCode
                check(status in 200..299) {
                    when (status) {
                        401, 403 -> "La API key no permite consultar el catálogo."
                        429 -> "Google limitó la consulta del catálogo. Intenta más tarde."
                        else -> "No se pudo consultar el catálogo de Google (HTTP $status)."
                    }
                }
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                JSONObject(body)
            } finally {
                connection.disconnect()
            }
        }
    }

    internal fun readAllPages(fetchPage: (String?) -> JSONObject): List<GeminiCatalogModel> {
        val models = linkedMapOf<String, GeminiCatalogModel>()
        val seenTokens = mutableSetOf<String>()
        var token: String? = null
        repeat(10) {
            val page = fetchPage(token)
            val entries = page.optJSONArray("models")
            if (entries != null) for (index in 0 until entries.length()) {
                val model = entries.optJSONObject(index) ?: continue
                val id = model.optString("name").removePrefix("models/")
                val methods = model.optJSONArray("supportedGenerationMethods") ?: continue
                val generates = (0 until methods.length()).any { methods.optString(it) == "generateContent" }
                if (generates && GeminiModelPolicy.isConversationModel(id)) {
                    models[id] = GeminiCatalogModel(id, model.optString("displayName", id))
                }
            }
            token = page.optString("nextPageToken").takeIf(String::isNotBlank)
            if (token == null) return models.values.sortedBy { it.id }
            check(seenTokens.add(token!!)) { "Google devolvió una paginación repetida." }
        }
        error("El catálogo superó el límite de páginas; vuelve a intentar más tarde.")
    }
}

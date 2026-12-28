package com.oficial.gemini.presentation

import android.content.Context
import com.oficial.gemini.core.network.GeminiModelPolicy
import org.json.JSONObject
import java.time.YearMonth
import java.util.Locale

/** Approximation, independent of Google's billing state. No prompt content. */
internal class UsageMeter(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("usage_v2", Context.MODE_PRIVATE)
    private fun current(): JSONObject {
        val month = YearMonth.now().toString()
        return runCatching { JSONObject(prefs.getString("usage", "{}").orEmpty()) }.getOrNull()
            ?.takeIf { it.optString("month") == month } ?: JSONObject().put("month", month)
    }
    fun add(audioMs: Long = 0, model: String? = null, raw: String? = null) = synchronized(LOCK) {
        val data = current()
        data.put("audio", data.optLong("audio") + audioMs.coerceIn(0L, 13000L))
        if (model != null) {
            val usage = runCatching { JSONObject(raw!!).optJSONObject("usageMetadata") }.getOrNull()
            if (model == GeminiModelPolicy.PRIMARY && usage != null && usage.has("promptTokenCount")) {
                data.put("input", data.optLong("input") + usage.optLong("promptTokenCount"))
                data.put("output", data.optLong("output") + usage.optLong("candidatesTokenCount") + usage.optLong("thoughtsTokenCount"))
            } else data.put("unknown", data.optInt("unknown") + 1)
        }
        prefs.edit().putString("usage", data.toString()).apply()
    }
    fun label(): String = synchronized(LOCK) {
        val data = current()
        val audio = data.optLong("audio")
        val input = data.optLong("input")
        val output = data.optLong("output")
        String.format(Locale.US, "%s  ·  ≈ USD %.4f\n%.1f min Live  ·  %,d tokens  ·  %d rondas sin tarifa",
            data.optString("month"), approximateUsd(audio, input, output), audio / 60000.0,
            input + output, data.optInt("unknown"))
    }
    private companion object { val LOCK = Any() }
}

internal fun approximateUsd(audioMs: Long, input: Long, output: Long) =
    audioMs / 60000.0 * 0.0064 + (input * 0.30 + output * 2.50) / 1_000_000

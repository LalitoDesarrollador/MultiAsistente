package com.oficial.gemini.companion

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class PhoneDiagnosticStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "gemini_phone_diagnostics",
        Context.MODE_PRIVATE
    )

    /** Cada servicio crea su propio objeto: el candado es común para que dos registros a la vez no se pisen. */
    fun record(event: String, metadata: Map<String, Any?> = emptyMap()) = synchronized(LOCK) {
        val entries = entries()
        entries.put(
            JSONObject()
                .put("at", System.currentTimeMillis())
                .put("event", event.take(80))
                .put("metadata", JSONObject(metadata))
        )
        val bounded = JSONArray()
        val start = (entries.length() - MAX_ENTRIES).coerceAtLeast(0)
        for (index in start until entries.length()) bounded.put(entries.optJSONObject(index))
        preferences.edit().putString("entries", bounded.toString()).apply()
    }

    fun entries(): JSONArray = runCatching {
        JSONArray(preferences.getString("entries", "[]"))
    }.getOrDefault(JSONArray())

    fun clear() = synchronized(LOCK) {
        preferences.edit().clear().apply()
    }

    private companion object {
        const val MAX_ENTRIES = 80
        val LOCK = Any()
    }
}

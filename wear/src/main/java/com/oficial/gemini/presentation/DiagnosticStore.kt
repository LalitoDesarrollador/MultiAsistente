package com.oficial.gemini.presentation

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Bounded local test log; conversation content is separately switchable and redacted. */
internal class DiagnosticStore(private val context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    private val version by lazy { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }

    fun record(event: String, metadata: Map<String, Any?> = emptyMap()) = synchronized(LOCK) {
        val log = cache ?: BoundedLog(readEntries()).also { cache = it }
        log.append(
            JSONObject()
                .put("at", System.currentTimeMillis())
                .put("event", event.take(80))
                .put("trace", currentTrace)
                .put("uptimeMs", android.os.SystemClock.elapsedRealtime())
                .put("build", version)
                .put(
                    "metadata",
                    JSONObject().apply {
                        metadata.forEach { (key, value) -> put(key.take(60), value ?: JSONObject.NULL) }
                    }
                )
        )
        preferences.edit().putString(KEY_ENTRIES, log.json()).apply()
    }

    fun entries(): JSONArray = readEntries()

    fun beginInput(mode: String) {
        currentTrace = java.util.UUID.randomUUID().toString()
        record("input_started", mapOf("mode" to mode))
    }

    fun conversationEnabled(): Boolean = preferences.getBoolean("conversation_logging", true)
    fun setConversationEnabled(enabled: Boolean) { preferences.edit().putBoolean("conversation_logging", enabled).apply() }
    fun conversation(role: String, text: String) {
        if (!conversationEnabled()) return
        val key = runCatching { com.oficial.gemini.core.security.ApiKeyStore(context).load() }.getOrNull()
        val safe = (if (key.isNullOrBlank()) text else text.replace(key, "[API KEY OCULTA]"))
            .replace(Regex("AIza[\\w-]{20,}"), "[API KEY OCULTA]")
        record("conversation", mapOf("role" to role, "text" to safe.take(4000), "truncated" to (safe.length > 4000)))
    }

    fun clear() = synchronized(LOCK) {
        cache = null
        preferences.edit().remove(KEY_ENTRIES).apply()
    }

    private fun readEntries(): JSONArray = runCatching {
        JSONArray(preferences.getString(KEY_ENTRIES, "[]"))
    }.getOrDefault(JSONArray())

    private companion object {
        val LOCK = Any()
        @Volatile var currentTrace: String = "none"
        const val PREFERENCES_NAME = "gemini_diagnostics"
        const val KEY_ENTRIES = "entries"
        var cache: BoundedLog? = null
    }
}

internal class BoundedLog(initial: JSONArray) {
    private val entries = ArrayDeque<Pair<String, Int>>()
    private var bytes = 2
    init { for (i in 0 until initial.length()) initial.optJSONObject(i)?.let(::append) }
    fun append(event: JSONObject) {
        val text = event.toString()
        val size = text.toByteArray().size + 1
        if (size > 47_998) return
        entries.addLast(text to size)
        bytes += size
        while (entries.size > 160 || bytes > 48_000) bytes -= entries.removeFirst().second
    }
    fun json() = entries.joinToString(",", "[", "]") { it.first }
}

package com.oficial.gemini.presentation

import android.content.Context
import com.oficial.gemini.agent.RequestSource
import org.json.JSONArray
import org.json.JSONObject

internal data class ConversationSnapshot(
    val modelHistory: List<JSONObject> = emptyList(),
    val chatMessages: List<ChatMessage> = emptyList()
)

internal class ConversationStore(
    context: Context,
    preferencesName: String = PREFERENCES_NAME
) {
    private val preferences = context.applicationContext.getSharedPreferences(
        preferencesName,
        Context.MODE_PRIVATE
    )

    fun load(nowMillis: Long = System.currentTimeMillis()): ConversationSnapshot {
        if (clearExpiredSession(nowMillis)) return ConversationSnapshot()
        return ConversationSnapshotCodec.decode(preferences.getString(KEY_SNAPSHOT, null))
    }

    fun save(modelHistory: List<JSONObject>, chatMessages: List<ChatMessage>) {
        preferences.edit()
            .putString(KEY_SNAPSHOT, ConversationSnapshotCodec.encode(modelHistory, chatMessages))
            .apply()
    }

    fun clear() {
        preferences.edit().clear().apply()
    }

    fun markInactive(nowMillis: Long = System.currentTimeMillis()) {
        // commit() is intentional: this one small write must survive if Wear OS kills
        // the process while the app or display remains inactive.
        preferences.edit().putLong(KEY_INACTIVE_AT, nowMillis).commit()
    }

    /** Returns true when the conversation was discarded after a long inactive period. */
    fun resumeAfterInactivity(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val expired = clearExpiredSession(nowMillis)
        if (!expired) preferences.edit().remove(KEY_INACTIVE_AT).apply()
        return expired
    }

    private fun clearExpiredSession(nowMillis: Long): Boolean {
        val inactiveAt = preferences.getLong(KEY_INACTIVE_AT, 0L)
        if (!ConversationSessionPolicy.shouldExpire(inactiveAt, nowMillis)) return false
        // commit() makes the expired snapshot disappear before another ViewModel can restore it.
        preferences.edit().clear().commit()
        return true
    }

    private companion object {
        const val PREFERENCES_NAME = "gemini_conversation"
        const val KEY_SNAPSHOT = "conversation_snapshot"
        const val KEY_INACTIVE_AT = "inactive_at"
    }
}

internal object ConversationSessionPolicy {
    const val MAX_MODEL_CONTENTS = 20
    const val INACTIVITY_TIMEOUT_MILLIS = 30L * 60L * 1_000L

    fun shouldExpire(inactiveAtMillis: Long, nowMillis: Long): Boolean =
        inactiveAtMillis > 0L &&
            nowMillis >= inactiveAtMillis &&
            nowMillis - inactiveAtMillis >= INACTIVITY_TIMEOUT_MILLIS
}

internal object ConversationSnapshotCodec {
    private const val VERSION = 1
    private const val MAX_MODEL_CONTENTS = ConversationSessionPolicy.MAX_MODEL_CONTENTS
    private const val MAX_UI_MESSAGES = 20
    private const val MAX_TEXT_LENGTH = 8_000

    fun encode(modelHistory: List<JSONObject>, chatMessages: List<ChatMessage>): String =
        JSONObject()
            .put("version", VERSION)
            .put(
                "modelHistory",
                JSONArray().apply {
                    modelHistory.takeLast(MAX_MODEL_CONTENTS).forEach { content ->
                        put(JSONObject(content.toString()))
                    }
                }
            )
            .put(
                "chatMessages",
                JSONArray().apply {
                    chatMessages.takeLast(MAX_UI_MESSAGES).forEach { message ->
                        put(
                            JSONObject()
                                .put("id", message.id)
                                .put("text", message.text.take(MAX_TEXT_LENGTH))
                                .put("isUser", message.isUser)
                                .apply {
                                    message.modelUsed?.let { put("modelUsed", it) }
                                    message.source?.let { put("source", it.name) }
                                    message.origin.apply {
                                        action?.let { put("action", it) }
                                    }
                                }
                        )
                    }
                }
            )
            .toString()

    fun decode(raw: String?): ConversationSnapshot {
        if (raw.isNullOrBlank()) return ConversationSnapshot()
        return runCatching {
            val root = JSONObject(raw)
            if (root.optInt("version", -1) != VERSION) return ConversationSnapshot()

            val modelHistory = root.optJSONArray("modelHistory")
                .toObjectList()
                .takeLast(MAX_MODEL_CONTENTS)
            val chatMessages = root.optJSONArray("chatMessages")
                .toObjectList()
                .mapNotNull(::decodeMessage)
                .takeLast(MAX_UI_MESSAGES)

            ConversationSnapshot(modelHistory, chatMessages)
        }.getOrDefault(ConversationSnapshot())
    }

    private fun decodeMessage(value: JSONObject): ChatMessage? {
        val text = value.optString("text").trim().take(MAX_TEXT_LENGTH)
        if (text.isEmpty()) return null
        val source = value.optString("source")
            .takeIf(String::isNotEmpty)
            ?.let { stored ->
                RequestSource.values().firstOrNull { it.name == stored }
            }
        return ChatMessage(
            text = text,
            isUser = value.optBoolean("isUser", false),
            modelUsed = value.optString("modelUsed").takeIf(String::isNotEmpty),
            source = source,
            origin = com.oficial.gemini.agent.ReplyOrigin(
                action = value.optString("action").takeIf(String::isNotBlank)
            ),
            id = value.optString("id").takeIf(String::isNotBlank) ?: java.util.UUID.randomUUID().toString()
        )
    }

    private fun JSONArray?.toObjectList(): List<JSONObject> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { index ->
            optJSONObject(index)?.let { JSONObject(it.toString()) }
        }
    }
}

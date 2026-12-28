package com.oficial.gemini.presentation

import android.content.Context
import android.content.SharedPreferences
import com.oficial.gemini.core.idioma.Idioma
import com.oficial.gemini.core.proxy.CompanionProtocol
import com.oficial.gemini.core.network.GeminiModelPolicy
import com.oficial.gemini.core.puente.Canal
import org.json.JSONArray
import org.json.JSONObject

internal data class WatchSettings(
    val voiceInputMode: VoiceInputMode,
    val usePhoneForGemini: Boolean,
    val autoSpeak: Boolean,
    val voiceName: String?,
    val speechRate: Float,
    val speechVolume: Float,
    val availableVoices: List<String>,
    val manualModel: String = "",
    val automaticMode: Boolean = false,
    val phoneView: Int = 0,
    /** Null si nadie lo ha elegido. */
    val language: String? = null
)

internal class WatchSettingsStore(context: Context) {
    val preferences: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    init {
        migrateLegacyPhonePreference(context.applicationContext)
    }

    fun load(): WatchSettings = WatchSettings(
        automaticMode = preferences.getBoolean(KEY_AUTOMATIC_MODE, false),
        voiceInputMode = VoiceInputMode.fromStoredValue(
            preferences.getString(KEY_VOICE_INPUT_MODE, null)
        ),
        usePhoneForGemini = preferences.getBoolean(KEY_USE_PHONE_FOR_GEMINI, false),
        autoSpeak = preferences.getBoolean(KEY_AUTO_SPEAK, true),
        voiceName = preferences.getString(KEY_VOICE_NAME, null),
        speechRate = preferences.getFloat(KEY_SPEECH_RATE, DEFAULT_SPEECH_RATE),
        speechVolume = preferences.getFloat(KEY_SPEECH_VOLUME, DEFAULT_SPEECH_VOLUME),
        availableVoices = decodeVoices(preferences.getString(KEY_AVAILABLE_VOICES, null)),
        manualModel = preferences.getString(KEY_MANUAL_MODEL, "").orEmpty(),
        phoneView = phoneView(),
        language = language()
    )

    fun phoneView() = preferences.getInt(KEY_PHONE_VIEW, 0).takeIf { it in PHONE_VIEWS } ?: 0

    fun language() = preferences.getString(KEY_LANGUAGE, null)?.takeIf(Idioma::valido)

    fun saveLanguage(language: String) = preferences.edit().also { putLanguage(it, language) }.apply()

    /** Las voces son de un idioma: al cambiarlo se olvidan la elegida y la lista, que la app vuelve a llenar. */
    private fun putLanguage(editor: SharedPreferences.Editor, language: String) {
        if (language != Idioma.actual) editor.remove(KEY_VOICE_NAME).remove(KEY_AVAILABLE_VOICES)
        editor.putString(KEY_LANGUAGE, language)
    }

    fun saveAvailableVoices(names: List<String>) {
        preferences.edit()
            .putString(KEY_AVAILABLE_VOICES, JSONArray(names.distinct()).toString())
            .apply()
    }

    fun toJson(hasWatchApiKey: Boolean): JSONObject = load().let { settings ->
        JSONObject()
            .put(CompanionProtocol.SETTING_AUTOMATIC_MODE, settings.automaticMode)
            .put(CompanionProtocol.SETTING_VOICE_INPUT_MODE, settings.voiceInputMode.storedValue)
            .put(CompanionProtocol.SETTING_USE_PHONE_FOR_GEMINI, settings.usePhoneForGemini)
            .put(CompanionProtocol.SETTING_AUTO_SPEAK, settings.autoSpeak)
            .put(CompanionProtocol.SETTING_SPEECH_RATE, settings.speechRate.toDouble())
            .put(CompanionProtocol.SETTING_SPEECH_VOLUME, settings.speechVolume.toDouble())
            .put(CompanionProtocol.SETTING_AVAILABLE_VOICES, JSONArray(settings.availableVoices))
            .put(CompanionProtocol.SETTING_HAS_WATCH_API_KEY, hasWatchApiKey)
            .put(CompanionProtocol.SETTING_MANUAL_MODEL, settings.manualModel)
            .put(CompanionProtocol.SETTING_PHONE_VIEW, settings.phoneView)
            .apply {
                settings.voiceName?.let {
                    put(CompanionProtocol.SETTING_VOICE_NAME, it)
                }
                settings.language?.let { put(CompanionProtocol.SETTING_LANGUAGE, it) }
            }
    }

    /** Aplica solo las claves que vienen. Si alguna no vale, no aplica ninguna. */
    fun applyJson(settings: JSONObject) {
        val editor = preferences.edit()
        if (settings.has(CompanionProtocol.SETTING_LANGUAGE)) {
            val language = settings.optString(CompanionProtocol.SETTING_LANGUAGE)
            require(Idioma.valido(language)) { "Idioma desconocido." }
            putLanguage(editor, language)
        }
        if (settings.has(CompanionProtocol.SETTING_PHONE_VIEW)) {
            val vista = settings.optInt(CompanionProtocol.SETTING_PHONE_VIEW, -1)
            require(vista in PHONE_VIEWS) { "Forma desconocida de abrir Gemini y Duet." }
            editor.putInt(KEY_PHONE_VIEW, vista)
        }
        if (settings.has(CompanionProtocol.SETTING_AUTOMATIC_MODE))
            editor.putBoolean(KEY_AUTOMATIC_MODE, settings.optBoolean(CompanionProtocol.SETTING_AUTOMATIC_MODE))
        if (settings.has(CompanionProtocol.SETTING_MANUAL_MODEL)) {
            val model = settings.optString(CompanionProtocol.SETTING_MANUAL_MODEL).trim()
            GeminiModelPolicy.chain(model) // Validate before applying any part of this update.
            editor.putString(KEY_MANUAL_MODEL, model)
        }
        if (settings.has(CompanionProtocol.SETTING_VOICE_INPUT_MODE)) {
            val mode = VoiceInputMode.fromStoredValue(
                settings.optString(CompanionProtocol.SETTING_VOICE_INPUT_MODE)
            )
            editor.putString(KEY_VOICE_INPUT_MODE, mode.storedValue)
        }
        if (settings.has(CompanionProtocol.SETTING_USE_PHONE_FOR_GEMINI)) {
            editor.putBoolean(
                KEY_USE_PHONE_FOR_GEMINI,
                settings.optBoolean(CompanionProtocol.SETTING_USE_PHONE_FOR_GEMINI, false)
            )
        }
        if (settings.has(CompanionProtocol.SETTING_AUTO_SPEAK)) {
            editor.putBoolean(
                KEY_AUTO_SPEAK,
                settings.optBoolean(CompanionProtocol.SETTING_AUTO_SPEAK, true)
            )
        }
        if (settings.has(CompanionProtocol.SETTING_VOICE_NAME)) {
            val voiceName = settings.optString(CompanionProtocol.SETTING_VOICE_NAME).trim()
            if (voiceName.isEmpty()) editor.remove(KEY_VOICE_NAME) else editor.putString(KEY_VOICE_NAME, voiceName)
        }
        if (settings.has(CompanionProtocol.SETTING_SPEECH_RATE)) {
            editor.putFloat(
                KEY_SPEECH_RATE,
                settings.optDouble(CompanionProtocol.SETTING_SPEECH_RATE, 1.0)
                    .toFloat()
                    .coerceIn(MIN_SPEECH_RATE, MAX_SPEECH_RATE)
            )
        }
        if (settings.has(CompanionProtocol.SETTING_SPEECH_VOLUME)) {
            editor.putFloat(
                KEY_SPEECH_VOLUME,
                settings.optDouble(CompanionProtocol.SETTING_SPEECH_VOLUME, 1.0)
                    .toFloat()
                    .coerceIn(MIN_SPEECH_VOLUME, MAX_SPEECH_VOLUME)
            )
        }
        editor.commit()
    }

    private fun migrateLegacyPhonePreference(context: Context) {
        if (preferences.contains(KEY_USE_PHONE_FOR_GEMINI)) return
        val legacy = context.getSharedPreferences(LEGACY_AGENT_PREFERENCES, Context.MODE_PRIVATE)
        if (legacy.contains(LEGACY_PHONE_PREFERENCE)) {
            preferences.edit()
                .putBoolean(
                    KEY_USE_PHONE_FOR_GEMINI,
                    legacy.getBoolean(LEGACY_PHONE_PREFERENCE, false)
                )
                .apply()
        }
    }

    private fun decodeVoices(raw: String?): List<String> = runCatching {
        val values = JSONArray(raw ?: "[]")
        (0 until values.length()).mapNotNull { index ->
            values.optString(index).trim().takeIf(String::isNotEmpty)
        }
    }.getOrDefault(emptyList())

    companion object {
        const val PREFERENCES_NAME = "gemini_settings"
        const val KEY_VOICE_NAME = "voice_name"
        const val KEY_SPEECH_RATE = "speech_rate"
        const val KEY_SPEECH_VOLUME = "speech_volume"
        const val KEY_AUTO_SPEAK = "auto_speak"
        const val KEY_VOICE_INPUT_MODE = "voice_input_mode"
        const val KEY_AUTOMATIC_MODE = "automatic_mode"
        /** Cómo se abren Gemini y Duet en el teléfono: uno de [PHONE_VIEWS]. */
        const val KEY_PHONE_VIEW = "phone_view"
        val PHONE_VIEWS = setOf(0, Canal.FONDO.toInt(), Canal.OCULTA.toInt())
        const val KEY_LANGUAGE = "language"
        const val KEY_USE_PHONE_FOR_GEMINI = "use_phone_for_gemini"
        const val KEY_AVAILABLE_VOICES = "available_voice_names"
        const val KEY_MANUAL_MODEL = "manual_gemini_model"

        const val DEFAULT_SPEECH_RATE = 1.0f
        const val DEFAULT_SPEECH_VOLUME = 1.0f
        const val MIN_SPEECH_RATE = 0.5f
        const val MAX_SPEECH_RATE = 2.0f
        const val MIN_SPEECH_VOLUME = 0.1f
        const val MAX_SPEECH_VOLUME = 4.0f

        private const val LEGACY_AGENT_PREFERENCES = "gemini_agent_settings"
        private const val LEGACY_PHONE_PREFERENCE = "prefer_phone_proxy"
    }
}

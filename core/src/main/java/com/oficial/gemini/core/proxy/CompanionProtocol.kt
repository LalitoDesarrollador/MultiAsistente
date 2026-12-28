package com.oficial.gemini.core.proxy

/** Small, content-free control messages exchanged between the phone and the watch. */
object CompanionProtocol {
    const val SETTINGS_REQUEST_PATH = "/gemini/companion/settings/request"
    const val SETTINGS_RESPONSE_PATH = "/gemini/companion/settings/response"
    const val SETTINGS_UPDATE_PATH = "/gemini/companion/settings/update"
    const val SETTINGS_UPDATE_RESPONSE_PATH = "/gemini/companion/settings/update/response"
    const val API_KEY_UPDATE_PATH = "/gemini/companion/key/update"
    const val API_KEY_UPDATE_RESPONSE_PATH = "/gemini/companion/key/update/response"
    const val DIAGNOSTICS_REQUEST_PATH = "/gemini/companion/diagnostics/request"
    const val DIAGNOSTICS_RESPONSE_PATH = "/gemini/companion/diagnostics/response"
    const val COMMAND_PATH = "/gemini/companion/command"
    const val COMMAND_RESPONSE_PATH = "/gemini/companion/command/response"
    /** Dato que queda guardado hasta que el reloj vuelva: los cambios de [PendingSettings]. La clave de API nunca va por aquí. */
    const val SETTINGS_PENDING_PATH = "/gemini/companion/settings/pending"
    /** Respuesta del reloj, también guardada: qué envío aplicó, o por qué no pudo. */
    const val SETTINGS_APPLIED_PATH = "/gemini/companion/settings/applied"
    const val FIELD_ID = "id"

    const val FIELD_REQUEST_ID = "requestId"
    const val FIELD_OK = "ok"
    const val FIELD_ERROR = "error"
    const val FIELD_SETTINGS = "settings"
    const val FIELD_API_KEY = "apiKey"
    const val FIELD_CLEAR = "clear"
    const val FIELD_DIAGNOSTICS = "diagnostics"
    const val FIELD_COMMAND = "command"

    const val SETTING_VOICE_INPUT_MODE = "voiceInputMode"
    const val SETTING_AUTOMATIC_MODE = "automaticMode"
    const val SETTING_USE_PHONE_FOR_GEMINI = "usePhoneForGemini"
    const val SETTING_AUTO_SPEAK = "autoSpeak"
    const val SETTING_VOICE_NAME = "voiceName"
    const val SETTING_AVAILABLE_VOICES = "availableVoices"
    const val SETTING_SPEECH_RATE = "speechRate"
    const val SETTING_SPEECH_VOLUME = "speechVolume"
    const val SETTING_HAS_WATCH_API_KEY = "hasWatchApiKey"
    const val SETTING_MANUAL_MODEL = "manualModel"
    /** Cómo se abren Gemini y Duet en el teléfono: 0 a la vista, o Canal.FONDO, o Canal.OCULTA. Falta si el reloj es anterior a la 2.4.0. */
    const val SETTING_PHONE_VIEW = "phoneView"
    /** Idioma.ES o Idioma.EN. Es uno para los dos equipos; falta mientras nadie lo elija y cada uno siga el de su sistema. */
    const val SETTING_LANGUAGE = "language"

    const val COMMAND_MAXIMIZE_VOLUME = "maximizeVolume"
    const val COMMAND_PREVIEW_VOICE = "previewVoice"
}

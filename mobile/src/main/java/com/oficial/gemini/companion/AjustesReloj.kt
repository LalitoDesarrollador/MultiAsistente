package com.oficial.gemini.companion

import com.oficial.gemini.core.idioma.Idioma
import com.oficial.gemini.core.proxy.CompanionProtocol
import com.oficial.gemini.core.proxy.PendingSettings
import org.json.JSONObject

/** Los ajustes del reloj listos para enseñar. Si falta una clave se ve su valor de fábrica, pero ese valor nunca se envía. */
data class RemoteWatchSettings(
    val voiceInputMode: String = "fast_system",
    val usePhoneForGemini: Boolean = false,
    val autoSpeak: Boolean = true,
    val voiceName: String? = null,
    val availableVoices: List<String> = emptyList(),
    val speechRate: Float = 1.0f,
    val speechVolume: Float = 1.0f,
    val hasWatchApiKey: Boolean = false,
    val manualModel: String = "",
    val usage: String = "",
    val automaticMode: Boolean = false,
    /** Null si el reloj es antiguo y todavía no conoce este ajuste. */
    val phoneView: Int? = 0,
    val language: String? = null
) {
    companion object {
        fun fromJson(value: JSONObject): RemoteWatchSettings {
            val voices = value.optJSONArray(CompanionProtocol.SETTING_AVAILABLE_VOICES)
            return RemoteWatchSettings(
                voiceInputMode = value.optString(CompanionProtocol.SETTING_VOICE_INPUT_MODE, "fast_system"),
                usePhoneForGemini = value.optBoolean(CompanionProtocol.SETTING_USE_PHONE_FOR_GEMINI, false),
                autoSpeak = value.optBoolean(CompanionProtocol.SETTING_AUTO_SPEAK, true),
                voiceName = value.optString(CompanionProtocol.SETTING_VOICE_NAME).takeIf(String::isNotBlank),
                availableVoices = (0 until (voices?.length() ?: 0)).mapNotNull { voices!!.optString(it).takeIf(String::isNotBlank) },
                speechRate = value.optDouble(CompanionProtocol.SETTING_SPEECH_RATE, 1.0).toFloat(),
                speechVolume = value.optDouble(CompanionProtocol.SETTING_SPEECH_VOLUME, 1.0).toFloat(),
                hasWatchApiKey = value.optBoolean(CompanionProtocol.SETTING_HAS_WATCH_API_KEY, false),
                manualModel = value.optString(CompanionProtocol.SETTING_MANUAL_MODEL, ""),
                usage = value.optString("usage"),
                automaticMode = value.optBoolean(CompanionProtocol.SETTING_AUTOMATIC_MODE, false),
                phoneView = if (value.has(CompanionProtocol.SETTING_PHONE_VIEW)) value.optInt(CompanionProtocol.SETTING_PHONE_VIEW) else null,
                language = value.optString(CompanionProtocol.SETTING_LANGUAGE).takeIf(Idioma::valido)
            )
        }
    }
}

/**
 * Los ajustes del reloj vistos desde el teléfono: lo último que contó el reloj ([conocidos], null si nunca contestó) y los cambios que
 * aún no confirma ([pendientes]). No usa Android, para poder probarlo; de guardarlo y enviarlo se ocupa [EnlaceAjustes].
 */
data class AjustesReloj(
    val conocidos: JSONObject? = null,
    val pendientes: PendingSettings = PendingSettings(),
    /** Último envío que contestó el reloj, y por qué lo rechazó, si fue así. */
    val contestado: Long = 0,
    val error: String? = null
) {
    /** El reloj contestó, pero su app es anterior a los cambios pendientes: nunca los confirmará. */
    val antiguo get() = conocidos != null && !conocidos.has(CompanionProtocol.SETTING_PHONE_VIEW)

    /** Null si el reloj nunca contestó: enseñar entonces los valores de fábrica sería inventarlos. */
    val vistos: RemoteWatchSettings?
        get() = conocidos?.let { RemoteWatchSettings.fromJson(pendientes.over(it)).run { if (antiguo) copy(phoneView = null) else this } }

    fun tocar(clave: String, valor: Any, ahora: Long): AjustesReloj {
        val nuevo = copy(pendientes = pendientes.with(clave, valor, ahora), error = null)
        if (clave != CompanionProtocol.SETTING_LANGUAGE || vistos?.language == valor) return nuevo
        // Las voces son de un idioma: el reloj las olvida al cambiarlo, y aquí no deben seguir ofreciéndose ni viajar después.
        return nuevo.copy(pendientes = nuevo.pendientes.without(CompanionProtocol.SETTING_VOICE_NAME), conocidos = conocidos?.let { antes ->
            JSONObject(antes.toString()).apply { remove(CompanionProtocol.SETTING_VOICE_NAME); remove(CompanionProtocol.SETTING_AVAILABLE_VOICES) }
        })
    }

    /**
     * Respuesta del reloj al envío [id]. Se guarda en el sistema y vuelve a leerse cada vez que se abre la app: si no es la del último
     * envío no dice nada nuevo, y un error viejo no debe borrar cambios posteriores.
     */
    fun aplicado(id: Long, error: String?): AjustesReloj = when {
        pendientes.isEmpty || id != pendientes.id -> this
        error != null -> copy(pendientes = PendingSettings(id), contestado = id, error = error)
        // Lo confirmado pasa a conocido: si no, el control saltaría al valor anterior hasta la siguiente carga.
        else -> copy(conocidos = conocidos?.let(pendientes::over), pendientes = pendientes.confirmed(id), contestado = id, error = null)
    }

    /** Ajustes recién leídos del reloj. Null si entretanto contestó a un envío: pueden ser de antes de aplicarlo y hay que volver a pedirlos. */
    fun cargado(leido: JSONObject, alPedir: AjustesReloj) = if (contestado == alPedir.contestado) copy(conocidos = leido) else null
}

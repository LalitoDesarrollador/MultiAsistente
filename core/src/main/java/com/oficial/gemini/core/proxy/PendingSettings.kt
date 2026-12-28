package com.oficial.gemini.core.proxy

import org.json.JSONObject
import kotlin.math.max

/**
 * Cambios de ajustes hechos en el teléfono que el reloj aún no confirmó. Viajan solo las claves tocadas, así que nunca pisan lo demás,
 * y se guardan hasta que el reloj vuelva. [id] distingue un envío del siguiente.
 */
data class PendingSettings(val id: Long = 0, val changes: Map<String, Any> = emptyMap()) {
    val isEmpty get() = changes.isEmpty()

    fun with(key: String, value: Any, now: Long) = PendingSettings(max(now, id + 1), changes + (key to value))

    fun without(key: String) = copy(changes = changes - key)

    /** El reloj aplicó el envío [appliedId]. Si después hubo otro cambio, todavía falta que confirme ese. */
    fun confirmed(appliedId: Long) = if (appliedId == id) PendingSettings(id) else this

    /** Lo último que se sabe del reloj, con los cambios pendientes ya puestos. */
    fun over(known: JSONObject) = JSONObject(known.toString()).also { all -> changes.forEach { (key, value) -> all.put(key, value) } }

    fun toJson(): String = JSONObject().put(ID, id).put(CompanionProtocol.FIELD_SETTINGS, JSONObject(changes)).toString()

    companion object {
        private const val ID = "id"
        fun fromJson(raw: String?): PendingSettings = runCatching {
            val json = JSONObject(raw.orEmpty()); val changes = json.getJSONObject(CompanionProtocol.FIELD_SETTINGS)
            PendingSettings(json.getLong(ID), changes.keys().asSequence().associateWith { changes.get(it) })
        }.getOrDefault(PendingSettings())
    }
}

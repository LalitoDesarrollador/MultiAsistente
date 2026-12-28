package com.oficial.gemini.media

import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent
import org.json.JSONObject

object PhoneMediaExecutor {
    fun execute(context: Context, args: JSONObject): JSONObject = try {
        val action = args.optString("action")
        val player = args.optString("player", "active")
        require(player in setOf("active", "poweramp")) { "El reproductor debe ser active o poweramp." }
        val audio = context.getSystemService(AudioManager::class.java)
        when (action) {
            "set_volume" -> {
                val value = args.opt("percent") as? Number
                require(value != null && value.toDouble().isFinite() && value.toDouble() == value.toInt().toDouble() && value.toInt() in 0..100) {
                    "Indica un volumen entero entre 0 y 100 por ciento."
                }
                audio.setStreamVolume(AudioManager.STREAM_MUSIC,
                    kotlin.math.round(audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) * value!!.toDouble() / 100).toInt(), 0)
                ok("Volumen multimedia del teléfono al ${value.toInt()} por ciento, ajustado a sus pasos disponibles.")
            }
            "volume_up", "volume_down" -> {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    if (action == "volume_up") AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
                ok("Se ${if (action == "volume_up") "subió" else "bajó"} el volumen multimedia del teléfono.")
            }
            else -> {
                val (key, command) = when (action) {
                    "play" -> KeyEvent.KEYCODE_MEDIA_PLAY to "RESUME"
                    "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE to "PAUSE"
                    "play_pause" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE to "TOGGLE_PLAY_PAUSE"
                    "next" -> KeyEvent.KEYCODE_MEDIA_NEXT to "NEXT"
                    "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS to "PREVIOUS"
                    "stop" -> KeyEvent.KEYCODE_MEDIA_STOP to "STOP"
                    else -> error("Control multimedia no válido.")
                }
                if (player == "poweramp") {
                    context.packageManager.getPackageInfo(PowerampCatalog.PACKAGE, 0)
                    context.sendBroadcast(PowerampCatalog.commandIntent(command))
                } else {
                    audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
                    audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
                }
                ok("Orden enviada a ${if (player == "poweramp") "Poweramp" else "la reproducción activa"} del teléfono.")
            }
        }
    } catch (e: Exception) {
        failure(if (e is IllegalArgumentException) e.message ?: "Control no válido." else "No pude enviar el control multimedia al teléfono. Comprueba el reproductor.")
    }

    fun playlist(context: Context, args: JSONObject): JSONObject = try {
        val action = args.optString("action", "play")
        require(action in setOf("list", "play")) { "Acción de playlist no válida." }
        val catalog = PowerampCatalog.load(context)
        val query = args.optString("playlist_name").trim()
        val matches = if (query.isBlank() && action == "list") catalog else matchPlaylists(catalog, query)
        when {
            action == "list" -> ok(if (matches.isEmpty()) "No encontré playlists en Poweramp." else
                "Playlists de Poweramp: ${matches.take(12).joinToString { it.name }}.${if (matches.size > 12) " Hay ${matches.size}; consulta la lista completa en el teléfono." else ""}")
            query.isBlank() -> failure("Dime el nombre de la playlist.")
            matches.isEmpty() -> failure("No encontré esa playlist. Revisa Playlists de Poweramp en el auxiliar y actualiza la biblioteca de Poweramp si añadiste archivos.")
            matches.size > 1 -> failure("Hay varias coincidencias: ${matches.take(6).joinToString { "${it.name} (id ${it.id})" }}. Di reproduce la playlist y el nombre completo, o id y su número; no reproduje ninguna.")
            matches.single().tracks <= 0 -> failure("La playlist está vacía en Poweramp; no inicié otra lista.")
            else -> {
                val selected = matches.single()
                context.sendBroadcast(PowerampCatalog.playlistIntent(selected))
                ok("Envié la playlist ${selected.name} a Poweramp del teléfono.")
            }
        }
    } catch (_: SecurityException) {
        failure("Poweramp no permite leer su catálogo. Abre Poweramp y revisa el acceso de aplicaciones externas.")
    } catch (motivo: PowerampException) {
        failure(motivo.message)
    } catch (_: Exception) {
        failure("No pude consultar las playlists de Poweramp. Abre Poweramp en el teléfono y pulsa Actualizar en el auxiliar.")
    }

    private fun ok(text: String) = JSONObject().put("status", "ok").put("message", text)
    private fun failure(text: String) = JSONObject().put("status", "error").put("message", text)
}

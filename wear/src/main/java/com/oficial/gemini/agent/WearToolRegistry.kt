package com.oficial.gemini.agent

import com.oficial.gemini.core.proxy.ContactMatcher
import com.oficial.gemini.core.proxy.ContactMatcher.Contacto
import android.Manifest
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Settings
import android.telephony.PhoneNumberUtils
import android.view.KeyEvent
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.text.Normalizer
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

class WearToolRegistry(private val application: Application) {
    private val phoneActions = PhoneActionClient(application)
    private val tools: Map<String, AgentTool> = listOf(
        CurrentDateTimeTool(),
        BatteryLevelTool(),
        SetAlarmTool(),
        SetTimerTool(),
        ShowAlarmsTool(),
        CreateCalendarEventTool(),
        OpenSystemSettingsTool(),
        CreateReminderTool(),
        DialPhoneTool(),
        ComposeMessageTool(),
        ControlMediaTool(),
        PowerampPlaylistTool(),
        OpenAppTool(),
        CloseAssistantTool(),
        ClearConversationTool(),
        OpenGoogleHomeTool(),
        ControlHomeTool(),
        SearchPlacesTool(),
        StartNavigationTool()
    ).associateBy(AgentTool::name)

    val declarations: JSONArray
        get() = JSONArray().apply {
            tools.values.forEach { put(JSONObject(it.declaration.toString())) }
        }

    fun declarationsFor(names: Set<String>): JSONArray = JSONArray().apply {
        names.mapNotNull(tools::get).forEach { tool ->
            put(JSONObject(tool.declaration.toString()))
        }
    }

    fun execute(name: String, arguments: JSONObject): JSONObject {
        val tool = tools[name]
            ?: return error("La herramienta '$name' no está disponible.")
        if (arguments.optString("device") == "phone" && name in WATCH_ONLY_TOOLS) {
            return error("Esta acción sólo está disponible en el reloj; no la ejecuté en el teléfono ni en el reloj.")
        }
        return runCatching { tool.execute(arguments) }
            .getOrElse { error(it.localizedMessage ?: "La herramienta '$name' falló.") }
    }

    private inner class ControlHomeTool : AgentTool {
        override val name = "control_home_device"
        override val risk = ToolRisk.DIRECT_DEVICE_CHANGE
        override val declaration = functionDeclaration(name,
            "Controla mediante el teléfono dispositivos YA autorizados en Google Home: luz, TV y enchufe. " +
                "Sólo ejecuta peticiones explícitas del usuario. No inventes dispositivos ni valores. " +
                "No repitas una orden con resultado incierto. Un porcentaje es absoluto, no un incremento. " +
                "Si faltan datos o hay varios dispositivos, pregunta. No uses control_media para la TV. " +
                "Actúa en el momento y no sabe programar: si piden que ocurra más tarde o durante un tiempo, dilo y no la uses.",
            JSONObject().put("target", stringProperty("Nombre exacto o luz, tv, enchufe si hay uno solo de ese tipo."))
                .put("action", stringProperty("on, off, brightness, color o volume").put("enum", JSONArray(listOf("on", "off", "brightness", "color", "volume"))))
                .put("value", integerProperty("Porcentaje absoluto 0 a 100 para brightness o volume."))
                .put("color", stringProperty("Color en español: rojo, verde, azul, amarillo, naranja, morado, violeta, rosa, blanco, blanco cálido, blanco neutro, blanco frío, cian, turquesa. Blanco usa temperatura: no lo sustituyas por rosa o amarillo. No cambies brightness si sólo se pidió color.")),
            listOf("target", "action"))
        override fun execute(arguments: JSONObject): JSONObject {
            val command = runCatching { com.oficial.gemini.core.proxy.HomeVoiceCommand.fromJson(arguments) }
                .getOrNull() ?: return error("Falta un dispositivo, color o porcentaje válido de 0 a 100.")
            return phoneActions.execute("home_control", command.json())
        }
    }

    private inner class CurrentDateTimeTool : AgentTool {
        override val name = "get_current_datetime"
        override val risk = ToolRisk.READ_ONLY
        override val declaration = functionDeclaration(
            name,
            "Devuelve la fecha, hora, día de la semana y zona horaria actuales del reloj. " +
                "Úsala antes de interpretar expresiones como hoy, mañana o dentro de unos minutos."
        )

        override fun execute(arguments: JSONObject): JSONObject {
            val now = ZonedDateTime.now()
            return JSONObject()
                .put("status", "ok")
                .put("date", now.toLocalDate().toString())
                .put("time_24h", "%02d:%02d".format(now.hour, now.minute))
                .put("day_of_week", now.dayOfWeek.getDisplayName(TextStyle.FULL, com.oficial.gemini.core.idioma.Idioma.locale))
                .put("timezone", now.zone.id)
        }
    }

    private inner class BatteryLevelTool : AgentTool {
        override val name = "get_battery_level"
        override val risk = ToolRisk.READ_ONLY
        override val declaration = functionDeclaration(
            name,
            "Devuelve el porcentaje de batería del reloj y si está cargando."
        )

        override fun execute(arguments: JSONObject): JSONObject {
            val batteryManager =
                application.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            return JSONObject()
                .put("status", "ok")
                .put(
                    "battery_percent",
                    batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                )
                .put("is_charging", batteryManager.isCharging)
        }
    }

    private inner class SetAlarmTool : AgentTool {
        override val name = "set_alarm"
        override val risk = ToolRisk.DIRECT_DEVICE_CHANGE
        override val declaration = functionDeclaration(
            name,
            "Crea inmediatamente una alarma en el reloj. No le pidas al usuario que la confirme.",
            JSONObject()
                .put("hour", integerProperty("Hora en formato 24 horas, de 0 a 23."))
                .put("minute", integerProperty("Minutos, de 0 a 59."))
                .put("label", stringProperty("Etiqueta opcional.")),
            listOf("hour", "minute")
        )

        override fun execute(arguments: JSONObject): JSONObject {
            val hour = arguments.optIntStrict("hour")
            val minute = arguments.optIntStrict("minute")
            if (hour !in 0..23 || minute !in 0..59) {
                return error("La hora debe estar entre 00:00 y 23:59.")
            }
            val label = arguments.optString("label")
            return launchIntent(
                Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, hour)
                    .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    .apply {
                        if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label)
                    },
                "La alarma fue creada."
            )
        }
    }

    private inner class SetTimerTool : AgentTool {
        override val name = "set_timer"
        override val risk = ToolRisk.OPENS_CONFIRMATION_UI
        override val declaration = functionDeclaration(
            name,
            "Inicia un temporizador. Esta aplicación de reloj no admite nombres para temporizadores.",
            JSONObject().put(
                "seconds",
                integerProperty("Duración total en segundos, mayor que cero.")
            ),
            listOf("seconds")
        )

        override fun execute(arguments: JSONObject): JSONObject {
            val seconds = arguments.optIntStrict("seconds")
            if (seconds == null || seconds <= 0 || seconds > MAX_TIMER_SECONDS) {
                return error("La duración del temporizador no es válida.")
            }
            return launchIntent(
                Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, seconds),
                "El temporizador fue iniciado."
            )
        }
    }

    private inner class ShowAlarmsTool : AgentTool {
        override val name = "show_alarms"
        override val risk = ToolRisk.READ_ONLY
        override val declaration = functionDeclaration(
            name,
            "Abre la lista de alarmas configuradas en el reloj."
        )

        override fun execute(arguments: JSONObject): JSONObject =
            launchIntent(
                Intent(AlarmClock.ACTION_SHOW_ALARMS),
                "Se abrió la lista de alarmas."
            )
    }

    private inner class CreateCalendarEventTool : AgentTool {
        override val name = "create_calendar_event"
        override val risk = ToolRisk.OPENS_CONFIRMATION_UI
        override val declaration = functionDeclaration(
            name,
            "Abre el calendario con un evento prellenado. El usuario debe confirmar y guardarlo.",
            JSONObject()
                .put("title", stringProperty("Título del evento."))
                .put("date", stringProperty("Fecha en formato AAAA-MM-DD."))
                .put("start_time", stringProperty("Hora de inicio en formato HH:MM."))
                .put("duration_minutes", integerProperty("Duración; usa 60 si no se indicó."))
                .put("location", stringProperty("Ubicación opcional."))
                .put("device", stringProperty("watch o phone; usa phone si el usuario lo pide.")),
            listOf("title", "date", "start_time")
        )

        override fun execute(arguments: JSONObject): JSONObject {
            val title = arguments.optString("title")
            val date = arguments.optString("date")
            val startTime = arguments.optString("start_time")
            val durationMinutes = arguments.optIntStrict("duration_minutes") ?: 60
            if (title.isBlank() || date.isBlank() || startTime.isBlank()) {
                return error("Faltan el título, la fecha o la hora del evento.")
            }
            if (durationMinutes !in 1..MAX_EVENT_MINUTES) {
                return error("La duración del evento no es válida.")
            }
            executeOnPhone("calendar", arguments)?.let { return it }

            val start = runCatching {
                LocalDateTime.of(LocalDate.parse(date), LocalTime.parse(startTime))
                    .atZone(ZoneId.systemDefault())
            }.getOrElse { return error("La fecha o la hora del evento no son válidas.") }

            val intent = Intent(Intent.ACTION_INSERT).apply {
                data = CalendarContract.Events.CONTENT_URI
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start.toInstant().toEpochMilli())
                putExtra(
                    CalendarContract.EXTRA_EVENT_END_TIME,
                    start.plusMinutes(durationMinutes.toLong()).toInstant().toEpochMilli()
                )
                putExtra(CalendarContract.Events.TITLE, title)
                arguments.optString("location")
                    .takeIf(String::isNotBlank)
                    ?.let { putExtra(CalendarContract.Events.EVENT_LOCATION, it) }
            }
            return launchIntent(intent, "Se abrió el calendario para que confirmes el evento.")
        }
    }

    private inner class OpenSystemSettingsTool : AgentTool {
        override val name = "open_system_settings"
        override val risk = ToolRisk.READ_ONLY
        override val declaration = functionDeclaration(
            name,
            "Abre una pantalla de ajustes del reloj.",
            JSONObject().put(
                "screen",
                stringProperty("Una de: general, wifi, bluetooth, sound o battery.")
            ),
            listOf("screen")
        )

        override fun execute(arguments: JSONObject): JSONObject {
            val action = when (arguments.optString("screen").lowercase(Locale.ROOT)) {
                "wifi" -> Settings.ACTION_WIFI_SETTINGS
                "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
                "sound" -> Settings.ACTION_SOUND_SETTINGS
                "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
                else -> Settings.ACTION_SETTINGS
            }
            return launchIntent(Intent(action), "Se abrieron los ajustes del reloj.")
        }
    }

    private inner class CreateReminderTool : AgentTool {
        override val name = "create_reminder"
        override val risk = ToolRisk.DIRECT_DEVICE_CHANGE
        override val declaration = functionDeclaration(
            name,
            "Crea un recordatorio como alarma etiquetada en la próxima aparición de la hora. " +
                "Úsala sólo si esa próxima aparición coincide con el momento pedido; para una " +
                "fecha posterior usa create_calendar_event.",
            JSONObject()
                .put("hour", integerProperty("Hora en formato 24 horas, de 0 a 23."))
                .put("minute", integerProperty("Minutos, de 0 a 59."))
                .put("message", stringProperty("Texto breve del recordatorio."))
                .put("device", stringProperty("watch o phone; usa phone si el usuario lo pide.")),
            listOf("hour", "minute", "message")
        )

        override fun execute(arguments: JSONObject): JSONObject {
            val hour = arguments.optIntStrict("hour")
            val minute = arguments.optIntStrict("minute")
            val message = arguments.optString("message").trim()
            if (hour !in 0..23 || minute !in 0..59 || message.isBlank()) {
                return error("La hora o el texto del recordatorio no son válidos.")
            }
            executeOnPhone("reminder", arguments)?.let { return it }
            return launchIntent(
                Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, hour)
                    .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, message)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true),
                // El texto es del usuario y puede llevar un «%»: solo se da formato a la hora.
                "El recordatorio '$message' fue creado para las ${"%02d:%02d".format(hour, minute)}."
            )
        }
    }

    private inner class DialPhoneTool : AgentTool {
        override val name = "dial_phone"
        override val risk = ToolRisk.OPENS_CONFIRMATION_UI
        override val declaration = functionDeclaration(
            name,
            "Abre el teléfono con un número o contacto preparado. El usuario inicia la llamada " +
                "desde la interfaz del sistema.",
            JSONObject()
                .put("target", stringProperty("Número telefónico o nombre exacto de un contacto."))
                .put("device", stringProperty("watch o phone; usa phone si el usuario lo pide.")),
            listOf("target")
        )

        override fun execute(arguments: JSONObject): JSONObject {
            val target = arguments.optString("target").trim()
            if (target.isBlank()) return error("Falta el contacto o número telefónico.")
            executeOnPhone("dial", arguments)?.let { return it }
            val contact = resolveContact(target)
                ?: return error("No encontré un número para '$target'.")
            return launchIntent(
                Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", contact.numero, null)),
                "Se abrió el teléfono con ${contact.nombre} preparado; confirma la llamada en el reloj."
            )
        }
    }

    private inner class ComposeMessageTool : AgentTool {
        override val name = "compose_message"
        override val risk = ToolRisk.OPENS_CONFIRMATION_UI
        override val declaration = functionDeclaration(
            name,
            "Abre Mensajes con el destinatario y el texto preparados. El usuario revisa y envía " +
                "el mensaje desde la aplicación de Mensajes.",
            JSONObject()
                .put("target", stringProperty("Número telefónico o nombre exacto de un contacto."))
                .put("message", stringProperty("Contenido completo del mensaje."))
                .put("device", stringProperty("watch o phone; usa phone si el usuario lo pide.")),
            listOf("target", "message")
        )

        override fun execute(arguments: JSONObject): JSONObject {
            val target = arguments.optString("target").trim()
            val message = arguments.optString("message").trim()
            if (target.isBlank() || message.isBlank()) {
                return error("Faltan el destinatario o el texto del mensaje.")
            }
            executeOnPhone("message", arguments)?.let { return it }
            val contact = resolveContact(target)
                ?: return error("No encontré un número para '$target'.")
            return launchIntent(
                Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", contact.numero, null))
                    .putExtra("sms_body", message),
                "Se abrió Mensajes con el texto preparado para ${contact.nombre}; revísalo y envíalo."
            )
        }
    }

    private inner class ControlMediaTool : AgentTool {
        override val name = "control_media"
        override val risk = ToolRisk.DIRECT_DEVICE_CHANGE
        override val declaration = functionDeclaration(
            name,
            "Controla música o volumen multimedia del reloj o teléfono. Respeta device. Para Poweramp usa player=poweramp y device=phone. No controla la TV.",
            JSONObject().put(
                "action",
                stringProperty(
                    "Una de: play, pause, play_pause, stop, next, previous, volume_up, volume_down o set_volume. Para un porcentaje usa set_volume y percent; no lo sustituyas por un solo paso."
                )
            ).put("percent", integerProperty("Porcentaje absoluto de volumen multimedia de 0 a 100, solo para set_volume."))
                .put("device", stringProperty("phone o watch. Respeta el destino explícito. Sin destino, reproducción en phone y volumen en watch."))
                .put("player", stringProperty("active para reproducción activa; poweramp para Poweramp en teléfono.")),
            listOf("action")
        )

        override fun execute(arguments: JSONObject): JSONObject {
            val target = arguments.optString("device").ifBlank {
                if (arguments.optString("action") in setOf("volume_up", "volume_down", "set_volume")) "watch" else "phone"
            }
            if (target == "phone") return phoneActions.execute(name, arguments)
            if (target != "watch") return error("Dispositivo multimedia no válido.")
            if (arguments.optString("player") == "poweramp") return error("Poweramp está integrado en el teléfono; no envié la orden al reloj.")
            val audioManager = application.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val action = arguments.optString("action").lowercase(Locale.ROOT)
            val keyCode = when (action) {
                "set_volume" -> {
                    val percent = arguments.opt("percent") as? Number ?: return error("Falta el porcentaje de volumen.")
                    if (!percent.toDouble().isFinite() || percent.toDouble() != percent.toInt().toDouble() || percent.toInt() !in 0..100)
                        return error("El volumen debe estar entre 0 y 100 por ciento.")
                    val maximum = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, kotlin.math.round(maximum * percent.toDouble() / 100).toInt(), AudioManager.FLAG_SHOW_UI)
                    return ok("Volumen multimedia al ${percent.toInt()} por ciento, ajustado a los pasos disponibles del reloj.")
                }
                "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
                "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
                "play_pause" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
                "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
                "volume_up" -> {
                    audioManager.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_RAISE,
                        AudioManager.FLAG_SHOW_UI
                    )
                    return ok("Se subió el volumen multimedia.")
                }
                "volume_down" -> {
                    audioManager.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_LOWER,
                        AudioManager.FLAG_SHOW_UI
                    )
                    return ok("Se bajó el volumen multimedia.")
                }
                else -> return error("El control multimedia solicitado no es válido.")
            }
            audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            return ok("Se envió el control multimedia '$action'.")
        }
    }

    private inner class PowerampPlaylistTool : AgentTool {
        override val name = "poweramp_playlist"
        override val risk = ToolRisk.DIRECT_DEVICE_CHANGE
        override val declaration = functionDeclaration(name,
            "Busca playlists por nombre en el catálogo local de Poweramp del teléfono. action=list enumera o busca; action=play reproduce una coincidencia única. No inventes nombres ni identificadores. Siempre actúa en el teléfono, nunca en el reloj.",
            JSONObject().put("action", stringProperty("list o play"))
                .put("playlist_name", stringProperty("Nombre solicitado, sin cambiarlo ni añadir palabras. Vacío solo para listar todas."))
                .put("device", stringProperty("phone. Si el usuario pide reloj, no es compatible.")), listOf("action"))
        override fun execute(arguments: JSONObject): JSONObject {
            if (arguments.optString("device", "phone") != "phone") return error("Las playlists de Poweramp se reproducen en el teléfono, no en el reloj.")
            return phoneActions.execute(name, arguments)
        }
    }

    private inner class ClearConversationTool : AgentTool {
        override val name = "clear_conversation"
        override val risk = ToolRisk.DIRECT_DEVICE_CHANGE
        override val declaration = functionDeclaration(name,
            "Borra el chat completo y su contexto del asistente del reloj, igual que su botón de borrar. Solo por solicitud explícita como limpia el historial. No borra registros de diagnóstico ni historial de otras aplicaciones.")
        override fun execute(arguments: JSONObject): JSONObject =
            if (AssistantLifecycleBus.requestClearConversation()) JSONObject().put("status", "ok").put("message", "Conversación borrada.")
            else error("No pude borrar la conversación en este momento.")
    }

    private inner class CloseAssistantTool : AgentTool {
        override val name = "close_assistant"
        override val risk = ToolRisk.READ_ONLY
        override val declaration = functionDeclaration(name,
            "Cierra este asistente del reloj y detiene su escucha y voz. Solo cuando el usuario pida explícitamente ciérrate o cerrar el asistente; no cierra otras aplicaciones.")
        override fun execute(arguments: JSONObject): JSONObject =
            if (AssistantLifecycleBus.requestClose()) JSONObject().put("status", "ok").put("message", "Cerrando el asistente.")
            else error("No pude cerrar la pantalla del asistente.")
    }

    private inner class OpenAppTool : AgentTool {
        override val name = "open_app"
        override val risk = ToolRisk.READ_ONLY
        override val declaration = functionDeclaration(
            name,
            "Abre una aplicación instalada en el reloj o teléfono. Respeta siempre el dispositivo solicitado; si se pide teléfono usa device=phone.",
            JSONObject()
                .put("app_name", stringProperty("Nombre de la aplicación, por ejemplo WhatsApp, Maps o YouTube Music."))
                .put("device", stringProperty("watch o phone; usa phone si el usuario lo pide.")),
            listOf("app_name")
        )

        override fun execute(arguments: JSONObject): JSONObject {
            val requestedName = arguments.optString("app_name").trim()
            if (requestedName.isBlank()) return error("Falta el nombre de la aplicación.")
            executeOnPhone("open_app", arguments)?.let { return it }
            val launcherIntent = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
            val requestedNormalized = normalizeForMatch(requestedName)
            val requestedVariants = appSearchVariants(requestedNormalized)
            val match = application.packageManager
                .queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
                .mapNotNull { resolveInfo ->
                    val label = resolveInfo.loadLabel(application.packageManager)?.toString()
                        ?.takeIf(String::isNotBlank)
                        ?: return@mapNotNull null
                    val candidateVariants = listOf(
                        normalizeForMatch(label),
                        normalizeForMatch(resolveInfo.activityInfo.packageName)
                    )
                    val score = requestedVariants.minOf { requested ->
                        candidateVariants.minOf { candidate ->
                            appNameMatchScore(requested, candidate)
                        }
                    }
                    if (score == Int.MAX_VALUE) null else Triple(score, label, resolveInfo)
                }
                .minWithOrNull(compareBy<Triple<Int, String, android.content.pm.ResolveInfo>>(
                    { it.first },
                    { it.second.length }
                ))
                ?: return error("No encontré una aplicación llamada '$requestedName'.")

            val component = match.third.activityInfo
            val intent = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(component.packageName, component.name)
            return launchIntent(intent, "Se abrió ${match.second}.")
        }
    }

    private inner class OpenGoogleHomeTool : AgentTool {
        override val name = "open_google_home"
        override val risk = ToolRisk.READ_ONLY
        override val declaration = functionDeclaration(
            name,
            "Abre la aplicación Google Home en el reloj. No es la pantalla de inicio. Para abrirla en el teléfono usa open_app con device=phone."
        )

        override fun execute(arguments: JSONObject): JSONObject {
            val intent = application.packageManager.getLaunchIntentForPackage(GOOGLE_HOME_PACKAGE)
                ?: return error("Google Home no está instalado en el reloj.")
            return launchIntent(
                intent,
                "Se abrió Google Home en el reloj."
            )
        }
    }

    private inner class SearchPlacesTool : AgentTool {
        override val name = "search_places"
        override val risk = ToolRisk.READ_ONLY
        override val declaration = functionDeclaration(
            name,
            "Busca un lugar, comercio o categoría cercana y abre los resultados en Maps.",
            JSONObject()
                .put("query", stringProperty("Lugar o búsqueda, por ejemplo cafeterías cercanas o Museo Soumaya."))
                .put("device", stringProperty("watch o phone; usa phone si el usuario lo pide.")),
            listOf("query")
        )

        override fun execute(arguments: JSONObject): JSONObject {
            val query = arguments.optString("query").trim()
            if (query.isBlank()) return error("Falta el lugar que deseas buscar.")
            executeOnPhone("search_places", arguments)?.let { return it }
            val uri = Uri.parse("geo:0,0?q=${Uri.encode(query)}")
            return launchIntent(Intent(Intent.ACTION_VIEW, uri), "Se abrió Maps buscando $query.")
        }
    }

    private inner class StartNavigationTool : AgentTool {
        override val name = "start_navigation"
        override val risk = ToolRisk.OPENS_CONFIRMATION_UI
        override val declaration = functionDeclaration(
            name,
            "Abre navegación paso a paso hacia un destino en la aplicación de mapas.",
            JSONObject()
                .put("destination", stringProperty("Dirección, negocio o nombre del destino."))
                .put("mode", stringProperty("Modo: walking, driving o bicycling."))
                .put("device", stringProperty("watch o phone; usa phone si el usuario lo pide.")),
            listOf("destination")
        )

        override fun execute(arguments: JSONObject): JSONObject {
            val destination = arguments.optString("destination").trim()
            if (destination.isBlank()) return error("Falta el destino.")
            executeOnPhone("navigation", arguments)?.let { return it }
            val mode = when (arguments.optString("mode").lowercase(Locale.ROOT)) {
                "driving" -> "d"
                "bicycling" -> "b"
                else -> "w"
            }
            val navigationIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("google.navigation:q=${Uri.encode(destination)}&mode=$mode")
            )
            val supported = navigationIntent.resolveActivity(application.packageManager) != null
            val intent = if (supported) navigationIntent else Intent(
                Intent.ACTION_VIEW,
                Uri.parse("geo:0,0?q=${Uri.encode(destination)}")
            )
            return launchIntent(intent, "Se abrió la navegación hacia $destination.")
        }
    }

    private fun resolveContact(target: String): Contacto? {
        ContactMatcher.directo(target)?.let { return it }
        if (
            application.checkSelfPermission(Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            PermissionRequestBus.requestContactsPermission()
            throw IllegalStateException(
                "Se necesita permiso de Contactos. Concédelo en el diálogo y repite la orden."
            )
        }
        return application.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            null,
            null,
            null
        )?.use { cursor ->
            ContactMatcher.elegir(target, generateSequence { if (cursor.moveToNext()) cursor else null }.map {
                Contacto(it.getString(0).orEmpty(), PhoneNumberUtils.normalizeNumber(it.getString(1).orEmpty()))
            })
        }
    }

    private fun executeOnPhone(action: String, arguments: JSONObject): JSONObject? =
        if (arguments.optString("device").equals("phone", ignoreCase = true)) {
            phoneActions.execute(action, arguments)
        } else {
            null
        }

    private fun launchIntent(intent: Intent, message: String): JSONObject {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            application.startActivity(intent)
            JSONObject().put("status", "ok").put("message", message)
        } catch (_: ActivityNotFoundException) {
            error("El reloj no tiene una aplicación compatible para esta acción.")
        } catch (exception: Exception) {
            error(exception.localizedMessage ?: "No se pudo abrir la aplicación solicitada.")
        }
    }

    private fun error(message: String): JSONObject =
        JSONObject().put("status", "error").put("message", message)

    private fun ok(message: String): JSONObject =
        JSONObject().put("status", "ok").put("message", message)

    private fun JSONObject.optIntStrict(name: String): Int? {
        if (!has(name) || isNull(name)) return null
        return when (val value = opt(name)) {
            is Number -> value.toInt()
            is String -> value.trim().toDoubleOrNull()?.toInt()
            else -> null
        }
    }

    internal companion object {
        const val MAX_TIMER_SECONDS = 7 * 24 * 60 * 60
        const val MAX_EVENT_MINUTES = 7 * 24 * 60
        const val GOOGLE_HOME_PACKAGE = "com.google.android.apps.chromecast.app"

        fun normalizeForMatch(value: String): String =
            Normalizer.normalize(value, Normalizer.Form.NFD)
                .replace("\\p{Mn}+".toRegex(), "")
                .lowercase(Locale.ROOT)
                .replace("[^a-z0-9]+".toRegex(), " ")
                .trim()

        fun appSearchVariants(normalizedName: String): Set<String> {
            val withoutVendor = normalizedName
                .split(' ')
                .filterNot { it in APP_VENDOR_WORDS }
                .joinToString(" ")
                .trim()
            return setOf(normalizedName, withoutVendor).filter(String::isNotBlank).toSet()
        }

        /** Contener el texto solo vale con tres letras o más: «it» está dentro de «Fitness», y «x» dentro de casi todo. */
        fun appNameMatchScore(requested: String, candidate: String): Int = when {
            requested.isBlank() || candidate.isBlank() -> Int.MAX_VALUE
            requested == candidate -> 0
            candidate.startsWith(requested) || candidate.length >= 3 && requested.startsWith(candidate) -> 1
            requested.length < 3 -> Int.MAX_VALUE
            candidate.contains(requested) || candidate.length >= 3 && requested.contains(candidate) -> 2
            requested.split(' ').all { token -> candidate.contains(token) } -> 3
            else -> Int.MAX_VALUE
        }

        val APP_VENDOR_WORDS = setOf(
            "google",
            "android",
            "aplicacion",
            "aplicaciones",
            "app"
        )
    }
}

internal val WATCH_ONLY_TOOLS = setOf("set_alarm", "set_timer", "show_alarms",
    "open_system_settings", "get_battery_level", "open_google_home", "close_assistant", "clear_conversation")

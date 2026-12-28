package com.oficial.gemini.proxy

import com.oficial.gemini.core.proxy.ContactMatcher
import com.oficial.gemini.core.proxy.ContactMatcher.Contacto
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import android.util.Log
import com.oficial.gemini.core.proxy.ProxyProtocol
import java.text.Normalizer
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import org.json.JSONObject

object PhoneActionExecutor {
    fun execute(context: Context, request: JSONObject): JSONObject {
        val action = request.optString(ProxyProtocol.FIELD_ACTION)
        val args = request.optJSONObject(ProxyProtocol.FIELD_ARGUMENTS) ?: JSONObject()
        if (action == "control_media") return com.oficial.gemini.media.PhoneMediaExecutor.execute(context, args)
        if (action == "poweramp_playlist") return com.oficial.gemini.media.PhoneMediaExecutor.playlist(context, args)
        if (action == "weather") return currentWeather(args.optString("location"))
        if (action == "open_app") {
            val matches = com.oficial.gemini.PhoneAppCatalog.resolve(context, args.optString("app_name"))
            com.oficial.gemini.companion.PhoneDiagnosticStore(context).record("app_resolution",
                mapOf("requestId" to request.optString(ProxyProtocol.FIELD_REQUEST_ID), "matches" to matches.size,
                    "selectedPackage" to matches.singleOrNull()?.packageName))
            if (matches.isEmpty()) return error("No encuentro esa app entre las aplicaciones que se pueden abrir en el teléfono. Revisa Aplicaciones del teléfono en el auxiliar.")
            if (matches.size > 1) return error("Hay varias coincidencias: ${matches.take(5).joinToString { "${it.label} (${it.packageName})" }}. Elige la preferida en Aplicaciones del teléfono, o di el paquete completo. No abrí ninguna.")
            val app = matches.single()
            return runCatching {
                context.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setClassName(app.packageName, app.activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                JSONObject().put("status", "ok").put("message", "Se solicitó abrir ${app.label} en el teléfono.")
            }.getOrElse { error("No se pudo abrir ${app.label} en el teléfono.") }
        }
        val contact = if (action == "dial" || action == "message") try {
            resolveContact(context, args.optString("target"))
        } catch (varios: IllegalStateException) { return error(varios.message.orEmpty()) } else null
        val intent = when (action) {
            "dial" -> contact?.let { Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", it.numero, null)) }
            "message" -> contact?.let {
                Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", it.numero, null))
                    .putExtra("sms_body", args.optString("message"))
            }
            "calendar" -> calendarIntent(args)
            "reminder" -> Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, args.optInt("hour"))
                .putExtra(AlarmClock.EXTRA_MINUTES, args.optInt("minute"))
                .putExtra(AlarmClock.EXTRA_MESSAGE, args.optString("message"))
            "navigation" -> Intent(
                Intent.ACTION_VIEW,
                Uri.parse("google.navigation:q=${Uri.encode(args.optString("destination"))}&mode=w")
            )
            "search_places" -> Intent(
                Intent.ACTION_VIEW,
                Uri.parse("geo:0,0?q=${Uri.encode(args.optString("query"))}")
            )
            else -> null
        } ?: return error("No se encontró una aplicación compatible o faltan datos.")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            JSONObject()
                .put("status", "ok")
                .put("message", contact?.let { "Se abrió en el teléfono, preparado para ${it.nombre}. Confírmalo ahí." }
                    ?: "La acción se abrió en el teléfono.")
        }.getOrElse { error(it.localizedMessage ?: "No se pudo abrir la acción en el teléfono.") }
    }

    private fun currentWeather(location: String): JSONObject {
        if (location.isBlank()) return error("Indica una ciudad o ubicación.")
        return runCatching {
            val encoded = URLEncoder.encode(location, StandardCharsets.UTF_8.name())
            val geocoding = getJson(
                "https://geocoding-api.open-meteo.com/v1/search" +
                    "?name=$encoded&count=1&language=es&format=json"
            )
            val place = geocoding.optJSONArray("results")?.optJSONObject(0)
                ?: return error("No encontré esa ubicación.")
            val latitude = place.getDouble("latitude")
            val longitude = place.getDouble("longitude")
            val forecast = getJson(
                "https://api.open-meteo.com/v1/forecast" +
                    "?latitude=$latitude&longitude=$longitude" +
                    "&current=temperature_2m,apparent_temperature,relative_humidity_2m," +
                    "precipitation,weather_code,wind_speed_10m" +
                    "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                    "&timezone=auto&forecast_days=1"
            )
            val current = forecast.getJSONObject("current")
            val daily = forecast.getJSONObject("daily")
            JSONObject()
                .put("status", "ok")
                .put("location", listOfNotNull(
                    place.optString("name").takeIf(String::isNotBlank),
                    place.optString("admin1").takeIf(String::isNotBlank),
                    place.optString("country").takeIf(String::isNotBlank)
                ).joinToString(", "))
                .put("temperature_c", current.optDouble("temperature_2m"))
                .put("apparent_temperature_c", current.optDouble("apparent_temperature"))
                .put("humidity_percent", current.optInt("relative_humidity_2m"))
                .put("precipitation_mm", current.optDouble("precipitation"))
                .put("weather_code", current.optInt("weather_code"))
                .put("condition", weatherDescription(current.optInt("weather_code")))
                .put("wind_kmh", current.optDouble("wind_speed_10m"))
                .put("today_max_c", daily.optJSONArray("temperature_2m_max")?.optDouble(0))
                .put("today_min_c", daily.optJSONArray("temperature_2m_min")?.optDouble(0))
                .put(
                    "precipitation_probability_percent",
                    daily.optJSONArray("precipitation_probability_max")?.optInt(0)
                )
                .put("source", "Open-Meteo.com")
                .put("attribution", "Datos meteorológicos: Open-Meteo.com")
        }.getOrElse { throwable ->
            Log.w(
                LOG_TAG,
                "weather request failed type=${throwable.javaClass.simpleName}",
                throwable
            )
            error(throwable.localizedMessage ?: "No se pudo consultar el clima.")
        }
    }

    private fun getJson(url: String): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 8_000
        connection.readTimeout = 8_000
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "GeminiAssistant/1.0")
        return try {
            val status = connection.responseCode
            if (status !in 200..299) {
                throw java.io.IOException("El servicio meteorológico devolvió $status.")
            }
            connection.inputStream.bufferedReader(StandardCharsets.UTF_8).use {
                JSONObject(it.readText())
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun error(message: String): JSONObject = JSONObject()
        .put("status", "error")
        .put("message", message)

    private fun calendarIntent(args: JSONObject): Intent? {
        val start = runCatching {
            LocalDateTime.of(
                LocalDate.parse(args.optString("date")),
                LocalTime.parse(args.optString("start_time"))
            ).atZone(ZoneId.systemDefault())
        }.getOrNull() ?: return null
        val duration = args.optInt("duration_minutes", 60).coerceIn(1, 10_080)
        return Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start.toInstant().toEpochMilli())
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start.plusMinutes(duration.toLong()).toInstant().toEpochMilli())
            putExtra(CalendarContract.Events.TITLE, args.optString("title"))
            args.optString("location").takeIf(String::isNotBlank)?.let {
                putExtra(CalendarContract.Events.EVENT_LOCATION, it)
            }
        }
    }

    private fun resolveContact(context: Context, target: String): Contacto? {
        ContactMatcher.directo(target)?.let { return it }
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        return context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            null, null, null
        )?.use { cursor ->
            ContactMatcher.elegir(target, generateSequence { if (cursor.moveToNext()) cursor else null }.map {
                Contacto(it.getString(0).orEmpty(), PhoneNumberUtils.normalizeNumber(it.getString(1).orEmpty()))
            })
        }
    }

    private fun normalize(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace("\\p{Mn}+".toRegex(), "")
        .lowercase(Locale.ROOT)
        .trim()

    private const val LOG_TAG = "GeminiPhoneActions"
}

internal fun weatherDescription(code: Int): String = when (code) {
    0 -> "cielo despejado"
    1 -> "mayormente despejado"
    2 -> "parcialmente nublado"
    3 -> "nublado"
    45, 48 -> "niebla"
    in 51..57 -> "llovizna"
    in 61..67 -> "lluvia"
    in 71..77 -> "nieve"
    in 80..82 -> "chubascos"
    85, 86 -> "chubascos de nieve"
    in 95..99 -> "tormenta eléctrica"
    else -> "condiciones variables"
}

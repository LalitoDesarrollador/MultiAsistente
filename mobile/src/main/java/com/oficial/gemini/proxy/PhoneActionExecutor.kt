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
import com.oficial.gemini.core.proxy.ProxyProtocol
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.json.JSONObject

object PhoneActionExecutor {
    fun execute(context: Context, request: JSONObject): JSONObject {
        val action = request.optString(ProxyProtocol.FIELD_ACTION)
        val args = request.optJSONObject(ProxyProtocol.FIELD_ARGUMENTS) ?: JSONObject()
        if (action == "control_media") return com.oficial.gemini.media.PhoneMediaExecutor.execute(context, args)
        if (action == "poweramp_playlist") return com.oficial.gemini.media.PhoneMediaExecutor.playlist(context, args)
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
            val target = args.optString("target")
            resolveContact(context, target) ?: return error("No encontré un número para '$target'.")
        } catch (motivo: IllegalStateException) { return error(motivo.message.orEmpty()) } else null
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
        }.getOrElse { error("No se pudo abrir la acción en el teléfono.") }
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
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
            throw IllegalStateException("Falta el permiso de Contactos en la app del teléfono. Concédelo ahí y repite la orden.")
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
}

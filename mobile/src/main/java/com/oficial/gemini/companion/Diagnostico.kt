package com.oficial.gemini.companion

import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Texto del informe que se exporta. [informe] es lo que devuelve el reloj; su lista «events» puede traer conversaciones. */
internal fun buildDiagnosticExport(appVersion: String?, eventosTelefono: JSONArray, informe: JSONObject, ahora: Long): String = buildString {
    appendLine("Gemini Assistant - diagnóstico")
    appendLine("Generado: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSSZ", Locale.US).format(Date(ahora))}")
    appendLine()
    appendLine("TELÉFONO")
    appendLine("Fabricante: ${Build.MANUFACTURER}")
    appendLine("Modelo: ${Build.MODEL}")
    appendLine("Android SDK: ${Build.VERSION.SDK_INT}")
    appendLine("Versión de app: $appVersion")
    appendLine("Eventos técnicos:")
    appendLine(eventosTelefono.toString(2))
    appendLine()
    appendLine("RELOJ")
    appendLine(informe.toString(2))
    appendLine()
    appendLine(pieDePrivacidad(conversaciones(informe)))
}

/** Cuántos eventos del informe son conversaciones, o null si no trae la lista y no se puede saber. */
internal fun conversaciones(informe: JSONObject): Int? =
    informe.optJSONArray("events")?.let { eventos -> (0 until eventos.length()).count { eventos.optJSONObject(it)?.optString("event") == "conversation" } }

internal fun pieDePrivacidad(conversaciones: Int?): String = "Privacidad: no se incluyen grabaciones de voz ni la clave de API. " + when (conversaciones) {
    null -> "No se pudo comprobar si hay conversaciones: revisa el archivo antes de compartirlo."
    0 -> "Tampoco hay conversaciones."
    else -> "SÍ INCLUYE CONVERSACIONES ($conversaciones entradas): revisa el archivo antes de compartirlo."
}

internal fun nombreDelDiagnostico(ahora: Long) =
    "gemini-assistant-diagnostico-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(ahora))}.txt"

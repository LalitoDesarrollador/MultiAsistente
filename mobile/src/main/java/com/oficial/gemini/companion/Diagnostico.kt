package com.oficial.gemini.companion

import android.os.Build
import com.oficial.gemini.core.idioma.tr
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Texto del informe que se exporta. [informe] es lo que devuelve el reloj; su lista «events» puede traer conversaciones. */
internal fun buildDiagnosticExport(appVersion: String?, eventosTelefono: JSONArray, informe: JSONObject, ahora: Long): String = buildString {
    appendLine(tr("Multi Asistente - diagnóstico"))
    appendLine(tr("Generado: {0}", SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSSZ", Locale.US).format(Date(ahora))))
    appendLine()
    appendLine(tr("TELÉFONO"))
    appendLine(tr("Fabricante: {0}", Build.MANUFACTURER))
    appendLine(tr("Modelo: {0}", Build.MODEL))
    appendLine("Android SDK: ${Build.VERSION.SDK_INT}")
    appendLine(tr("Versión de app: {0}", appVersion))
    appendLine(tr("Eventos técnicos:"))
    appendLine(eventosTelefono.toString(2))
    appendLine()
    appendLine(tr("RELOJ"))
    appendLine(informe.toString(2))
    appendLine()
    appendLine(pieDePrivacidad(conversaciones(informe)))
}

/** Cuántos eventos del informe son conversaciones, o null si no trae la lista y no se puede saber. */
internal fun conversaciones(informe: JSONObject): Int? =
    informe.optJSONArray("events")?.let { eventos -> (0 until eventos.length()).count { eventos.optJSONObject(it)?.optString("event") == "conversation" } }

internal fun pieDePrivacidad(conversaciones: Int?): String = tr("Privacidad: no se incluyen grabaciones de voz ni la clave de API. ") + when (conversaciones) {
    null -> tr("No se pudo comprobar si hay conversaciones: revisa el archivo antes de compartirlo.")
    0 -> tr("Tampoco hay conversaciones.")
    else -> tr("SÍ INCLUYE CONVERSACIONES ({0} entradas): revisa el archivo antes de compartirlo.", conversaciones)
}

internal fun nombreDelDiagnostico(ahora: Long) =
    "multi-asistente-diagnostico-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(ahora))}.txt"

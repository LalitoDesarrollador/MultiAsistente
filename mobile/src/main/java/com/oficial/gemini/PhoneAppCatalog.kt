package com.oficial.gemini

import android.content.Context
import android.content.Intent
import java.text.Normalizer
import java.util.Locale

internal data class PhoneApp(val label: String, val packageName: String, val activity: String, val applicationLabel: String = label)

internal object PhoneAppCatalog {
    fun resolve(context: Context, request: String): List<PhoneApp> {
        val preferred = context.getSharedPreferences("phone_app_preferences", Context.MODE_PRIVATE)
            .getString(appNameKey(request), null)
        return choose(request, load(context), preferred)
    }
    /** La que eligió el usuario para ese nombre gana siempre; [matches] descarta a veces la que él prefiere. */
    fun choose(request: String, apps: List<PhoneApp>, preferred: String?): List<PhoneApp> =
        apps.filter { it.packageName == preferred && appNameKey(it.label) == appNameKey(request) }.ifEmpty { matches(request, apps) }
    fun prefer(context: Context, app: PhoneApp) {
        context.getSharedPreferences("phone_app_preferences", Context.MODE_PRIVATE).edit()
            .putString(appNameKey(app.label), app.packageName).apply()
    }
    /** De [apps], los paquetes que el usuario eligió para su nombre. */
    fun preferred(context: Context, apps: List<PhoneApp>): Set<String> {
        val chosen = context.getSharedPreferences("phone_app_preferences", Context.MODE_PRIVATE)
        return apps.filter { chosen.getString(appNameKey(it.label), null) == it.packageName }.mapTo(HashSet()) { it.packageName }
    }
    fun load(context: Context): List<PhoneApp> {
        val pm = context.packageManager
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.exported && it.activityInfo.enabled && it.activityInfo.applicationInfo.enabled }
            .map { PhoneApp(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.activityInfo.name,
                pm.getApplicationLabel(it.activityInfo.applicationInfo).toString()) }
            .distinctBy { it.packageName }.sortedBy { appNameKey(it.label) }
    }

    fun matches(request: String, apps: List<PhoneApp>): List<PhoneApp> {
        val wanted = appNameKey(request)
        if (wanted.isBlank()) return emptyList()
        apps.filter { appNameKey(it.packageName) == wanted }.takeIf { it.isNotEmpty() }?.let { return it }
        val exact = apps.filter { wanted in listOf(appNameKey(it.label), appNameKey(it.applicationLabel)) }
        if (exact.size == 1) return exact
        if (exact.size > 1) {
            val definitive = exact.filter { appNameKey(it.packageName).endsWith(" $wanted") }
            return definitive.ifEmpty { exact }
        }
        // Package suffixes help with abbreviated launcher labels without a per-app alias table.
        val suffix = apps.filter { appNameKey(it.packageName).endsWith(" $wanted") }
        if (suffix.isNotEmpty()) return suffix
        val partial = apps.filter { app -> listOf(app.label, app.applicationLabel).any {
            " ${appNameKey(it)} ".contains(" $wanted ")
        } }
        if (partial.isNotEmpty()) return partial
        // Only one edit in a sufficiently long name, and never choose among ties.
        return apps.filter { app -> listOf(app.label, app.applicationLabel).any {
            val candidate = appNameKey(it)
            wanted.length >= 6 && candidate.length >= 6 && oneEditApart(wanted, candidate)
        } }
    }
}

internal fun appNameKey(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)
    .replace("+", " plus ").replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
    .replace(Regex("\\byt\\b"), "youtube")

internal fun oneEditApart(a: String, b: String): Boolean {
    if (kotlin.math.abs(a.length - b.length) > 1) return false
    var i = 0; var j = 0; var edits = 0
    while (i < a.length && j < b.length) {
        if (a[i] == b[j]) { i++; j++; continue }
        if (++edits > 1) return false
        if (a.length >= b.length) i++
        if (b.length >= a.length) j++
    }
    return edits + (a.length - i) + (b.length - j) <= 1
}

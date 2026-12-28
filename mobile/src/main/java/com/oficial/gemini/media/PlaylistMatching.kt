package com.oficial.gemini.media

import java.text.Normalizer
import java.util.Locale

data class PowerampPlaylist(val id: Long, val name: String, val path: String, val tracks: Int)

internal fun playlistKey(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFD)
    .replace(Regex("\\p{Mn}+"), "").lowercase(Locale.ROOT)
    .replace(Regex("\\.(m3u8?|pls|wpl)$"), "")
    .replace("+", " plus ").replace(Regex("[^a-z0-9]+"), " ").trim()
    .split(Regex("\\s+")).joinToString(" ") { if (it == "dos") "2" else it }

/** Exact names win. Partial/fuzzy matches never discard close alternatives or numeric qualifiers. */
internal fun matchPlaylists(catalog: List<PowerampPlaylist>, query: String): List<PowerampPlaylist> {
    val wanted = playlistKey(query)
    if (wanted.isBlank() || wanted.length > 160) return emptyList()
    Regex("^id (\\d+)$").matchEntire(wanted)?.let { match ->
        val id = match.groupValues[1].toLongOrNull() ?: return emptyList()
        return catalog.filter { it.id == id }
    }
    catalog.filter { playlistKey(it.name) == wanted }.takeIf { it.isNotEmpty() }?.let { return it }
    val words = wanted.split(' ').toSet()
    val partial = catalog.filter { playlistKey(it.name).split(' ').toSet().containsAll(words) }
    if (partial.isNotEmpty()) return partial
    if (wanted.length < 6) return emptyList()
    return catalog.filter { item ->
        val candidate = playlistKey(item.name)
        Regex("\\d+").findAll(candidate).map { it.value }.toList() ==
            Regex("\\d+").findAll(wanted).map { it.value }.toList() && oneEdit(candidate, wanted)
    }
}

private fun oneEdit(a: String, b: String): Boolean {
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

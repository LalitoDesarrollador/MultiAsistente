package com.oficial.gemini.home

import android.content.Context
import java.security.MessageDigest

/** Persist a bounded tombstone BEFORE any external action, including across process death. */
internal object HomeRequestGuard {
    @Synchronized fun claim(context: Context, source: String, requestId: String, issuedAt: Long): Boolean {
        val now = System.currentTimeMillis()
        if (requestId.length !in 16..80 || issuedAt <= 0 || now - issuedAt !in -5_000L..15_000L) return false
        val key = MessageDigest.getInstance("SHA-256").digest("$source:$requestId".toByteArray())
            .joinToString("") { "%02x".format(it) }
        val preferences = context.getSharedPreferences("home_request_guard", Context.MODE_PRIVATE)
        if (preferences.contains(key)) return false
        val edit = preferences.edit()
        preferences.all.entries.sortedBy { it.value as? Long ?: 0L }.let { entries ->
            entries.filter { now - (it.value as? Long ?: 0L) > 120_000 }.forEach { edit.remove(it.key) }
            // Do not evict live tombstones: reject excess traffic until the window expires.
            if (entries.count { now - (it.value as? Long ?: 0L) <= 120_000 } >= 64) return false
        }
        return edit.putLong(key, now).commit()
    }
}

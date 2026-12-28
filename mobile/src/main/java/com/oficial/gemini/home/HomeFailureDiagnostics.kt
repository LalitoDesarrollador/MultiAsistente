package com.oficial.gemini.home

import com.google.home.HomeException
import java.util.Collections
import java.util.IdentityHashMap

/** Only fixed exception categories and numeric SDK codes. Never messages, stacks or device IDs. */
internal fun homeFailureMetadata(error: Throwable?): Map<String, Any> {
    val seen = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
    val categories = mutableListOf<String>()
    val codes = mutableListOf<Int>()
    val subCodes = mutableListOf<Int>()
    var current = error
    while (current != null && categories.size < 6 && seen.add(current)) {
        categories += when (current) {
            is HomeException -> "home_sdk"
            is SecurityException -> "security"
            is IllegalArgumentException -> "invalid_argument"
            is IllegalStateException -> "invalid_state"
            is NullPointerException -> "null_value"
            is UnsupportedOperationException -> "unsupported"
            is java.io.IOException -> "io"
            is kotlinx.coroutines.CancellationException -> "cancelled"
            else -> "other"
        }
        if (current is HomeException) {
            codes += current.error.code
            subCodes += current.getSubErrorCodes().take(8)
        }
        current = current.cause
    }
    return mapOf("exceptionCategories" to categories, "sdkCodes" to codes, "sdkSubCodes" to subCodes.take(8))
}

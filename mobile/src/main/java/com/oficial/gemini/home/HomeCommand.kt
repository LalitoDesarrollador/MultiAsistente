package com.oficial.gemini.home

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

internal enum class HomeCommandResult {
    ACCEPTED, NOT_AUTHORIZED, NOT_SUPPORTED, NOT_SENT, UNKNOWN
}

/** No retries: a lost response does not prove that the physical action failed. */
internal suspend fun executeHomeCommand(
    authorized: suspend () -> Boolean,
    supported: Boolean,
    timeoutMillis: Long = 10_000,
    send: suspend () -> Unit,
): HomeCommandResult {
    if (!supported) return HomeCommandResult.NOT_SUPPORTED
    var started = false
    return try {
        withTimeoutOrNull(timeoutMillis) {
            if (!authorized()) return@withTimeoutOrNull HomeCommandResult.NOT_AUTHORIZED
            started = true
            send()
            HomeCommandResult.ACCEPTED
        } ?: if (started) HomeCommandResult.UNKNOWN else HomeCommandResult.NOT_SENT
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        if (started) HomeCommandResult.UNKNOWN else HomeCommandResult.NOT_SENT
    }
}

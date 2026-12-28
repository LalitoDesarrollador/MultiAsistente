package com.oficial.gemini.presentation

/** Keep 250 ms of trailing quiet for word endings; trim only silence actually measured. */
internal fun trimRecordedTail(pcm: ByteArray, trailingSilenceMillis: Long): ByteArray {
    val removableMillis = (trailingSilenceMillis - 250L).coerceAtLeast(0L)
    val bytesToRemove = (removableMillis.coerceAtMost(pcm.size.toLong() / 32L) * 32L).toInt()
    return if (bytesToRemove == 0) pcm else pcm.copyOf(pcm.size - bytesToRemove)
}

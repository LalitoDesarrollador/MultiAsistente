package com.oficial.gemini.presentation

import com.oficial.gemini.core.network.GeminiLiveConnection
import kotlinx.coroutines.*

/** A single foreground owner's idle socket. No audio, timers or callbacks after disposal. */
internal class LiveLease(private val scope: CoroutineScope) {
    private var cached: GeminiLiveConnection? = null
    private var expiry: Job? = null
    private var active = false

    @Synchronized fun resume() { active = true }
    @Synchronized fun stop() {
        active = false
        expiry?.cancel()
        cached?.close()
        cached = null
    }
    @Synchronized fun take(key: String, preview: (String) -> Unit): GeminiLiveConnection? {
        val socket = cached ?: return null
        cached = null
        expiry?.cancel()
        if (active && socket.nextTurn(key, preview)) return socket
        socket.close()
        return null
    }
    @Synchronized fun hold(socket: GeminiLiveConnection) {
        socket.detachPreview()
        if (!active || !scope.isActive) { socket.close(); return }
        expiry?.cancel()
        cached?.close()
        cached = socket
        expiry = scope.launch {
            delay(12_000)
            synchronized(this@LiveLease) {
                if (cached === socket) { cached = null; socket.close() }
            }
        }
    }
}

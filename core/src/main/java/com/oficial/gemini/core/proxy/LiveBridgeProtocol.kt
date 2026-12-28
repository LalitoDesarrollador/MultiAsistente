package com.oficial.gemini.core.proxy

import com.oficial.gemini.core.idioma.Idioma
import java.io.DataInputStream
import java.io.DataOutputStream

object LiveBridgeProtocol {
    const val HEALTH = "/gemini/live/health"
    const val HEALTH_REPLY = "/gemini/live/health/reply"
    const val CHANNEL = "/gemini/live/audio/"
    /** La ruta lleva el idioma en que se va a hablar, que es el del reloj: el teléfono puede tener otro hasta que se abra su app. */
    fun channel(language: String, session: String) = "$CHANNEL$language/$session"
    fun language(path: String): String? = path.removePrefix(CHANNEL).substringBefore('/', "").takeIf(Idioma::valido)
    const val MAX_FRAME = 16_384
    const val MAX_PCM_BYTES = 16_000 * 2 * 12
    fun read(input: DataInputStream): ByteArray {
        val size = input.readInt()
        require(size in 0..MAX_FRAME) { "Invalid Live frame" }
        return ByteArray(size).also(input::readFully)
    }
    fun write(output: DataOutputStream, bytes: ByteArray) {
        require(bytes.size <= MAX_FRAME)
        output.writeInt(bytes.size)
        output.write(bytes)
        output.flush()
    }
}

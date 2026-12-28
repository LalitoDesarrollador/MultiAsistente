package com.oficial.gemini.core.dibujo

import kotlin.math.abs
import kotlin.math.min

/**
 * Lo que hace el asistente, dicho con la forma de los hilos. [tension] 1 = hilos sueltos, 0 = una sola línea; [trazo], cuánto del dibujo
 * está trazado; [voz], si los hilos siguen el volumen; con [vel] 0 el dibujo se queda quieto.
 */
enum class Modo(
    val tension: Float, val luz: Float, val blanco: Float, val trazo: Float, val vel: Float,
    val voz: Boolean = false, val base: Float = 0f, val corte: Boolean = false, val error: Boolean = false
) {
    REPOSO(.75f, .55f, 0f, 1f, .5f),
    CONECTANDO(.8f, .7f, 0f, .42f, 1.2f),
    ESPERA(.25f, .55f, 0f, .7f, .5f),
    ESCUCHA(1f, 1f, 0f, 1f, 1f, voz = true),
    PIENSA(.6f, .8f, .25f, .8f, 1.8f, base = .08f),
    RESPONDE(1f, 1f, .8f, 1f, 1.25f, voz = true),
    PAUSA(.04f, .28f, 0f, 1f, 0f),
    RECONECTANDO(.5f, .6f, 0f, 1f, .8f, corte = true),
    ERROR(.3f, .4f, 0f, 1f, 0f, error = true)
}

/** Estado del dibujo entre un cuadro y el siguiente: pasa de un [Modo] a otro sin saltos. Lo usa un solo hilo. */
class Pulso(modo: Modo = Modo.REPOSO, var t: Float = 3.1f) {
    var tension = modo.tension; private set
    var luz = modo.luz; private set
    var blanco = modo.blanco; private set
    var trazo = modo.trazo; private set
    var nivel = modo.base; private set
    var corte = modo.corte; private set
    var error = modo.error; private set
    private var vel = modo.vel

    /** Avanza [dt] segundos hacia [modo]; [voz] es el volumen de quien habla, de 0 a 1. Devuelve false cuando ya no queda nada que mover. */
    fun avanzar(modo: Modo, voz: Float, dt: Float): Boolean {
        val q = min(1f, dt * 5)
        val meta = if (modo.voz) voz.coerceIn(0f, 1f) else modo.base
        val falta = abs(modo.tension - tension) + abs(modo.luz - luz) + abs(modo.blanco - blanco) + abs(modo.trazo - trazo) + abs(meta - nivel)
        tension += (modo.tension - tension) * q
        luz += (modo.luz - luz) * q
        blanco += (modo.blanco - blanco) * q
        trazo += (modo.trazo - trazo) * q
        if (abs(1f - trazo) < .002f) trazo = 1f // el dibujo completo no gira: si no se redondea, no llega nunca
        nivel += (meta - nivel) * min(1f, dt * if (meta > nivel) 14f else 6f)
        vel += (modo.vel - vel) * q
        corte = modo.corte; error = modo.error
        t += dt * vel
        return modo.vel != 0f || falta > .01f || vel > .02f
    }

    /** Llega de golpe a [modo]: para lo que se dibuja una sola vez o sin movimiento. */
    fun fijar(modo: Modo, voz: Float = if (modo.voz) .3f else modo.base) {
        tension = modo.tension; luz = modo.luz; blanco = modo.blanco; trazo = modo.trazo; vel = modo.vel
        nivel = if (modo.voz) voz.coerceIn(0f, 1f) else modo.base; corte = modo.corte; error = modo.error
    }
}

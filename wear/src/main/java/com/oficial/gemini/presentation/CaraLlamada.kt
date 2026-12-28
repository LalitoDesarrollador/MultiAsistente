package com.oficial.gemini.presentation

import com.oficial.gemini.core.dibujo.Modo
import com.oficial.gemini.core.idioma.traducir

/** Lo que enseña una esfera: la forma de los hilos, un título, una línea de apoyo y si se puede colgar. */
internal data class Cara(val modo: Modo, val titulo: String, val apoyo: String = "", val colgar: Boolean = false)

/** Texto con el que el teléfono avisa de que espera a que lo desbloqueen, y cuánto espera (Sesion.java). */
internal const val DESBLOQUEA = "Desbloquea el teléfono"
internal const val ESPERA_DESBLOQUEO_S = 30
/** El teléfono está activando el puente: se acaba de reiniciar, por ejemplo. Lleva unos segundos y es normal. */
internal const val ACTIVANDO = "Activando el puente en el teléfono"
/** A partir de aquí se dice que tarda. */
internal const val TARDA_MS = 10_000L

/** Los textos llegan del teléfono en español y en español se decide qué enseñar; el idioma elegido se pone al final. */
internal fun caraDe(estado: EstadoLlamada, nombre: String, denegado: Boolean = false, segundos: Int? = null, tarda: Boolean = false): Cara =
    enOriginal(estado, nombre, denegado, segundos, tarda).let { it.copy(titulo = traducir(it.titulo), apoyo = traducir(it.apoyo)) }

/** Los textos del teléfono y de la llamada se enseñan todos: aquí solo se reparten entre título y apoyo. */
private fun enOriginal(estado: EstadoLlamada, nombre: String, denegado: Boolean, segundos: Int?, tarda: Boolean): Cara {
    if (denegado) return Cara(Modo.ERROR, "Falta el permiso de micrófono", "Toca para abrir los ajustes")
    val texto = estado.texto.removeSuffix("…")
    return when (estado.fase) {
        FaseLlamada.REPOSO -> Cara(Modo.REPOSO, "Toca para llamar")
        FaseLlamada.COLGANDO -> Cara(Modo.ESPERA, texto.ifEmpty { "Colgando" }, "Un momento")
        FaseLlamada.TERMINADA -> partir(texto).let { (titulo, resto) -> Cara(Modo.REPOSO, titulo, resto ?: "Toca para llamar otra vez") }
        FaseLlamada.FALLO -> partir(texto).let { (titulo, resto) -> Cara(Modo.ERROR, titulo, when {
            titulo == "No alcanzo el teléfono" -> "$resto y toca"
            resto != null -> resto
            titulo == "El teléfono sigue bloqueado" -> "Desbloquéalo y toca otra vez"
            "activar el puente" in titulo -> "Actívalo en la app del teléfono"
            titulo == "Hay otra llamada en el teléfono" -> "Cuando termine, toca para llamar"
            else -> "Toca para intentar otra vez"
        }) }
        else -> when {
            estado.sinRed -> Cara(Modo.RECONECTANDO, "Recuperando la conexión", "La llamada sigue", true)
            estado.fase == FaseLlamada.LISTA && estado.responde -> Cara(Modo.RESPONDE, "$nombre responde", "Toca para interrumpir", true)
            estado.fase == FaseLlamada.LISTA && estado.microfono -> Cara(Modo.ESCUCHA, "Te escucho", "Toca para pausar", true)
            estado.fase == FaseLlamada.LISTA -> Cara(Modo.PAUSA, "Micrófono en pausa", "Toca para hablar", true)
            texto == DESBLOQUEA -> Cara(Modo.ESPERA, texto, when (segundos ?: 0) {
                0 -> "Un momento"; 1 -> "Espero 1 segundo"; else -> "Espero $segundos segundos"
            }, true)
            texto == ACTIVANDO -> Cara(Modo.CONECTANDO, "Activando el puente", if (tarda) "Puede tardar medio minuto" else "Unos segundos", true)
            else -> Cara(Modo.CONECTANDO, "Llamando a $nombre", when {
                tarda -> "Tarda más de lo normal"
                texto.isEmpty() || texto.startsWith("Llamando") -> "Un momento"
                else -> texto
            }, true)
        }
    }
}

/** «Qué pasó: qué hacer» se parte en título y apoyo. */
private fun partir(texto: String): Pair<String, String?> {
    val corte = texto.indexOf(": ")
    return if (corte < 0) texto to null else texto.take(corte) to texto.drop(corte + 2).replaceFirstChar(Char::uppercase)
}

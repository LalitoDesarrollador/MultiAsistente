package com.oficial.gemini.presentation

import com.oficial.gemini.core.dibujo.Modo
import com.oficial.gemini.core.idioma.tr
import com.oficial.gemini.core.idioma.traducir

/**
 * Lo que enseña la esfera central. Con [respuesta] la órbita se encoge arriba y el texto se lee completo debajo, firmado por [autor];
 * sin ella, la órbita es grande y debajo van [titulo] y [apoyo].
 */
internal data class CaraPrivado(
    val modo: Modo, val titulo: String = "", val apoyo: String = "", val autor: String = "", val respuesta: String? = null,
    val musica: Boolean = false, val ajustes: Boolean = false
)

/** Momento de la conversación. [aviso] es la fase del micrófono («Escuchando», «Conectando…») y, como [error], viene en español: se traduce al enseñarlo. */
internal data class Momento(
    val ultimo: ChatMessage? = null, val modelo: String = "", val error: String? = null,
    val escuchando: Boolean = false, val eligiendo: Boolean = false, val aviso: String = "Escuchando", val parcial: String = "",
    val pensando: Boolean = false, val activo: String? = null, val previa: String = "", val hablando: Boolean = false, val musica: Boolean = false
)

private const val TITULO_MAX = 72
/** Un error más largo no cabe bajo la órbita grande junto al botón de ajustes. */
private const val ERROR_CORTO = 26

internal fun caraPrivado(m: Momento): CaraPrivado {
    val aviso = m.aviso.removeSuffix("…")
    val oye = when (aviso) { "Escuchando" -> Modo.ESCUCHA; "Transcribiendo" -> Modo.PIENSA; else -> Modo.CONECTANDO }
    val respuesta = m.ultimo?.takeUnless { it.isUser }
    return when {
        m.escuchando && m.parcial.isNotEmpty() -> CaraPrivado(oye, if (m.parcial.length <= TITULO_MAX) m.parcial else "…" + m.parcial.takeLast(TITULO_MAX), traducir(aviso))
        m.pensando && m.previa.isNotBlank() -> CaraPrivado(Modo.PIENSA, autor = m.activo ?: m.modelo, respuesta = m.previa)
        // Si lo último no es una pregunta (llegó como audio), no se enseña la anterior como si fuera esta.
        m.pensando -> CaraPrivado(Modo.PIENSA, m.ultimo?.takeIf { it.isUser }?.visible()?.let { if (it.length <= TITULO_MAX) it else it.take(TITULO_MAX).trimEnd() + "…" } ?: tr("Un momento"), tr("Pensando"))
        !m.escuchando && !m.eligiendo && m.error != null -> traducir(m.error).let { error ->
            // Con música, el error va como texto: la portada no tiene sitio para sus botones.
            if (error.length <= ERROR_CORTO && !m.musica) CaraPrivado(Modo.ERROR, error, tr("Toca para intentar otra vez"), ajustes = true)
            else CaraPrivado(Modo.ERROR, autor = tr("Sin respuesta"), respuesta = error, musica = m.musica)
        }
        respuesta != null -> CaraPrivado(
            when { m.escuchando -> oye; m.eligiendo -> Modo.CONECTANDO; m.hablando -> Modo.RESPONDE; else -> Modo.REPOSO },
            autor = if (m.escuchando) traducir(aviso) else if (m.eligiendo) tr("Un momento") else respuesta.author(), respuesta = respuesta.text, musica = m.musica)
        m.escuchando -> CaraPrivado(oye, tr("¿Qué necesitas?"), traducir(aviso), ajustes = true)
        m.eligiendo -> CaraPrivado(Modo.CONECTANDO, tr("¿Qué necesitas?"), tr("Un momento"), ajustes = true)
        else -> CaraPrivado(Modo.REPOSO, tr("Toca para hablar"), m.modelo, ajustes = true)
    }
}

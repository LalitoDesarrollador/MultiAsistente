package com.oficial.gemini.core.idioma

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * El idioma de la app. El español es la clave: cada texto se escribe en español dentro de [tr] y su inglés está en [INGLES].
 * Los avisos que nacen en un equipo y se ven en el otro viajan en español, y cada uno los enseña en el suyo con [traducir].
 *
 * [actual] es estado de Compose: lo que se dibujó con [tr] o [traducir] se vuelve a dibujar solo al cambiarlo. Por eso su resultado
 * no debe guardarse en una constante, un enum ni un remember: se quedaría en el idioma de ese momento.
 */
object Idioma {
    const val ES = "es"
    const val EN = "en"

    /** Empieza en español para los procesos sin app (el ayudante y las pruebas); cada app pone el suyo al arrancar. */
    var actual by mutableStateOf(ES)
        private set
    val ingles get() = actual == EN
    /** Para la voz y el dictado, que piden también la región. */
    val etiqueta get() = etiqueta(actual)
    fun etiqueta(idioma: String) = if (idioma == EN) "en-US" else "es-MX"
    val locale: Locale get() = Locale.forLanguageTag(etiqueta)

    fun valido(valor: String?) = valor == ES || valor == EN
    /** Sin nada elegido manda el idioma del sistema; quien no lo tenga en español empieza en inglés. */
    fun poner(elegido: String?) { actual = elegido?.takeIf(::valido) ?: if (Locale.getDefault().language == ES) ES else EN }
}

/** [es] en el idioma elegido, con {0}, {1}… sustituidos por [datos]. [es] va escrito tal cual: DiccionarioTest comprueba que tenga su inglés. */
fun tr(es: String, vararg datos: Any?): String = rellenar(if (Idioma.ingles) INGLES[es] ?: es else es, datos)

private val HUECO = Regex("\\{(\\d)\\}")
private fun rellenar(texto: String, datos: Array<out Any?>) =
    if (datos.isEmpty()) texto else HUECO.replace(texto) { m -> datos.getOrNull(m.groupValues[1].toInt())?.toString() ?: m.value }

/** Las frases con huecos, para reconocerlas ya rellenas. Las que tienen más texto propio van primero: son las que menos se confunden. */
private val PLANTILLAS by lazy {
    // Sin texto propio a los dos lados valdría para casi cualquier frase.
    INGLES.keys.filter { HUECO.containsMatchIn(it) && HUECO.replace(it, "").count(Char::isLetter) >= 5 }.sortedByDescending { HUECO.replace(it, "").length }.map { es ->
        Triple(es, HUECO.findAll(es).map { it.groupValues[1].toInt() }.toList(), Regex(HUECO.split(es).joinToString("([\\s\\S]+?)") { Regex.escape(it) }))
    }
}

/** Un aviso de la propia app que ya viene escrito en español, quizá del otro equipo. Lo que no conoce lo deja igual. Nunca para textos del usuario ni del modelo. */
fun traducir(aviso: String): String {
    if (!Idioma.ingles || aviso.isEmpty()) return aviso
    INGLES[aviso]?.let { return it }
    for ((es, orden, forma) in PLANTILLAS) {
        val m = forma.matchEntire(aviso) ?: continue
        val datos = arrayOfNulls<Any>(orden.max() + 1)
        orden.forEachIndexed { i, hueco -> datos[hueco] = m.groupValues[i + 1] }
        return rellenar(INGLES.getValue(es), datos)
    }
    return aviso
}

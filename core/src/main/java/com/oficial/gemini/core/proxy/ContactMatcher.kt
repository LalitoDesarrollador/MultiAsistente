package com.oficial.gemini.core.proxy

import java.text.Normalizer
import java.util.Locale

/** Elige a quién llamar o escribir. Por palabras completas: «Ana» no es «Susana», y si hay varias Anas se pregunta. */
object ContactMatcher {
    data class Contacto(val nombre: String, val numero: String)

    /** El contacto, o null si no hay ninguno. Con varios igual de buenos lanza [IllegalStateException] con sus nombres. */
    fun elegir(pedido: String, contactos: Sequence<Contacto>): Contacto? {
        val buscado = palabras(pedido)
        if (buscado.isEmpty()) return null
        // «Mi mamá» es «Mamá», salvo que haya un contacto que se llame justo «Mi mamá».
        val esencial = buscado.dropWhile { it in RELLENO }.ifEmpty { buscado }
        var mejor = Int.MAX_VALUE; val iguales = LinkedHashMap<String, Contacto>()
        for (c in contactos) {
            if (c.numero.isBlank()) continue
            val nombre = palabras(c.nombre)
            val puntos = when {
                nombre == buscado -> 0
                nombre == esencial -> 1
                esencial.size < buscado.size && nombre.take(buscado.size) == buscado -> 2 // «Mi mamá Telcel» antes que «Mamá de Luis»
                nombre.containsAll(esencial) -> 3
                else -> continue
            }
            if (puntos < mejor) { mejor = puntos; iguales.clear() }
            if (puntos == mejor) iguales.putIfAbsent(nombre.joinToString(" "), c) // un contacto con dos números cuenta una vez
        }
        if (iguales.size > 1) throw IllegalStateException("Hay varios contactos con ese nombre: " +
            iguales.values.take(3).joinToString(", ") { it.nombre } + (if (iguales.size > 3) " y más" else "") + ". Di el nombre completo.")
        return iguales.values.firstOrNull()
    }

    /** El número que se dictó («al 55 1234 5678»), o null si es un nombre. Un nombre nunca es un número, aunque el teclado tenga letras. */
    fun directo(pedido: String): Contacto? {
        val numero = pedido.trim().replace(ANTES_DEL_NUMERO, "")
        if (numero.any(Char::isLetter) || numero.count { it in '0'..'9' } < 3) return null
        val mas = if ('+' in numero.takeWhile { it !in '0'..'9' }) "+" else "" // también «(+52) 55…»
        return Contacto(numero, mas + numero.filter { it in '0'..'9' || it == '*' || it == '#' })
    }

    private val RELLENO = setOf("a", "al", "el", "la", "los", "las", "mi", "mis", "tu", "tus", "su", "sus", "my", "the")
    private val ANTES_DEL_NUMERO = "^(?:(?:al?|el|n[uú]mero|tel[eé]fono|the|phone|number)\\s+)+".toRegex(RegexOption.IGNORE_CASE)

    private fun palabras(texto: String) = Normalizer.normalize(texto, Normalizer.Form.NFD).replace("\\p{Mn}+".toRegex(), "")
        .lowercase(Locale.ROOT).split("[^\\p{L}\\p{N}]+".toRegex()).filter(String::isNotEmpty)
}

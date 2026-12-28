package com.oficial.gemini.core.idioma

import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiccionarioTest {
    private val hueco = Regex("\\{\\d\\}")

    @After fun volver() = Idioma.poner(Idioma.ES)

    /** Un texto nuevo sin su inglés no falla al compilar: se vería en español. */
    @Test fun todoLoQueSeTraduceTieneSuIngles() {
        val texto = Regex("\\btr\\(\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
        val claves = listOf("core", "mobile", "wear").flatMap { modulo -> File("../$modulo/src/main/java").walk().filter { it.extension == "kt" }.toList() }
            .flatMap { archivo -> texto.findAll(archivo.readText()).map { leer(it.groupValues[1]) }.toList() }.toSet()
        assertTrue("solo encontró ${claves.size}", claves.size > 200)
        assertEquals(emptyList<String>(), claves.filter { it !in INGLES })
    }

    @Test fun losHuecosSonLosMismos() = assertEquals(emptyList<String>(),
        INGLES.filter { (es, en) -> hueco.findAll(es).map { it.value }.toSet() != hueco.findAll(en).map { it.value }.toSet() }.keys.toList())

    /** Un aviso relleno no debe caer en la plantilla de otro más corto. */
    @Test fun cadaPlantillaSeReconoceASiMisma() {
        Idioma.poner(Idioma.EN)
        val fallos = INGLES.filterKeys { es -> hueco.containsMatchIn(es) && hueco.replace(es, "").count(Char::isLetter) >= 5 }.filter { (es, en) ->
            val dato = { m: MatchResult -> "X${m.value[1]}" }
            traducir(hueco.replace(es, dato)) != hueco.replace(en, dato)
        }
        assertEquals(emptyList<String>(), fallos.keys.toList())
    }

    @Test fun losAvisosDelTelefonoYLosQueNoConoce() {
        Idioma.poner(Idioma.EN)
        assertEquals("Unlock the phone", traducir("Desbloquea el teléfono"))
        assertEquals("mi nota de compras", traducir("mi nota de compras"))
        assertEquals("", traducir(""))
        // Un dato puede traer signos especiales de las expresiones regulares y de los propios huecos.
        assertEquals(tr("Se abrió {0}.", "A\$1 {0} (x)"), traducir("Se abrió A\$1 {0} (x)."))
        Idioma.poner(Idioma.ES)
        assertEquals("Desbloquea el teléfono", traducir("Desbloquea el teléfono"))
        assertEquals("Volumen 3 de 15", tr("Volumen {0} de {1}", 3, 15))
    }

    @Test fun sinElegirSigueAlSistema() {
        val antes = java.util.Locale.getDefault()
        try {
            for ((sistema, idioma) in mapOf("es-MX" to Idioma.ES, "es-ES" to Idioma.ES, "en-GB" to Idioma.EN, "fr-FR" to Idioma.EN)) {
                java.util.Locale.setDefault(java.util.Locale.forLanguageTag(sistema))
                Idioma.poner(null); assertEquals(sistema, idioma, Idioma.actual)
                Idioma.poner("xx"); assertEquals(sistema, idioma, Idioma.actual)
            }
            Idioma.poner(Idioma.ES); assertEquals(Idioma.ES, Idioma.actual)
        } finally { java.util.Locale.setDefault(antes) }
    }

    private fun leer(literal: String) = Regex("\\\\(u([0-9a-fA-F]{4})|.)").replace(literal) { m ->
        when (val c = m.groupValues[1]) { "n" -> "\n"; "t" -> "\t"; else -> if (c.length > 1) m.groupValues[2].toInt(16).toChar().toString() else c }
    }
}

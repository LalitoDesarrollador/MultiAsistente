package com.oficial.gemini.core.proxy

import com.oficial.gemini.core.proxy.ContactMatcher.Contacto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactMatcherTest {
    private fun elegir(pedido: String, vararg nombres: String) =
        ContactMatcher.elegir(pedido, nombres.asSequence().mapIndexed { i, n -> Contacto(n, "555000$i") })?.nombre

    @Test fun noConfundeUnTrozoDePalabraConElNombre() {
        assertNull(elegir("Ana", "Susana Pérez", "Mariana"))
        assertEquals("Ana Ruiz", elegir("Ana", "Susana Pérez", "Ana Ruiz", "Mariana"))
    }

    @Test fun elNombreExactoGana() = assertEquals("Ana", elegir("ana", "Ana Ruiz", "Ana", "Ana López"))

    @Test fun ignoraAcentosYMayusculas() = assertEquals("Mamá", elegir("MAMA", "Mamá", "Papá"))

    @Test fun siHayVariosLosNombra() {
        val e = assertThrows(IllegalStateException::class.java) { elegir("Ana", "Ana Ruiz", "Ana López") }
        assertTrue(e.message!!, "Ana Ruiz" in e.message!! && "Ana López" in e.message!!)
    }

    @Test fun unContactoConDosNumerosNoEsAmbiguo() = assertEquals("Ana Ruiz", elegir("ana ruiz", "Ana Ruiz", "Ana Ruiz"))

    @Test fun entiendeMiMamaYLaAbuela() {
        assertEquals("Mamá", elegir("mi mamá", "Mamá", "Mamá de mi amigo Luis", "Susana"))
        assertEquals("Mi mamá", elegir("mi mamá", "Mamá", "Mi mamá"))
        assertEquals("Abuela Rosa", elegir("la abuela", "Abuela Rosa", "Ana"))
        assertEquals("Doctor García", elegir("al doctor García", "Doctor García", "García"))
        assertEquals("Mi mamá Telcel", elegir("mi mamá", "Mi mamá Telcel", "Mamá de Luis"))
        assertThrows(IllegalStateException::class.java) { elegir("mi mamá", "Mamá Telcel", "Mamá de mi amigo Luis") }
        assertThrows(IllegalStateException::class.java) { elegir("mi hijo", "Hijo Juan", "Hijo Pedro") }
        assertEquals("un nombre que parece artículo", "Su Chen", elegir("Su", "Su Chen", "Ana"))
    }

    @Test fun unNombreNuncaSeConvierteEnNumero() {
        for (nombre in listOf("Ricardo", "Susana", "Ana Ruiz", "doctor García", "mi mamá", "Juan 2", "Taxi 5512345678", "", "5")) assertNull(nombre, ContactMatcher.directo(nombre))
        for ((dicho, numero) in listOf("55 1234 5678" to "5512345678", "al 55 1234 5678" to "5512345678", "+52 (55) 1234-5678" to "+525512345678",
            "al 911" to "911", "el número 5512345678" to "5512345678", "al teléfono 5512345678" to "5512345678",
            "(+52) 55 1234 5678" to "+525512345678", "al *264" to "*264", "*133#" to "*133#"))
            assertEquals(dicho, numero, ContactMatcher.directo(dicho)?.numero)
    }

    @Test fun sinNombreNoEligeANadie() { assertNull(elegir("", "Ana")); assertNull(elegir("…", "Ana")) }

    @Test fun entiendeElPosesivoEnIngles() {
        assertEquals("Mom", elegir("my mom", "Mom", "Mom Luis")); assertEquals("My mom", elegir("my mom", "Mom", "My mom"))
        assertEquals("5551234567", ContactMatcher.directo("the number 555 123 4567")?.numero)
    }
}

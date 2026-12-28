package com.oficial.gemini.presentation

import com.oficial.gemini.core.dibujo.Modo
import com.oficial.gemini.core.idioma.Idioma
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaraLlamadaTest {
    private fun cara(fase: FaseLlamada, texto: String = "", microfono: Boolean = true, responde: Boolean = false, sinRed: Boolean = false, segundos: Int? = null, tarda: Boolean = false) =
        caraDe(EstadoLlamada(fase, texto, microfono, responde, "Bluetooth", sinRed), "Gemini", segundos = segundos, tarda = tarda)

    @After fun volver() = Idioma.poner(Idioma.ES)

    private val fallos = listOf("El teléfono sigue bloqueado", "No se abrió la llamada de Gemini", "Falta instalar Duet en el teléfono", "Hay otra llamada en el teléfono",
        "Duet sigue abierto: ciérralo en el teléfono", "No pude colgar: hazlo en el teléfono", "Android no permitió desviar el audio", "No pude abrir Gemini",
        "Android no permitió usar el micrófono del reloj", "No confirmé el cuelgue: revisa el teléfono", "Se perdió la conexión: el teléfono cuelga solo",
        "No alcanzo el teléfono: acércalo al reloj", "No pude conectar con el teléfono", "El teléfono no está conectado al reloj", "El teléfono no respondió",
        "Actualiza la app del teléfono", "El micrófono del reloj no responde", "Falta activar el puente en el teléfono",
        "El teléfono no tiene Wi-Fi: conéctalo para activar el puente", "No pude activar el puente: ábrelo en la app del teléfono")

    @Test fun cadaMomentoDeLaLlamadaTieneSuForma() {
        assertEquals(Cara(Modo.REPOSO, "Toca para llamar"), cara(FaseLlamada.REPOSO))
        assertEquals(Cara(Modo.CONECTANDO, "Llamando a Gemini", "Buscando el teléfono", true), cara(FaseLlamada.ABRIENDO, "Buscando el teléfono…"))
        assertEquals(Cara(Modo.CONECTANDO, "Llamando a Gemini", "Un momento", true), cara(FaseLlamada.ABRIENDO, "Llamando a Gemini…"))
        assertEquals("Tarda más de lo normal", cara(FaseLlamada.ABRIENDO, "Llamando a Gemini…", tarda = true).apoyo)
        assertEquals(Cara(Modo.ESCUCHA, "Te escucho", "Toca para pausar", true), cara(FaseLlamada.LISTA))
        assertEquals(Cara(Modo.RESPONDE, "Gemini responde", "Toca para interrumpir", true), cara(FaseLlamada.LISTA, responde = true))
        assertEquals(Cara(Modo.PAUSA, "Micrófono en pausa", "Toca para hablar", true), cara(FaseLlamada.LISTA, microfono = false))
        assertEquals(Cara(Modo.RECONECTANDO, "Recuperando la conexión", "La llamada sigue", true), cara(FaseLlamada.LISTA, sinRed = true))
        assertEquals(Cara(Modo.REPOSO, "Llamada terminada", "Toca para llamar otra vez"), cara(FaseLlamada.TERMINADA, "Llamada terminada"))
    }

    @Test fun mientrasCuelgaNoSePuedeColgarOtraVez() {
        assertEquals(Cara(Modo.ESPERA, "Colgando", "Un momento"), cara(FaseLlamada.COLGANDO, "Colgando…"))
        assertEquals("sin red también dice que está colgando", "Colgando", cara(FaseLlamada.COLGANDO, "Colgando…", sinRed = true).titulo)
    }

    @Test fun elTelefonoBloqueadoSeExplica() {
        assertEquals(Cara(Modo.ESPERA, "Desbloquea el teléfono", "Espero 24 segundos", true), cara(FaseLlamada.ABRIENDO, DESBLOQUEA, segundos = 24))
        assertEquals("Espero 1 segundo", cara(FaseLlamada.ABRIENDO, DESBLOQUEA, segundos = 1).apoyo)
        assertEquals("Un momento", cara(FaseLlamada.ABRIENDO, DESBLOQUEA, segundos = 0).apoyo)
        assertEquals(Cara(Modo.ERROR, "El teléfono sigue bloqueado", "Desbloquéalo y toca otra vez"), cara(FaseLlamada.FALLO, "El teléfono sigue bloqueado"))
    }

    @Test fun activarElPuenteNoPareceUnaLlamadaQueTarda() {
        assertEquals(Cara(Modo.CONECTANDO, "Activando el puente", "Unos segundos", true), cara(FaseLlamada.ABRIENDO, ACTIVANDO))
        assertEquals("Puede tardar medio minuto", caraDe(EstadoLlamada(FaseLlamada.ABRIENDO, ACTIVANDO), "Duet", tarda = true).apoyo)
        assertEquals("Actívalo en la app del teléfono", cara(FaseLlamada.FALLO, "Falta activar el puente en el teléfono").apoyo)
    }

    @Test fun ningunFalloPierdeSuTexto() {
        for (texto in fallos) {
            val c = cara(FaseLlamada.FALLO, texto)
            assertEquals(Modo.ERROR, c.modo); assertFalse(c.colgar); assertTrue(texto, c.apoyo.isNotEmpty())
            for (parte in texto.split(": ")) assertTrue("$texto -> $c", parte.lowercase() in "${c.titulo}|${c.apoyo}".lowercase())
        }
        assertEquals("Acércalo al reloj y toca", cara(FaseLlamada.FALLO, "No alcanzo el teléfono: acércalo al reloj").apoyo)
        assertEquals("El teléfono cuelga solo", cara(FaseLlamada.TERMINADA, "Sin conexión: el teléfono cuelga solo").apoyo)
    }

    @Test fun sinPermisoSeDiceAntesQueNada() =
        assertEquals("Falta el permiso de micrófono", caraDe(EstadoLlamada(), "Duet", denegado = true).titulo)

    /** Se decide en español y se traduce al final: ningún momento ni fallo debe quedarse a medias. */
    @Test fun enInglesNoQuedaNadaEnEspanol() {
        fun todas() = listOf(caraDe(EstadoLlamada(), "Duet", denegado = true), cara(FaseLlamada.REPOSO), cara(FaseLlamada.LISTA), cara(FaseLlamada.LISTA, responde = true),
            cara(FaseLlamada.LISTA, microfono = false), cara(FaseLlamada.LISTA, sinRed = true), cara(FaseLlamada.COLGANDO, "Colgando…"), cara(FaseLlamada.COLGANDO)) +
            listOf(DESBLOQUEA, ACTIVANDO, "Buscando el teléfono…", "Llamando a Gemini…", "").flatMap { t -> listOf(false, true).flatMap { tarda -> listOf(null, 0, 1, 24).map { cara(FaseLlamada.ABRIENDO, t, tarda = tarda, segundos = it) } } } +
            (fallos + "Llamada terminada" + "Sin conexión: el teléfono cuelga solo" + "Se cortó el audio del teléfono: vuelve a llamar").flatMap { listOf(cara(FaseLlamada.FALLO, it), cara(FaseLlamada.TERMINADA, it)) }
        val es = todas(); Idioma.poner(Idioma.EN); val en = todas()
        es.zip(en).forEach { (a, b) ->
            assertEquals(a.modo, b.modo); assertEquals(a.colgar, b.colgar)
            assertTrue("$a", a.titulo != b.titulo); assertTrue("$a", a.apoyo.isEmpty() || a.apoyo != b.apoyo)
        }
    }
}

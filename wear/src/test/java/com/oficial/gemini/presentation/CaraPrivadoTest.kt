package com.oficial.gemini.presentation

import com.oficial.gemini.agent.ReplyOrigin
import com.oficial.gemini.agent.RequestSource
import com.oficial.gemini.core.dibujo.Modo
import com.oficial.gemini.core.idioma.Idioma
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaraPrivadoTest {
    private val respuesta = ChatMessage("Listo, diez minutos.", false, "local", RequestSource.WATCH, origin = ReplyOrigin("set_timer"))
    private val pregunta = ChatMessage("¿Qué se cena en Nochebuena?", true)
    private val base = Momento(modelo = "Gemini 3.5 Flash-Lite")

    @After fun volver() = Idioma.poner(Idioma.ES)

    @Test fun enReposoInvitaAHablarYDejaEntrarEnAjustes() =
        assertEquals(CaraPrivado(Modo.REPOSO, "Toca para hablar", "Gemini 3.5 Flash-Lite", ajustes = true), caraPrivado(base))

    @Test fun noDiceQueEscuchaHastaQueElMicrofonoEstaListo() {
        assertEquals(Modo.CONECTANDO, caraPrivado(base.copy(escuchando = true, aviso = "Activando…")).modo)
        val lista = caraPrivado(base.copy(escuchando = true, aviso = "Escuchando"))
        assertEquals(Modo.ESCUCHA, lista.modo); assertEquals("¿Qué necesitas?", lista.titulo); assertEquals("Escuchando", lista.apoyo)
        assertEquals(Modo.PIENSA, caraPrivado(base.copy(escuchando = true, aviso = "Transcribiendo…")).modo)
    }

    @Test fun delDictadoLargoSeVeElFinal() {
        val c = caraPrivado(base.copy(ultimo = respuesta, escuchando = true, parcial = "a".repeat(100) + " final"))
        assertNull("lo que se dicta tapa la respuesta anterior", c.respuesta)
        assertTrue(c.titulo.startsWith("…") && c.titulo.endsWith(" final"))
    }

    @Test fun mientrasPiensaSeVeLaPreguntaYLuegoLoQueVaLlegando() {
        assertEquals(CaraPrivado(Modo.PIENSA, "¿Qué se cena en Nochebuena?", "Pensando"), caraPrivado(base.copy(ultimo = pregunta, pensando = true)))
        assertEquals("con audio, la última es la respuesta anterior", "Un momento", caraPrivado(base.copy(ultimo = respuesta, pensando = true)).titulo)
        val llegando = caraPrivado(base.copy(ultimo = pregunta, pensando = true, previa = "La Nochebuena se", activo = "Gemini 3.1 Flash-Lite"))
        assertEquals("La Nochebuena se", llegando.respuesta); assertEquals("Gemini 3.1 Flash-Lite", llegando.autor)
    }

    @Test fun laRespuestaVaFirmadaYCompleta() {
        val c = caraPrivado(base.copy(ultimo = respuesta.copy(text = "x".repeat(900))))
        assertEquals("Temporizador en el reloj", c.autor); assertEquals(900, c.respuesta!!.length); assertEquals(Modo.REPOSO, c.modo)
        assertEquals(Modo.RESPONDE, caraPrivado(base.copy(ultimo = respuesta, hablando = true)).modo)
        val oyendo = caraPrivado(base.copy(ultimo = respuesta, escuchando = true))
        assertEquals("Escuchando", oyendo.autor); assertEquals(respuesta.text, oyendo.respuesta)
    }

    @Test fun losErroresSeLeenEnteros() {
        assertEquals(CaraPrivado(Modo.ERROR, "Sin internet en el reloj", "Toca para intentar otra vez", ajustes = true), caraPrivado(base.copy(error = "Sin internet en el reloj")))
        val largo = "Se necesita permiso de micrófono para escuchar tu instrucción."
        assertEquals(largo, caraPrivado(base.copy(ultimo = respuesta, error = largo)).respuesta)
        for (error in listOf(largo, "Sin internet en el reloj")) caraPrivado(base.copy(ultimo = respuesta, error = error, musica = true)).let {
            assertTrue("los botones de música siguen con un error", it.musica); assertEquals(error, it.respuesta); assertEquals(Modo.ERROR, it.modo)
        }
        assertEquals("al volver a escuchar, el error se quita", Modo.ESCUCHA, caraPrivado(base.copy(error = largo, escuchando = true)).modo)
    }

    @Test fun enInglesTraduceLoSuyoYNoLoDelUsuario() {
        Idioma.poner(Idioma.EN)
        assertEquals(CaraPrivado(Modo.REPOSO, "Tap to talk", "Gemini 3.5 Flash-Lite", ajustes = true), caraPrivado(base))
        val oyendo = caraPrivado(base.copy(escuchando = true, aviso = "Conectando…"))
        assertEquals(Modo.CONECTANDO, oyendo.modo); assertEquals("What do you need?", oyendo.titulo); assertEquals("Connecting", oyendo.apoyo)
        assertEquals(Modo.ESCUCHA, caraPrivado(base.copy(escuchando = true, aviso = "Escuchando")).modo)
        assertEquals("lo que dijo el usuario no se toca", "Ajustes", caraPrivado(base.copy(ultimo = ChatMessage("Ajustes", true), pensando = true)).titulo)
        assertEquals("🎤 Transcribing…", caraPrivado(base.copy(ultimo = ChatMessage("🎤 Transcribiendo…", true), pensando = true)).titulo)
        assertEquals("Timer on the watch", caraPrivado(base.copy(ultimo = respuesta)).autor)
        val error = caraPrivado(base.copy(error = "Se necesita permiso de micrófono para escuchar tu instrucción."))
        assertEquals("No answer", error.autor); assertEquals("Microphone permission is needed to hear you.", error.respuesta)
    }
}

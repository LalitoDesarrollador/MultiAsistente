package com.oficial.gemini.presentation

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceMessageTest {
    private val antes = ChatMessage("hola", isUser = true)
    private val pendiente = ChatMessage("Transcribiendo…", isUser = true)
    private val chat = listOf(antes, pendiente)

    @Test fun ponerElTextoNoTocaLosDemas() = assertEquals(listOf("hola", "qué hora es"), settleVoice(chat, pendiente.id, "qué hora es").map { it.text })
    @Test fun sinTextoSeQuita() = assertEquals(listOf(antes), settleVoice(chat, pendiente.id, null))
    @Test fun siYaNoEstaNoPasaNada() = assertEquals(listOf(antes), settleVoice(listOf(antes), pendiente.id, "tarde"))
}

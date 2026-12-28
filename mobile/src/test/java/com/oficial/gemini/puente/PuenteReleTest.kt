package com.oficial.gemini.puente

import org.junit.Assert.*
import org.junit.Test
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread
import kotlin.random.Random

class PuenteReleTest {
    private val local = InetAddress.getByName("127.0.0.1")

    /** Los dos extremos del canal del reloj, hechos con un par de sockets. */
    private fun canal() = ServerSocket(0, 1, local).use { val reloj = Socket(local, it.localPort); reloj to it.accept() }

    private fun conRele(prueba: (reloj: Socket, ayudante: Socket) -> Unit) = ServerSocket(0, 1, local).use { servidor ->
        val (reloj, app) = canal()
        val unir = thread { PuenteRele.unir(app.getInputStream(), app.getOutputStream(), app, servidor.localPort) }
        servidor.accept().use { ayudante -> reloj.soTimeout = 2_000; ayudante.soTimeout = 2_000; prueba(reloj, ayudante) }
        reloj.close(); unir.join(1_000); assertFalse(unir.isAlive)
    }

    @Test fun pasaTodoEnLosDosSentidosSinTocarlo() = conRele { reloj, ayudante ->
        val ida = Random.nextBytes(200_000); val vuelta = Random.nextBytes(300_000)
        thread { reloj.getOutputStream().write(ida) }; thread { ayudante.getOutputStream().write(vuelta) }
        val leida = thread { assertArrayEquals(ida, ayudante.getInputStream().readNBytes(ida.size)) }
        assertArrayEquals(vuelta, reloj.getInputStream().readNBytes(vuelta.size)); leida.join(2_000); assertFalse(leida.isAlive)
    }

    @Test fun siCaeElAyudanteElRelojSeEnteraEnseguida() = conRele { reloj, ayudante ->
        ayudante.close(); assertEquals(-1, reloj.getInputStream().read())
    }

    @Test fun siCaeElRelojElAyudanteSeEnteraEnseguida() = conRele { reloj, ayudante ->
        reloj.close(); assertEquals(-1, ayudante.getInputStream().read())
    }

    @Test fun sinAyudanteFallaYCierraElCanal() {
        val libre = ServerSocket(0, 1, local).use { it.localPort }
        var cerrado = false
        assertThrows(IOException::class.java) { PuenteRele.unir("".byteInputStream(), java.io.ByteArrayOutputStream(), Closeable { cerrado = true }, libre) }
        assertTrue(cerrado)
    }
}

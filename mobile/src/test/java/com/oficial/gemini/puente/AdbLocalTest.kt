package com.oficial.gemini.puente

import java.io.DataInputStream
import java.io.OutputStream
import java.math.BigInteger
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPrivateCrtKey
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager
import kotlin.concurrent.thread
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Contra un adbd de mentira que habla el protocolo de verdad: saludo, TLS 1.3 con clave conocida y una orden. */
class AdbLocalTest {
    private val clave = par(); private val otra = par()

    @Test fun elCertificadoLlevaLaClaveVinculada() {
        val c = AdbLocal.certificado(clave.private as RSAPrivateCrtKey)
        c.verify(clave.public); c.checkValidity()
        assertArrayEquals(clave.public.encoded, c.publicKey.encoded)
    }

    @Test fun laClavePublicaTieneLaFormaDeAndroid() {
        val privada = clave.private as RSAPrivateCrtKey; val b = ByteBuffer.wrap(AdbLocal.publica(privada)).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(524, b.capacity()); assertEquals(64, b.int); val inverso = b.int
        fun numero() = BigInteger(1, ByteArray(256).also(b::get).reversedArray())
        assertEquals(privada.modulus, numero()); assertEquals(BigInteger.TWO.pow(4096).mod(privada.modulus), numero()); assertEquals(65537, b.int)
        assertEquals("n · inverso = -1 en 32 bits", -1, privada.modulus.toInt() * inverso)
    }

    @Test fun ejecutaUnaOrdenYDevuelveLoQueEscribe() {
        val recibida = CompletableFuture<String>()
        val puerto = adbd(clave) { entrada, salida ->
            val (orden, suyo, _, datos) = leer(entrada); assertEquals(OPEN, orden); recibida.complete(String(datos))
            escribir(salida, OKAY, 7, suyo)
            for (trozo in listOf("lis", "to\n")) { escribir(salida, WRTE, 7, suyo, trozo.toByteArray()); assertEquals(OKAY, leer(entrada).orden) }
            escribir(salida, CLSE, 7, suyo); leer(entrada)
        }
        AdbLocal.conectar(puerto, clave.private.encoded).use { assertEquals("listo\n", it.ejecutar("echo listo")) }
        assertEquals("exec:echo listo\u0000", recibida.get(5, TimeUnit.SECONDS))
    }

    @Test fun unaClaveSinVincularSeDistingueDeOtrosFallos() {
        val puerto = adbd(otra) { _, _ -> }
        assertThrows(ClaveRechazada::class.java) { AdbLocal.conectar(puerto, clave.private.encoded) }
    }

    private data class Leido(val orden: Int, val a: Int, val b: Int, val datos: ByteArray)
    private fun leer(e: DataInputStream): Leido {
        val b = ByteBuffer.wrap(ByteArray(24).also(e::readFully)).order(ByteOrder.LITTLE_ENDIAN)
        return Leido(b.int, b.int, b.int, ByteArray(b.int).also(e::readFully))
    }
    private fun escribir(s: OutputStream, orden: Int, a: Int, b: Int, datos: ByteArray = ByteArray(0)) {
        s.write(ByteBuffer.allocate(24 + datos.size).order(ByteOrder.LITTLE_ENDIAN).putInt(orden).putInt(a).putInt(b).putInt(datos.size).putInt(0).putInt(orden.inv()).put(datos).array()); s.flush()
    }

    private fun adbd(conocida: KeyPair, despues: (DataInputStream, OutputStream) -> Unit): Int {
        val servidor = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            runCatching {
                servidor.use { it.accept() }.use { s: Socket ->
                    assertEquals(CNXN, leer(DataInputStream(s.getInputStream())).orden)
                    escribir(s.getOutputStream(), STLS, 0x01000000, 0)
                    assertEquals(STLS, leer(DataInputStream(s.getInputStream())).orden)
                    val propia = par(); val almacen = KeyStore.getInstance("PKCS12").apply { load(null); setKeyEntry("s", propia.private, CharArray(0), arrayOf(AdbLocal.certificado(propia.private as RSAPrivateCrtKey))) }
                    val claves = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(almacen, CharArray(0)) }.keyManagers
                    val quien = object : X509TrustManager {
                        override fun checkClientTrusted(c: Array<out X509Certificate>, t: String?) { if (!c[0].publicKey.encoded.contentEquals(conocida.public.encoded)) throw CertificateException("clave desconocida") }
                        override fun checkServerTrusted(c: Array<out X509Certificate>?, t: String?) {}
                        override fun getAcceptedIssuers() = arrayOf<X509Certificate>()
                    }
                    val tls = SSLContext.getInstance("TLSv1.3").apply { init(claves, arrayOf(quien), null) }.socketFactory.createSocket(s, null, s.port, true) as SSLSocket
                    tls.useClientMode = false; tls.needClientAuth = true; tls.startHandshake()
                    escribir(tls.outputStream, CNXN, 0x01000001, 4096, "device::\u0000".toByteArray())
                    despues(DataInputStream(tls.inputStream), tls.outputStream)
                }
            }
        }
        return servidor.localPort
    }

    private companion object {
        const val CNXN = 0x4e584e43; const val STLS = 0x534c5453; const val OPEN = 0x4e45504f; const val OKAY = 0x59414b4f; const val CLSE = 0x45534c43; const val WRTE = 0x45545257
        fun par(): KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    }
}

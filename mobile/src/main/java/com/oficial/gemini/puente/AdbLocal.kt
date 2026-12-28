package com.oficial.gemini.puente

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.Principal
import java.security.PrivateKey
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPrivateCrtKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.RSAPublicKeySpec
import java.util.Base64
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager

/** El teléfono no reconoce la clave: hay que volver a vincular la app. */
internal class ClaveRechazada(causa: Throwable) : IOException("El teléfono no reconoce la clave", causa)

/**
 * La parte mínima de ADB para dar órdenes a este mismo teléfono por su depuración inalámbrica, como hace la laptop por USB:
 * saludar, pasar a TLS 1.3 con una clave que el dueño ya aceptó y ejecutar una orden. [presentar] es lo que hace que Android se la enseñe.
 */
internal class AdbLocal private constructor(private val socket: Socket, private val entrada: DataInputStream, private val salida: OutputStream) : Closeable {
    private class Mensaje(val orden: Int, val a: Int, val b: Int, val datos: ByteArray)
    private var canales = 0

    /** Ejecuta la orden, sin terminal, y devuelve lo que escribió. */
    fun ejecutar(orden: String): String {
        val mio = ++canales; var suyo = 0; val texto = ByteArrayOutputStream()
        enviar(salida, OPEN, mio, 0, "exec:$orden\u0000".toByteArray())
        while (true) {
            val m = recibir(entrada)
            if (m.b != mio) continue // de una orden anterior
            when (m.orden) {
                OKAY -> suyo = m.a
                WRTE -> { suyo = m.a; texto.write(m.datos); enviar(salida, OKAY, mio, suyo) }
                CLSE -> { if (suyo == 0) throw IOException("ADB no aceptó la orden"); enviar(salida, CLSE, mio, suyo); return texto.toString("UTF-8") }
            }
        }
    }

    override fun close() = socket.close()

    companion object {
        private const val AUTH = 0x48545541; private const val CNXN = 0x4e584e43; private const val STLS = 0x534c5453; private const val OPEN = 0x4e45504f
        private const val OKAY = 0x59414b4f; private const val CLSE = 0x45534c43; private const val WRTE = 0x45545257
        private const val VERSION = 0x01000001; private const val VERSION_TLS = 0x01000000; private const val MAXIMO = 256 * 1024; private const val LARGO = 256 // RSA de 2048 bits, la única que admite ADB

        /** [clave]: la privada en PKCS#8, la misma que se vinculó. */
        fun conectar(puerto: Int, clave: ByteArray, plazoMs: Int = 10_000): AdbLocal {
            val abierto = Socket()
            try {
                abierto.connect(InetSocketAddress("127.0.0.1", puerto), 2_000)
                abierto.soTimeout = plazoMs; abierto.tcpNoDelay = true
                enviar(abierto.getOutputStream(), CNXN, VERSION, MAXIMO, "host::\u0000".toByteArray())
                if (recibir(DataInputStream(abierto.getInputStream())).orden != STLS) throw IOException("ADB no ofreció una conexión cifrada")
                enviar(abierto.getOutputStream(), STLS, VERSION_TLS, 0)
                val seguro = contexto(clave).socketFactory.createSocket(abierto, "127.0.0.1", puerto, true) as SSLSocket
                seguro.enabledProtocols = arrayOf("TLSv1.3"); seguro.soTimeout = plazoMs
                val entrada = DataInputStream(seguro.inputStream)
                // Con TLS 1.3 el rechazo suele llegar después de que el cliente crea haber terminado el saludo, y puede ser una alerta o solo un corte.
                val saludo = try { seguro.startHandshake(); recibir(entrada) } catch (error: SocketTimeoutException) { throw error } catch (error: IOException) { throw ClaveRechazada(error) }
                if (saludo.orden != CNXN) throw IOException("ADB no aceptó la conexión")
                return AdbLocal(seguro, entrada, seguro.outputStream)
            } catch (error: Throwable) { abierto.close(); throw error }
        }

        /**
         * Enseña a ADB una clave nueva por su puerto sin cifrar (tcpip), y Android pregunta al dueño si la permite. Vuelve cuando acepta;
         * si no contesta en [plazoMs], lanza SocketTimeoutException. Solo se usa al vincular: la clave aceptada vale luego para [conectar].
         */
        fun presentar(puerto: Int, clave: ByteArray, plazoMs: Int) = Socket().use { s ->
            s.connect(InetSocketAddress("127.0.0.1", puerto), 2_000); s.soTimeout = 10_000
            val entrada = DataInputStream(s.getInputStream())
            enviar(s.getOutputStream(), CNXN, VERSION, MAXIMO, "host::\u0000".toByteArray())
            if (recibir(entrada).orden != AUTH) throw IOException("ADB no pidió una clave")
            enviar(s.getOutputStream(), AUTH, 3, 0, (Base64.getEncoder().encodeToString(publica(privada(clave))) + " Gemini@Assistant\u0000").toByteArray())
            s.soTimeout = plazoMs
            while (true) when (recibir(entrada).orden) { CNXN -> break; AUTH -> continue; else -> throw IOException("ADB no aceptó la clave") }
        }

        private fun privada(clave: ByteArray) = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(clave)) as RSAPrivateCrtKey

        /** La clave pública como la guarda Android: tamaño, inverso y R² para sus cuentas, y el exponente; todo con el byte menor primero. */
        internal fun publica(privada: RSAPrivateCrtKey): ByteArray {
            val n = privada.modulus; val palabra = BigInteger.ONE.shiftLeft(32)
            fun alReves(v: BigInteger) = v.toByteArray().reversedArray().copyOf(LARGO)
            return ByteBuffer.allocate(8 + 2 * LARGO + 4).order(ByteOrder.LITTLE_ENDIAN).putInt(LARGO / 4)
                .putInt(palabra.subtract(n.mod(palabra).modInverse(palabra)).toInt()).put(alReves(n))
                .put(alReves(BigInteger.ONE.shiftLeft(LARGO * 16).mod(n))).putInt(privada.publicExponent.toInt()).array()
        }

        private fun enviar(a: OutputStream, orden: Int, uno: Int, dos: Int, datos: ByteArray = ByteArray(0)) {
            val b = ByteBuffer.allocate(24 + datos.size).order(ByteOrder.LITTLE_ENDIAN)
            b.putInt(orden).putInt(uno).putInt(dos).putInt(datos.size).putInt(datos.sumOf { it.toInt() and 0xff }).putInt(orden.inv()).put(datos)
            a.write(b.array()); a.flush()
        }

        private fun recibir(de: DataInputStream): Mensaje {
            val c = ByteArray(24); de.readFully(c)
            val b = ByteBuffer.wrap(c).order(ByteOrder.LITTLE_ENDIAN); val orden = b.int; val uno = b.int; val dos = b.int; val largo = b.int; b.int
            if (b.int != orden.inv() || largo !in 0..1024 * 1024) throw IOException("respuesta que no es de ADB")
            return Mensaje(orden, uno, dos, ByteArray(largo).also(de::readFully))
        }

        private fun contexto(clave: ByteArray): SSLContext {
            val privada = privada(clave)
            val cadena = arrayOf(certificado(privada))
            val quien = object : X509ExtendedKeyManager() {
                // Siempre la misma: el teléfono manda la lista de claves que conoce, pero comprueba él.
                override fun chooseClientAlias(tipos: Array<out String>?, emisores: Array<out Principal>?, socket: Socket?) = "adb"
                override fun chooseEngineClientAlias(tipos: Array<out String>?, emisores: Array<out Principal>?, motor: SSLEngine?) = "adb"
                override fun getClientAliases(tipo: String?, emisores: Array<out Principal>?) = arrayOf("adb")
                override fun getServerAliases(tipo: String?, emisores: Array<out Principal>?): Array<String>? = null
                override fun chooseServerAlias(tipo: String?, emisores: Array<out Principal>?, socket: Socket?): String? = null
                override fun getCertificateChain(alias: String?) = cadena
                override fun getPrivateKey(alias: String?): PrivateKey = privada
            }
            // adbd usa un certificado nuevo cada vez, sin nada que comprobar, y la conexión no sale de este teléfono. Si otra app se hiciera pasar
            // por él solo vería la orden de arrancar el puente: la firma de TLS no le sirve para entrar en el verdadero.
            val cualquiera = @Suppress("CustomX509TrustManager") object : X509TrustManager {
                @Suppress("TrustAllX509TrustManager") override fun checkClientTrusted(c: Array<out X509Certificate>?, t: String?) {}
                @Suppress("TrustAllX509TrustManager") override fun checkServerTrusted(c: Array<out X509Certificate>?, t: String?) {}
                override fun getAcceptedIssuers() = arrayOf<X509Certificate>()
            }
            return SSLContext.getInstance("TLSv1.3").apply { init(arrayOf(quien), arrayOf(cualquiera), null) }
        }

        /** TLS exige un certificado; a ADB solo le importa la clave pública que lleva dentro. Android no trae con qué crearlo. */
        internal fun certificado(privada: RSAPrivateCrtKey): X509Certificate {
            fun der(tipo: Int, vararg partes: ByteArray): ByteArray {
                val largo = partes.sumOf { it.size }
                val cabeza = if (largo < 128) byteArrayOf(largo.toByte()) else BigInteger.valueOf(largo.toLong()).toByteArray().dropWhile { it == 0.toByte() }.toByteArray().let { byteArrayOf((0x80 or it.size).toByte()) + it }
                return partes.fold(byteArrayOf(tipo.toByte()) + cabeza) { a, b -> a + b }
            }
            fun oid(vararg b: Int) = der(0x06, ByteArray(b.size) { b[it].toByte() })
            val publica = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(privada.modulus, privada.publicExponent)).encoded
            val firma = der(0x30, oid(0x2a, 0x86, 0x48, 0x86, 0xf7, 0x0d, 0x01, 0x01, 0x0b), der(0x05)) // sha256WithRSAEncryption
            val nombre = der(0x30, der(0x31, der(0x30, oid(0x55, 0x04, 0x03), der(0x0c, "Gemini Assistant".toByteArray()))))
            val fechas = der(0x30, der(0x17, "200101000000Z".toByteArray()), der(0x17, "491231235959Z".toByteArray()))
            val cuerpo = der(0x30, der(0xa0, der(0x02, byteArrayOf(2))), der(0x02, byteArrayOf(1)), firma, nombre, fechas, nombre, publica)
            val sello = Signature.getInstance("SHA256withRSA").run { initSign(privada); update(cuerpo); sign() }
            val todo = der(0x30, cuerpo, firma, der(0x03, byteArrayOf(0), sello))
            return CertificateFactory.getInstance("X.509").generateCertificate(todo.inputStream()) as X509Certificate
        }
    }
}

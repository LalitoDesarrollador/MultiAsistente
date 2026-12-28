package com.oficial.gemini.puente

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.provider.Settings
import android.util.Base64
import com.oficial.gemini.companion.EstadoTelefono
import com.oficial.gemini.companion.PhoneDiagnosticStore
import com.oficial.gemini.companion.Puente
import com.oficial.gemini.core.security.ApiKeyStore
import java.io.IOException
import java.security.KeyPairGenerator
import java.util.concurrent.CompletableFuture
import kotlin.concurrent.thread

/** Cómo acabó el intento. [reloj] es lo que se enseña en la muñeca («qué pasó: qué hacer»); [pasajero], si tiene sentido repetirlo solo. */
internal enum class Activacion(val reloj: String, val pasajero: Boolean = false) {
    ACTIVO(""),
    /** Funciona, pero en una llamada: no se pudo cambiar por el de esta versión. */
    OCUPADO("", true),
    SIN_VINCULAR("Falta activar el puente en el teléfono"),
    SIN_WIFI("El teléfono no tiene Wi-Fi: conéctalo para activar el puente"),
    /** La app no puede encender la depuración inalámbrica y tampoco la encontró encendida. */
    SIN_PERMISO("Falta activar el puente en el teléfono"),
    /** Está encendida, pero no aparece: la red no es de confianza o la depuración USB está apagada. */
    SIN_PUERTO("Falta activar el puente en el teléfono", true),
    RECHAZADA("Falta activar el puente en el teléfono"),
    FALLO("No pude activar el puente: ábrelo en la app del teléfono", true)
}

/**
 * Arranca el ayudante del puente sin la laptop. Android no deja que una app lo haga por sí misma: solo ADB puede. Por eso la app entra en
 * la depuración inalámbrica de este mismo teléfono con una clave que el dueño vinculó una vez (tools/puente.ps1 -Vincular).
 * La depuración inalámbrica se enciende solo para eso y se vuelve a dejar como estaba.
 */
internal object Activador {
    private const val INALAMBRICA = "adb_wifi_enabled"
    private const val PREFERENCIAS = "puente_adb"
    private const val CADUCIDAD = "adb_allowed_connection_time"
    /** Marca de que la depuración inalámbrica la encendió la app: si muere antes de apagarla, la apaga el siguiente intento. */
    const val ENCENDIDA = "depuracion_encendida"
    /** Lo que se tarda, como mucho, en todo el intento. */
    const val PLAZO_S = 40L

    private val llave = Any()
    private var vuelo: CompletableFuture<Activacion>? = null
    @Volatile private var fallo: Pair<Long, Activacion>? = null

    val enCurso get() = synchronized(llave) { vuelo?.isDone == false }

    private fun almacen(context: Context) = ApiKeyStore(context, PREFERENCIAS)
    fun vinculado(context: Context) = almacen(context).hasKey()
    /** Crea una clave, espera a que el dueño la acepte en el aviso de Android y la guarda cifrada. ADB debe estar escuchando en [puerto]. Bloquea. */
    fun vincular(context: Context, puerto: Int) {
        val clave = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair().private.encoded
        AdbLocal.presentar(puerto, clave, 90_000)
        almacen(context).save(Base64.encodeToString(clave, Base64.NO_WRAP)); fallo = null
    }
    fun desvincular(context: Context) = almacen(context).clear()

    /**
     * Android olvida una clave de ADB a los 7 días de aceptarla, aunque se use a diario por la depuración inalámbrica (medido en Android 17),
     * salvo que el dueño quite ese plazo en las opciones de desarrollador. Si no se puede leer, se supone que caduca.
     */
    fun caduca(context: Context) = try { Settings.Global.getString(context.contentResolver, CADUCIDAD) != "0" } catch (_: SecurityException) { true }

    /** El último fallo si acaba de pasar: el reloj repite su pregunta y no tiene sentido volver a empezar cada vez. */
    fun falloReciente() = fallo?.takeIf { SystemClock.elapsedRealtime() - it.first < 8_000 }?.second

    /** Un solo intento a la vez: quien llega durante uno espera el mismo resultado. [reiniciar] cambia también un ayudante que funciona. */
    fun activar(context: Context, reiniciar: Boolean = false, esperaRed: Long = 10_000): CompletableFuture<Activacion> = synchronized(llave) {
        vuelo?.takeUnless { it.isDone }?.let { return it }
        val app = context.applicationContext; val futuro = CompletableFuture<Activacion>(); vuelo = futuro
        thread(name = "activador") {
            val inicio = SystemClock.elapsedRealtime(); var causa = ""
            val fin = try { intentar(app, reiniciar, esperaRed) } catch (error: ClaveRechazada) { causa = error.cause.toString(); Activacion.RECHAZADA } catch (error: Exception) { causa = error.javaClass.simpleName + " " + error.message.orEmpty(); Activacion.FALLO }
            fallo = if (fin == Activacion.ACTIVO || fin == Activacion.OCUPADO) null else SystemClock.elapsedRealtime() to fin
            runCatching { PhoneDiagnosticStore(app).record("puente_activar", mapOf("resultado" to fin.name, "ms" to SystemClock.elapsedRealtime() - inicio, "causa" to causa.take(120))) }
            futuro.complete(fin)
        }
        futuro
    }

    private fun intentar(app: Context, reiniciar: Boolean, esperaRed: Long): Activacion {
        if (!reiniciar && EstadoTelefono.puente(app) == Puente.ACTIVO) return Activacion.ACTIVO
        var salida = ""
        entrar(app, esperaRed) { salida = it.ejecutar(ARRANCAR) }?.let { return it }
        if ("ocupado" in salida) return if (reiniciar) Activacion.OCUPADO else Activacion.ACTIVO
        val limite = SystemClock.elapsedRealtime() + 12_000
        while (SystemClock.elapsedRealtime() < limite) { if (EstadoTelefono.puente(app) == Puente.ACTIVO) return Activacion.ACTIVO; Thread.sleep(250) }
        throw IOException("el ayudante no contestó")
    }

    /** Hace [algo] dentro de ADB. Devuelve null si pudo entrar, o por qué no. */
    @Synchronized private fun entrar(app: Context, esperaRed: Long, algo: (AdbLocal) -> Unit): Activacion? {
        val clave = almacen(app).load()?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return if (vinculado(app)) throw IOException("no pude leer la clave guardada") else Activacion.SIN_VINCULAR
        if (!hayWifi(app)) return Activacion.SIN_WIFI
        val marcas = PuenteProvider.preferences(app)
        var encendida = marcas.getBoolean(ENCENDIDA, false)
        try {
            // Si ya se anuncia y no hay marca, la encendió el dueño: se usa y se deja encendida. No basta con leer el ajuste: Android 17 puede ocultarlo a las apps.
            val puerto = PuertoAdb.buscar(app, 1_500) ?: run {
                marcas.edit().putBoolean(ENCENDIDA, true).commit()
                encendida = true
                if (!poner(app, true)) return Activacion.SIN_PERMISO
                PuertoAdb.buscar(app, esperaRed) ?: return Activacion.SIN_PUERTO
            }
            // Se repite una vez: un corte de red en mal momento se parece a un rechazo.
            val adb = try { AdbLocal.conectar(puerto, clave) } catch (error: IOException) { Thread.sleep(500); AdbLocal.conectar(puerto, clave) }
            adb.use(algo)
            return null
        } finally { if (encendida) { poner(app, false); marcas.edit().remove(ENCENDIDA).apply() } }
    }

    /** Necesita WRITE_SECURE_SETTINGS, que solo puede conceder ADB. */
    private fun poner(app: Context, si: Boolean) = try { Settings.Global.putInt(app.contentResolver, INALAMBRICA, if (si) 1 else 0) } catch (_: SecurityException) { false }

    @Suppress("DEPRECATION") // La Wi-Fi puede no ser la red activa, p. ej. con una VPN encima.
    private fun hayWifi(app: Context) = app.getSystemService(ConnectivityManager::class.java).let { m ->
        m.allNetworks.any { m.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
    }

    /**
     * Lo mismo que hace tools/puente.ps1. No toca un ayudante que está en una llamada. El nombre de la clase va partido porque pgrep mira
     * la línea de órdenes de cada proceso, y esta lleva el texto entero: se encontraría y se cerraría a sí misma. El segundo final da tiempo
     * a que el ayudante se separe: si la conexión se cierra antes, se va con ella.
     */
    internal val ARRANCAR = """
        N='gemini.puente.'; N="${'$'}{N}Ayudante"
        A="CLASSPATH=\${'$'}(pm path com.oficial.gemini | head -n 1 | cut -d: -f2) app_process /system/bin com.oficial.${'$'}N"
        if pgrep -f "${'$'}N" >/dev/null; then
          case "${'$'}(eval "${'$'}A estado")" in *llamada*) echo ocupado; exit;; esac
          eval "${'$'}A detener" >/dev/null 2>&1; sleep 0.5
          V=${'$'}(pgrep -f "${'$'}N"); [ -n "${'$'}V" ] && kill ${'$'}V && sleep 0.7
        fi
        setsid nohup sh -c "for i in 1 2 3 4 5; do ${'$'}A; [ \${'$'}? -gt 128 ] || break; sleep 1; done" >/dev/null 2>&1 </dev/null &
        sleep 1; echo arrancado
    """.trimIndent()
}

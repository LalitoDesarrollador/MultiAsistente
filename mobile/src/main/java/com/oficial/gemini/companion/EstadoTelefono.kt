package com.oficial.gemini.companion

import android.content.Context
import android.content.pm.PackageManager
import com.oficial.gemini.core.puente.Canal
import com.oficial.gemini.puente.PuenteProvider
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket

enum class Puente { COMPROBANDO, ACTIVO, APAGADO, OTRA_VERSION }

/** Lo que la app puede comprobar de este teléfono sin preguntar al reloj. */
internal object EstadoTelefono {
    /** Los paquetes que abre el ayudante del puente (puente/Ayudante.java): Gemini vive dentro de la app de Google. */
    const val GEMINI = "com.google.android.googlequicksearchbox"
    const val DUET = "com.anthropic.aibo"

    /** La misma comprobación que hace PuenteService cuando el reloj pide el puente. Bloquea hasta 300 ms. */
    fun puente(context: Context): Puente {
        val datos = PuenteProvider.preferences(context)
        return when {
            datos.getString(PuenteProvider.KEY, null) == null || !escucha(datos.getInt(PuenteProvider.PORT, 0)) -> Puente.APAGADO
            datos.getInt(PuenteProvider.VERSION, 0) != Canal.VERSION -> Puente.OTRA_VERSION
            else -> Puente.ACTIVO
        }
    }

    /** Solo un rechazo dice que el ayudante no está: si tarda, puede ser el ahorro de batería, y entonces hay otra vía. */
    private fun escucha(puerto: Int) = try {
        Socket().use { it.connect(InetSocketAddress("127.0.0.1", puerto), 300) }
        true
    } catch (_: ConnectException) { false } catch (_: Exception) { true }

    fun instalada(context: Context, paquete: String) =
        runCatching { context.packageManager.getApplicationInfo(paquete, 0).enabled }.getOrDefault(false)

    fun permitido(context: Context, permiso: String) = context.checkSelfPermission(permiso) == PackageManager.PERMISSION_GRANTED

    fun version(context: Context): String = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
}

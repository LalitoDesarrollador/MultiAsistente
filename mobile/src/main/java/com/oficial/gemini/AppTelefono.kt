package com.oficial.gemini

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import com.oficial.gemini.core.idioma.Idioma

/** Solo pone el idioma antes que nada: el reloj puede despertar un servicio sin que la app llegue a abrirse. */
class AppTelefono : Application() {
    override fun onCreate() { super.onCreate(); poner() }
    /** Sin idioma elegido se sigue al del sistema, aunque cambie con la app en marcha. */
    override fun onConfigurationChanged(newConfig: Configuration) { super.onConfigurationChanged(newConfig); poner() }
    private fun poner() = Idioma.poner(memoria(this).getString(IDIOMA, null))

    companion object {
        private const val IDIOMA = "idioma"
        private fun memoria(context: Context) = context.getSharedPreferences("interfaz", Context.MODE_PRIVATE)
        fun elegir(context: Context, idioma: String) { memoria(context).edit().putString(IDIOMA, idioma).apply(); Idioma.poner(idioma) }
    }
}

package com.oficial.gemini

import android.app.Application
import android.content.ComponentName
import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.oficial.gemini.complication.MainComplicationService
import com.oficial.gemini.core.idioma.Idioma
import com.oficial.gemini.presentation.WatchSettingsStore
import com.oficial.gemini.tile.AgentsTileService
import com.oficial.gemini.tile.MainTileService

/** Pone el idioma antes que nada y lo cambia en cuanto se elige, aquí o desde el teléfono, que solo despierta un servicio. */
class AppReloj : Application() {
    private lateinit var ajustes: WatchSettingsStore
    // Las preferencias no retienen a quien las escucha: tiene que vivir aquí.
    private val alCambiar = SharedPreferences.OnSharedPreferenceChangeListener { _, clave -> if (clave == WatchSettingsStore.KEY_LANGUAGE) poner() }

    override fun onCreate() {
        super.onCreate()
        ajustes = WatchSettingsStore(this)
        Idioma.poner(ajustes.language())
        ajustes.preferences.registerOnSharedPreferenceChangeListener(alCambiar)
    }

    /** Sin idioma elegido se sigue al del sistema, aunque cambie con la app en marcha. */
    override fun onConfigurationChanged(newConfig: Configuration) { super.onConfigurationChanged(newConfig); poner() }

    private fun poner() {
        val antes = Idioma.actual
        Idioma.poner(ajustes.language())
        if (Idioma.actual == antes) return
        // Los mosaicos y la complicación los dibuja el sistema, que no sabe que cambió el idioma.
        runCatching {
            TileService.getUpdater(this).run { requestUpdate(MainTileService::class.java); requestUpdate(AgentsTileService::class.java) }
            ComplicationDataSourceUpdateRequester.create(this, ComponentName(this, MainComplicationService::class.java)).requestUpdateAll()
        }
    }
}

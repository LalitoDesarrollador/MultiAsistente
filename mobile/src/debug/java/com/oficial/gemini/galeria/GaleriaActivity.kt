package com.oficial.gemini.galeria

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oficial.gemini.PhoneApp
import com.oficial.gemini.bordeABorde
import com.oficial.gemini.companion.Puente
import com.oficial.gemini.companion.RemoteWatchSettings
import com.oficial.gemini.core.network.GeminiCatalogModel
import com.oficial.gemini.core.puente.Canal
import com.oficial.gemini.home.EstadoGoogleHome
import com.oficial.gemini.home.HomeDeviceSummary
import com.oficial.gemini.home.LuzVista
import com.oficial.gemini.home.PantallaGoogleHome
import com.oficial.gemini.media.PowerampPlaylist
import com.oficial.gemini.puente.Activacion
import com.oficial.gemini.ui.Acciones
import com.oficial.gemini.ui.App
import com.oficial.gemini.ui.Aviso
import com.oficial.gemini.ui.Destino
import com.oficial.gemini.ui.Estado
import com.oficial.gemini.ui.Hoja
import com.oficial.gemini.ui.Lista
import com.oficial.gemini.ui.Reloj
import com.oficial.gemini.ui.Tarea
import com.oficial.gemini.ui.TemaApp

/**
 * Cualquier pantalla con datos inventados, para fotografiarla. No habla con el reloj ni guarda nada.
 * adb shell am start -n com.oficial.gemini/.galeria.GaleriaActivity --es pantalla privado --es estado antiguo --ei baja 600
 */
class GaleriaActivity : ComponentActivity() {
    private var pedido by mutableStateOf(Triple("inicio", "listo", 0))
    private var vez by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bordeABorde()
        leer(intent)
        setContent {
            TemaApp {
                val (pantalla, estado, baja) = pedido
                key(vez) {
                    if (pantalla == "google-home") Casa(estado)
                    else App(estados(estado), object : Acciones {}, destinos[pantalla] ?: hojas[pantalla]?.first ?: Destino.INICIO, {}, hojas[pantalla]?.second, baja) {}
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); leer(intent) }

    private fun leer(intent: Intent) {
        val pantalla = intent.getStringExtra("pantalla") ?: "inicio"; val estado = intent.getStringExtra("estado") ?: "listo"
        if (pantalla !in destinos && pantalla !in hojas && pantalla != "google-home") Log.e("Galeria", "No existe la pantalla «$pantalla»")
        if (estado !in nombres && !(pantalla == "google-home" && estado in casas)) Log.e("Galeria", "No existe el estado «$estado»")
        pedido = Triple(pantalla, estado, intent.getIntExtra("baja", 0)); vez++
    }
}

private val destinos = Destino.entries.associateBy { it.name.lowercase() }
private val hojas = Hoja.entries.associate {
    "hoja-" + it.name.lowercase() to ((when (it) { Hoja.PUENTE -> Destino.INICIO; Hoja.PLAYLISTS, Hoja.APPS -> Destino.CASA; else -> Destino.PRIVADO }) to it)
}
private val nombres = setOf("listo", "sinvincular", "activando", "sinwifi", "sinpermisoadb", "sinpuente", "otraversion", "lejos", "sinrespuesta", "sinwear", "comprobando", "antiguo", "nuevo", "sinpermisos", "sinapps",
    "fondo", "oculta", "automatico", "manual", "sinclave", "ocupado", "guardado", "pendiente", "error", "cargando", "vacio")
private val casas = setOf("listo", "sinpermiso", "confirmar", "vacio", "ocupado")

private val ajustes = RemoteWatchSettings(availableVoices = listOf("es-us-x-esd-local", "es-us-x-sfb-local", "es-es-x-eea-local"), hasWatchApiKey = true,
    usage = "2026-12  ·  ≈ USD 0.0312\n3.4 min Live  ·  12,345 tokens  ·  0 rondas sin tarifa")
private val listo = Estado("2.4.0", Reloj.LISTO, Puente.ACTIVO, ajustes, gemini = true, duet = true, microfono = true, contactos = true, claveTelefono = true, vinculado = true,
    playlists = Lista(elementos = listOf("Favoritas", "Para correr", "Viaje a la playa con toda la familia", "Trabajo").mapIndexed { i, n -> PowerampPlaylist(31L + i, n, "/Music/Playlists/$n.m3u8", 143 - 30 * i) }),
    apps = Lista(elementos = listOf("Calculadora" to "com.sec.android.app.popupcalculator", "WhatsApp" to "com.whatsapp", "YouTube" to "com.ejemplo.youtube",
        "YouTube" to "com.google.android.youtube", "YouTube Music" to "com.google.android.apps.youtube.music").map { (n, p) -> PhoneApp(n, p, "$p.Main") }),
    preferidas = setOf("com.google.android.youtube"))

private fun estados(cual: String): Estado = when (cual) {
    "sinpuente" -> listo.copy(puente = Puente.APAGADO)
    "caduca" -> listo.copy(caduca = true)
    "sinvincular" -> listo.copy(puente = Puente.APAGADO, vinculado = false)
    "activando" -> listo.copy(puente = Puente.APAGADO, activando = true)
    "sinwifi" -> listo.copy(puente = Puente.APAGADO, falloPuente = Activacion.SIN_WIFI)
    "sinpermisoadb" -> listo.copy(puente = Puente.APAGADO, falloPuente = Activacion.SIN_PERMISO)
    "otraversion" -> listo.copy(puente = Puente.OTRA_VERSION)
    "lejos" -> listo.copy(reloj = Reloj.LEJOS)
    "sinrespuesta" -> listo.copy(reloj = Reloj.SIN_RESPUESTA)
    "sinwear" -> listo.copy(reloj = Reloj.SIN_WEAR, ajustes = null)
    "comprobando" -> listo.copy(reloj = Reloj.COMPROBANDO, puente = Puente.COMPROBANDO)
    "antiguo" -> listo.copy(ajustes = ajustes.copy(phoneView = null))
    "nuevo" -> Estado("2.4.0", Reloj.LEJOS, Puente.APAGADO, gemini = true)
    "sinpermisos" -> listo.copy(microfono = false, contactos = false)
    "sinapps" -> listo.copy(gemini = false, duet = false)
    "fondo" -> listo.copy(ajustes = ajustes.copy(phoneView = Canal.FONDO.toInt()))
    "oculta" -> listo.copy(ajustes = ajustes.copy(phoneView = Canal.OCULTA.toInt()))
    "automatico" -> listo.copy(ajustes = ajustes.copy(automaticMode = true, voiceInputMode = "hands_free", usePhoneForGemini = true))
    "manual" -> listo.copy(ajustes = ajustes.copy(manualModel = "gemini-3.8-flash", voiceName = "es-us-x-sfb-local", speechRate = 1.5f, speechVolume = 2.5f, autoSpeak = false),
        catalogo = Lista(elementos = listOf(GeminiCatalogModel("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite"), GeminiCatalogModel("gemini-3.8-flash", "Gemini 3.8 Flash"), GeminiCatalogModel("gemini-3.8-pro", "Gemini 3.8 Pro"))), catalogoDeGoogle = true)
    "sinclave" -> listo.copy(claveTelefono = false, ajustes = ajustes.copy(hasWatchApiKey = false))
    "ocupado" -> listo.copy(tarea = Tarea.EXPORTAR)
    "guardado" -> listo.copy(aviso = Aviso("Guardado en el reloj", hecho = true))
    "pendiente" -> listo.copy(reloj = Reloj.LEJOS, aviso = Aviso("Se guardará cuando vuelva el reloj"))
    "error" -> listo.copy(aviso = Aviso("Se guardó en el teléfono, pero el reloj no lo confirmó. El reloj no está conectado. Acércalo y prueba otra vez."),
        catalogo = listo.catalogo.copy(error = "No se pudo conectar con Google. Se conserva la lista anterior."),
        playlists = Lista(error = "No se pudo leer el catálogo. Abre Poweramp, revisa su biblioteca y vuelve a actualizar."), apps = Lista(error = "No se pudo consultar la lista. Pulsa Actualizar."))
    "cargando" -> listo.copy(catalogo = listo.catalogo.copy(cargando = true), playlists = Lista(cargando = true), apps = Lista(cargando = true))
    "vacio" -> listo.copy(ajustes = ajustes.copy(availableVoices = emptyList(), usage = ""), playlists = Lista(), apps = Lista())
    else -> listo
}

@Composable
private fun Casa(estado: String) {
    val sala = LuzVista("a:1", "Sala", true, puedeEncender = true, puedeApagar = true)
    val base = EstadoGoogleHome(conectado = true, mensaje = "Google Home comparte 4 dispositivos: 2 luces disponibles. El estado mostrado es el reportado por Google Home.",
        luces = listOf(sala, LuzVista("b:1", "Lámpara del escritorio", null, puedeEncender = true, puedeApagar = false)),
        otros = listOf(HomeDeviceSummary("c", "TV de la recámara", "Televisión", "En línea"), HomeDeviceSummary("d", "Bocina de la cocina", "Bocina", "Sin conexión")))
    PantallaGoogleHome(when (estado) {
        "sinpermiso" -> EstadoGoogleHome(mensaje = "Google Home aún no está autorizado.")
        "confirmar" -> base.copy(porConfirmar = sala to false)
        "vacio" -> base.copy(luces = emptyList(), otros = emptyList(), mensaje = "Google Home comparte 0 dispositivos. No hay controles de luces disponibles; puedes ver los dispositivos debajo.")
        "ocupado" -> base.copy(ocupado = true)
        else -> base
    }, {}, {}, {}, { _, _ -> }, {}, {})
}

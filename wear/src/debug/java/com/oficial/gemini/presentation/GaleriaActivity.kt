package com.oficial.gemini.presentation

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import com.oficial.gemini.agent.ReplyOrigin
import com.oficial.gemini.agent.RequestSource
import com.oficial.gemini.core.dibujo.Hilos
import com.oficial.gemini.core.dibujo.Modo
import com.oficial.gemini.core.dibujo.Pulso
import com.oficial.gemini.presentation.theme.GeminiAssistantTheme
import java.io.File
import kotlin.math.abs
import kotlin.math.sin

/**
 * Enseña un estado de la interfaz con datos de ejemplo:
 * adb shell am start -n com.oficial.gemini/.presentation.GaleriaActivity --es esfera gemini|privado|duet|ajustes --es estado … [--ei baja n]
 * Con «--es esfera arte» guarda en su carpeta los dibujos de los mosaicos.
 */
class GaleriaActivity : ComponentActivity() {
    private var esfera by mutableStateOf("gemini")
    private var estado by mutableStateOf("")
    private var baja by mutableIntStateOf(0)

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); leer(intent) }
    private fun leer(i: Intent) {
        esfera = i.getStringExtra("esfera") ?: "gemini"; estado = i.getStringExtra("estado").orEmpty(); baja = i.getIntExtra("baja", 0)
        if (esfera == "arte") guardarArte()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        leer(intent)
        setContent { GeminiAssistantTheme { Box(Modifier.fillMaxSize()) {
            val mandos = remember { List(3) { Mando() } }
            val voz = { System.nanoTime().let { t -> .25f + .5f * abs(sin(t / 3e8f % 6.28f) * sin(t / 1.1e8f % 6.28f)) } }
            when (esfera) {
                "ajustes" -> {
                    val lista = rememberScalingLazyListState(0)
                    LaunchedEffect(baja) { lista.scrollToItem(baja) }
                    SettingsScreen(Ajustes(voces = listOf("a", "b", "c"), voz = "b", conClave = true, automatico = estado == "automatico", registrar = true, velocidad = 1.25f, volumen = 1.5f), CambiosDeAjustes(), lista)
                }
                "privado" -> {
                    val (momento, historial) = privado(estado)
                    val lista = rememberLazyListState()
                    val px = with(LocalDensity.current) { baja.dp.roundToPx() }
                    LaunchedEffect(estado, baja) { lista.scrollToItem(0, px) }
                    PantallaPrivado(caraPrivado(momento), historial, mandos[1], true, true, momento.pensando, voz, AccionesPrivado(), lista)
                    CapaFija(1, mandos[1], { finish() })
                }
                else -> {
                    val pagina = if (esfera == "duet") 2 else 0
                    val (tinte, nombre) = ESFERAS[pagina]
                    val cara = if (estado == "permiso") caraDe(EstadoLlamada(), nombre, true) else caraDe(llamada(estado, nombre), nombre, segundos = 24, tarda = estado == "tarda")
                    val volumen = if (estado == "volumen") .73f else null
                    SideEffect { mandos[pagina].colgar = cara.colgar; mandos[pagina].volumen = volumen }
                    CaraPuente(tinte, cara, volumen?.let { "Volumen 11 de 15" }, true, voz = voz)
                    CapaFija(pagina, mandos[pagina], { finish() })
                }
            }
        } } }
    }

    /** Un estado con nombre o, si no lo es, un fallo con ese texto. */
    private fun llamada(estado: String, nombre: String) = when (estado) {
        "", "reposo" -> EstadoLlamada()
        "buscando" -> EstadoLlamada(FaseLlamada.ABRIENDO, "Buscando el teléfono…")
        "llamando", "tarda" -> EstadoLlamada(FaseLlamada.ABRIENDO, "Llamando a $nombre…")
        "bloqueado" -> EstadoLlamada(FaseLlamada.ABRIENDO, DESBLOQUEA)
        "escucha" -> EstadoLlamada(FaseLlamada.LISTA)
        "responde", "volumen" -> EstadoLlamada(FaseLlamada.LISTA, responde = true)
        "pausa" -> EstadoLlamada(FaseLlamada.LISTA, microfono = false)
        "sinred" -> EstadoLlamada(FaseLlamada.LISTA, sinRed = true)
        "colgando" -> EstadoLlamada(FaseLlamada.COLGANDO, "Colgando…")
        "terminada" -> EstadoLlamada(FaseLlamada.TERMINADA, "Llamada terminada")
        else -> EstadoLlamada(FaseLlamada.FALLO, estado)
    }

    private fun privado(estado: String): Pair<Momento, List<ChatMessage>> {
        val pregunta = ChatMessage("¿Qué se cena en Nochebuena?", true, id = "1")
        val timer = ChatMessage("Listo, diez minutos. Te aviso al terminar.", false, "local", RequestSource.WATCH, "2", ReplyOrigin("set_timer"))
        val larga = ChatMessage("La Nochebuena se celebra el 24 de diciembre, la víspera de Navidad. En México es la noche de la cena en familia: romeritos, bacalao, pavo y ponche. En muchas casas se arrulla al Niño Dios a medianoche y después se abren los regalos. El 25 suele ser día de recalentado.",
            false, "gemini-3.5-flash-lite", RequestSource.WATCH, "3")
        val musica = ChatMessage("Suena la lista Favoritas.", false, "local", RequestSource.PHONE, "4", ReplyOrigin("poweramp_playlist"))
        val base = Momento(modelo = "Gemini 3.5 Flash-Lite")
        return when (estado) {
            "activando" -> base.copy(escuchando = true, aviso = "Activando…") to emptyList()
            "escucha" -> base.copy(escuchando = true) to emptyList()
            "dictado" -> base.copy(escuchando = true, parcial = "pon un temporizador de diez minutos y avísame cuando sea hora de sacar el pavo del horno porque") to emptyList()
            "piensa" -> base.copy(pensando = true, ultimo = pregunta) to listOf(pregunta)
            "llegando" -> base.copy(pensando = true, ultimo = pregunta, previa = "La Nochebuena se celebra el 24") to listOf(pregunta)
            "respuesta" -> base.copy(ultimo = timer) to listOf(timer, pregunta)
            "oyendo" -> base.copy(ultimo = timer, escuchando = true) to listOf(timer, pregunta)
            "larga" -> base.copy(ultimo = larga) to listOf(larga, pregunta, timer)
            "musica" -> base.copy(ultimo = musica, musica = true) to listOf(musica)
            "error" -> base.copy(error = "Sin internet en el reloj") to emptyList()
            "errorlargo" -> base.copy(error = "Se necesita permiso de micrófono para escuchar tu instrucción.") to emptyList()
            "errormusica" -> base.copy(error = "Sin internet en el reloj", ultimo = musica, musica = true) to listOf(musica)
            else -> base to emptyList()
        }
    }

    private fun guardarArte() {
        val e = Pulso(Modo.ESCUCHA).apply { fijar(Modo.ESCUCHA, .25f) }
        fun lienzo(nombre: String, ancho: Int, alto: Int, escala: Float, pintar: Hilos.(Canvas, Float) -> Unit) {
            val b = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
            Hilos().pintar(Canvas(b).apply { scale(escala, escala) }, escala)
            File(getExternalFilesDir(null), "$nombre.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        lienzo("capsula_gemini", 198, 225, 1.5f) { g, s -> anillo(g, e, s, 40f, 66f, 64f, 18) }
        lienzo("capsula_privado", 198, 225, 1.5f) { g, s -> orbitas(g, e, s, 44f, 66f, 64f, 4, 0xFF18240F.toInt()) }
        lienzo("capsula_duet", 198, 225, 1.5f) { g, s -> seda(g, e, s, 66f, 26, 132f, .62f) }
        lienzo("orbitas_tile", 360, 360, 3f) { g, s -> orbitas(g, e, s, 47f, 60f, 60f) }
        Log.i("Galeria", "arte en ${getExternalFilesDir(null)}")
    }
}

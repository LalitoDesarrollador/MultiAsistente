package com.oficial.gemini.presentation

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import com.oficial.gemini.core.dibujo.Modo
import com.oficial.gemini.core.dibujo.Tinte
import com.oficial.gemini.core.idioma.tr
import com.oficial.gemini.core.puente.Canal
import com.oficial.gemini.presentation.theme.color
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.abs
import kotlin.math.sqrt

/** Un deslizamiento de paso no debe llamar a nadie. */
private const val PERMANENCIA_MS = 700L
/** Giro de la corona, en píxeles, para cambiar un punto de volumen. */
private const val GIRO_VOLUMEN = 40f

/**
 * Página de Gemini Live o de Duet. Al quedarse en la esfera abre la llamada en el teléfono; al salir, apagarse la pantalla o tocar «Colgar»,
 * la termina. Después de apagarse la pantalla hace falta un toque para llamar otra vez.
 * Cada [solicitud] nueva de un acceso directo vuelve a llamar aunque la esfera ya estuviera a la vista.
 * [automatica] es falso si la página no la eligió el usuario, p. ej. cuando Android restaura la app: entonces también espera un toque.
 */
@Composable
internal fun BoxScope.EsferaPuente(tinte: Tinte, nombre: String, mando: Mando, asentada: Boolean, visible: Boolean, automatica: Boolean, solicitud: Int) {
    val context = LocalContext.current
    val view = LocalView.current
    val owner = LocalLifecycleOwner.current
    var pedida by remember { mutableStateOf(false) }
    var intento by remember { mutableIntStateOf(0) }
    fun concedido() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    var permiso by remember { mutableStateOf(concedido()) }
    var denegado by remember { mutableStateOf(false) }
    // El aviso del permiso tapa la app, y al taparla se anula lo pedido: si lo concede, se vuelve a pedir.
    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permiso = it; denegado = !it; pedida = it && asentada
        if (pedida) intento++
    }

    val activa = pedida && permiso
    val llamada = remember(activa, intento) { if (activa) LlamadaPuente(context, if (tinte == Tinte.GEMINI) Canal.GEMINI else Canal.DUET,
        WatchSettingsStore(context).phoneView()) else null }
    val actual by rememberUpdatedState(llamada)
    DisposableEffect(llamada) { mando.llamada = llamada; llamada?.iniciar(); onDispose { llamada?.cerrar(); mando.soltar() } }
    val estado by remember(llamada) { llamada?.estado ?: MutableStateFlow(EstadoLlamada()) }.collectAsState()

    LaunchedEffect(asentada, automatica, solicitud) {
        if (!asentada) pedida = false
        else if (automatica) {
            delay(PERMANENCIA_MS)
            // Si mientras tanto se salió de la app o se apagó la pantalla, los avisos de cierre ya pasaron.
            if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && context.getSystemService(PowerManager::class.java).isInteractive &&
                actual?.estado?.value?.fase?.enCurso != true) { intento++; pedida = true }
        }
    }
    DisposableEffect(owner) {
        // Se cuelga aquí mismo: con la app detenida no hay garantía de que la pantalla se vuelva a dibujar.
        fun salir() { pedida = false; actual?.cerrar() }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) salir()
            else if (event == Lifecycle.Event.ON_RESUME) { permiso = concedido(); if (permiso) denegado = false }
        }
        val screen = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) = salir() }
        owner.lifecycle.addObserver(observer)
        ContextCompat.registerReceiver(context, screen, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_EXPORTED)
        onDispose { owner.lifecycle.removeObserver(observer); context.unregisterReceiver(screen) }
    }
    LaunchedEffect(pedida, permiso) { if (pedida && !permiso) pedirPermiso.launch(Manifest.permission.RECORD_AUDIO) }

    // Por la ventana y no por la vista: la esfera central usa la vista, y al cambiar de página una pisaría a la otra.
    if (estado.fase.enCurso) DisposableEffect(context) {
        val window = generateSequence(context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    LaunchedEffect(estado.fase) {
        when (estado.fase) {
            FaseLlamada.LISTA -> view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            FaseLlamada.TERMINADA -> view.performHapticFeedback(HapticFeedbackConstants.GESTURE_END)
            FaseLlamada.FALLO -> view.performHapticFeedback(HapticFeedbackConstants.REJECT)
            else -> Unit
        }
    }

    val esperando = estado.fase == FaseLlamada.ABRIENDO && estado.texto == DESBLOQUEA
    val segundos by produceState<Int?>(null, esperando) {
        value = null
        if (esperando) for (s in ESPERA_DESBLOQUEO_S downTo 0) { value = s; delay(1_000) }
    }
    val tarda by produceState(false, llamada, estado.fase, esperando) { value = false; if (estado.fase == FaseLlamada.ABRIENDO && !esperando) { delay(TARDA_MS); value = true } }
    val cara = caraDe(estado, nombre, denegado, segundos, tarda)
    SideEffect { mando.colgar = cara.colgar }

    val audio = remember { context.getSystemService(AudioManager::class.java) }
    var giro by remember { mutableFloatStateOf(0f) }
    var volumen by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(volumen) { if (volumen != null) { delay(1_200); volumen = null; mando.volumen = null } }

    Box(Modifier.fillMaxSize()
        .requestFocusOnHierarchyActive()
        .onRotaryScrollEvent {
            giro += it.verticalScrollPixels
            if (abs(giro) >= GIRO_VOLUMEN) {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (giro > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
                giro = 0f
                val v = audio.getStreamVolume(AudioManager.STREAM_MUSIC); val maximo = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                mando.volumen = v / maximo.toFloat()
                volumen = tr("Volumen {0} de {1}", v, maximo)
            }
            true
        }.focusable()
        .clickable(remember { MutableInteractionSource() }, null, enabled = asentada, role = Role.Button) {
            if (denegado) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            else if (estado.fase == FaseLlamada.LISTA) {
                if (!estado.responde) view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                llamada?.tocar()
            } else if (!estado.fase.enCurso) { intento++; pedida = true }
        }) {
        // La raíz acerca la voz baja a la alta, como la percibe el oído.
        CaraPuente(tinte, cara, volumen, visible, { llamada?.colgar() }) { sqrt(((llamada?.nivel ?: 0) / 6_000f).coerceIn(0f, 1f)) }
    }
}

/** Solo el aspecto de la esfera de Gemini (un anillo que abraza el texto) o de Duet (una seda que cruza por encima). */
@Composable
internal fun BoxScope.CaraPuente(tinte: Tinte, cara: Cara, volumen: String?, visible: Boolean, alColgar: () -> Unit = {}, voz: () -> Float) {
    val k = escala()
    val gemini = tinte == Tinte.GEMINI
    Dibujo(cara.modo, visible, voz) { g, e, px -> if (gemini) anillo(g, e, px) else seda(g, e, px) }
    val tinta = if (cara.modo == Modo.ERROR) Tinte.ERROR.color else tinte.color
    if (gemini) Dicho(cara.titulo, volumen ?: cara.apoyo, tinta, 112.dp * k, 88.dp * k, Modifier.align(Alignment.Center).offset(y = (-3.5f).dp * k))
    else {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.46f to Color.Transparent, .58f to Color(0xD9000000))))
        Dicho(cara.titulo, volumen ?: cara.apoyo, tinta, 172.dp * k, 74.dp * k, Modifier.align(Alignment.BottomCenter).padding(bottom = 59.dp * k))
    }
    Colgar(cara.colgar, k, Modifier.align(Alignment.TopCenter).offset(y = 177.dp * k), alColgar)
}

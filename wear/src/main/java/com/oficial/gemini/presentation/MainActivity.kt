/* While this template provides a good starting point for using Wear Compose, you can always
 * take a look at https://github.com/android/wear-os-samples/tree/main/ComposeStarter to find the
 * most up to date changes to the libraries and their usages.
 */

package com.oficial.gemini.presentation

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.audiofx.LoudnessEnhancer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import com.oficial.gemini.agent.PermissionRequestBus
import com.oficial.gemini.core.idioma.Idioma
import com.oficial.gemini.core.idioma.tr
import com.oficial.gemini.presentation.theme.GeminiAssistantTheme
import java.util.concurrent.Executors
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.wear.compose.foundation.pager.rememberPagerState

private const val VOICE_LOG_TAG = "GeminiVoice"

internal fun speechGainMillibels(volume: Float): Int = if (volume > 1.0f) {
    (20f * log10(volume) * 100f).roundToInt()
} else {
    0
}

class MainActivity : ComponentActivity() {
    private val assistantViewModel: GeminiViewModel by viewModels()
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) assistantViewModel.onInactive()
        }
    }

    /** Página que pidió el último acceso directo y cuántos ha habido; con 0 no hubo ninguno. */
    private var pagina by mutableIntStateOf(1)
    private var solicitud by mutableIntStateOf(0)

    private fun atender(intent: Intent?) {
        pagina = intent?.getIntExtra(EXTRA_PAGE, -1)?.takeIf { it in 0..2 } ?: return
        solicitud++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        atender(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Al volver desde Recientes, Android repite el intent del acceso directo: eso no es pedir otra llamada.
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) atender(intent)
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
            },
            ContextCompat.RECEIVER_EXPORTED
        )
        setContent {
            GeminiApp(assistantViewModel, pagina, solicitud)
        }
    }

    override fun onStart() {
        super.onStart()
        assistantViewModel.onActive()
    }

    override fun onStop() {
        assistantViewModel.onInactive()
        super.onStop()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenReceiver) }
        super.onDestroy()
    }

    companion object {
        /** 0 Gemini, 1 asistente privado, 2 Duet. */
        const val EXTRA_PAGE = "pagina"
    }
}

private enum class Screen { Chat, Settings }

@Composable
fun GeminiApp(viewModel: GeminiViewModel = viewModel(), pagina: Int = 1, solicitud: Int = 0) {
    val context = LocalContext.current
    val settingsStore = remember { WatchSettingsStore(context) }
    val prefs = settingsStore.preferences
    var currentScreen by remember { mutableStateOf(Screen.Chat) }
    val deck = rememberPagerState(initialPage = if (solicitud > 0) pagina else 1) { 3 }
    val mandos = remember { List(3) { Mando() } }
    LaunchedEffect(solicitud) { if (solicitud > 0) { currentScreen = Screen.Chat; if (deck.settledPage != pagina) deck.scrollToPage(pagina) } }
    val inOrbit = currentScreen == Screen.Chat && deck.settledPage == 1
    val hasLocalApiKey by viewModel.hasLocalApiKey.collectAsState()
    val preferPhone by viewModel.preferPhone.collectAsState()
    val uiState by viewModel.uiState.collectAsState()

    // --- Motor de voz (TTS): una sola instancia para toda la app, se crea y se destruye ---
    // --- junto con la pantalla; no deja hilos ni procesos corriendo en segundo plano. ---
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    // Todo lo que se le pide al motor va en su hilo y en orden. Mientras arranca puede tardar segundos en contestar, y hasta stop() espera:
    // en el hilo de la pantalla eso congelaba la app al abrirla (visto en el TicWatch el 2026-12-28).
    val vozHilo = remember { Executors.newSingleThreadExecutor { Thread(it, "voz") } }
    var pendingSpeech by remember { mutableStateOf<String?>(null) }
    var speechQueuedAt by remember { mutableLongStateOf(0L) }
    var activeUtterance by remember { mutableStateOf<String?>(null) }
    var utteranceStarted by remember { mutableStateOf(false) }
    var continueAfterUtterance by remember { mutableStateOf<String?>(null) }
    var pendingContinuation by remember { mutableStateOf(false) }
    var continuationToken by remember { mutableLongStateOf(0L) }
    var availableVoices by remember { mutableStateOf<List<Voice>>(emptyList()) }
    var selectedVoiceName by remember { mutableStateOf(prefs.getString(WatchSettingsStore.KEY_VOICE_NAME, null)) }
    var speechRate by remember {
        mutableFloatStateOf(
            prefs.getFloat(WatchSettingsStore.KEY_SPEECH_RATE, WatchSettingsStore.DEFAULT_SPEECH_RATE)
        )
    }
    var speechVolume by remember {
        mutableFloatStateOf(
            prefs.getFloat(WatchSettingsStore.KEY_SPEECH_VOLUME, WatchSettingsStore.DEFAULT_SPEECH_VOLUME)
        )
    }
    var autoSpeak by remember {
        mutableStateOf(prefs.getBoolean(WatchSettingsStore.KEY_AUTO_SPEAK, true))
    }
    var voiceInputMode by remember {
        mutableStateOf(
            VoiceInputMode.fromStoredValue(
                prefs.getString(WatchSettingsStore.KEY_VOICE_INPUT_MODE, null)
            )
        )
    }
    var automaticMode by remember { mutableStateOf(prefs.getBoolean(WatchSettingsStore.KEY_AUTOMATIC_MODE, false)) }
    var phoneView by remember { mutableIntStateOf(settingsStore.phoneView()) }
    val diagnosticos = remember { DiagnosticStore(context) }
    var registrar by remember { mutableStateOf(diagnosticos.conversationEnabled()) }
    var continueLive by remember { mutableStateOf(voiceInputMode == VoiceInputMode.TRANSCRIBE_LIVE) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val audioManager = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val ttsAudioSessionId = remember { audioManager.generateAudioSessionId() }
    var loudnessEnhancer by remember { mutableStateOf<LoudnessEnhancer?>(null) }
    var vozPuesta by remember { mutableStateOf(false) }
    var ponerIdioma by remember { mutableStateOf({}) }

    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                WatchSettingsStore.KEY_PHONE_VIEW -> phoneView = settingsStore.phoneView()
                WatchSettingsStore.KEY_AUTOMATIC_MODE -> automaticMode = prefs.getBoolean(WatchSettingsStore.KEY_AUTOMATIC_MODE, false)
                WatchSettingsStore.KEY_VOICE_NAME -> {
                    selectedVoiceName = prefs.getString(WatchSettingsStore.KEY_VOICE_NAME, null)
                }
                WatchSettingsStore.KEY_SPEECH_RATE -> {
                    speechRate = prefs.getFloat(
                        WatchSettingsStore.KEY_SPEECH_RATE,
                        WatchSettingsStore.DEFAULT_SPEECH_RATE
                    )
                }
                WatchSettingsStore.KEY_SPEECH_VOLUME -> {
                    speechVolume = prefs.getFloat(
                        WatchSettingsStore.KEY_SPEECH_VOLUME,
                        WatchSettingsStore.DEFAULT_SPEECH_VOLUME
                    )
                }
                WatchSettingsStore.KEY_AUTO_SPEAK -> {
                    autoSpeak = prefs.getBoolean(WatchSettingsStore.KEY_AUTO_SPEAK, true)
                }
                WatchSettingsStore.KEY_VOICE_INPUT_MODE -> {
                    voiceInputMode = VoiceInputMode.fromStoredValue(
                        prefs.getString(WatchSettingsStore.KEY_VOICE_INPUT_MODE, null)
                    )
                }
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    DisposableEffect(Unit) {
        var disposed = false
        lateinit var instance: TextToSpeech
        // También al cambiar de idioma: sus voces son otras.
        fun preparar() {
            val idioma = Idioma.locale
            instance.language = idioma
            // Sin esto, algunos relojes enrutan el TTS a un flujo de audio distinto
            // (y mucho mas bajo) que el de musica/multimedia normal.
            instance.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            val voces = instance.voices
                ?.filter { !it.isNetworkConnectionRequired && it.locale.language == idioma.language }
                ?.sortedBy { it.name }
                ?: emptyList()
            mainHandler.post {
                if (disposed) return@post
                availableVoices = voces
                settingsStore.saveAvailableVoices(voces.map(Voice::getName))
                ttsReady = true
            }
        }
        ponerIdioma = { vozHilo.execute { preparar() } }
        instance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                // Se pasa por la pantalla para que [instance] ya exista y para no usar el hilo si la app se cerró.
                mainHandler.post { if (!disposed) vozHilo.execute { preparar() } }
            } else {
                mainHandler.post {
                    if (!disposed) {
                        pendingSpeech = null
                        viewModel.recordVoiceTiming("tts_init_failed", 0L)
                    }
                }
            }
        }
        tts = instance
        instance.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                mainHandler.post {
                    if (!disposed && activeUtterance == utteranceId) {
                        utteranceStarted = true
                        viewModel.recordVoiceTiming("tts_started", SystemClock.elapsedRealtime() - speechQueuedAt)
                    }
                }
            }
            override fun onDone(utteranceId: String?) = finished(utteranceId, "tts_completed")
            @Deprecated("Deprecated in Android")
            override fun onError(utteranceId: String?) = finished(utteranceId, "tts_failed")
            private fun finished(id: String?, event: String) {
                mainHandler.post {
                    if (!disposed && activeUtterance == id) {
                        viewModel.recordVoiceTiming(event, SystemClock.elapsedRealtime() - speechQueuedAt)
                        if (event == "tts_completed" && id == continueAfterUtterance) continuationToken++
                        continueAfterUtterance = null
                        activeUtterance = null
                    }
                }
            }
        })
        if (ttsAudioSessionId > 0) {
            loudnessEnhancer = runCatching {
                LoudnessEnhancer(ttsAudioSessionId).apply { enabled = true }
            }.getOrNull()
        }
        onDispose {
            disposed = true
            ttsReady = false
            ponerIdioma = {}
            pendingSpeech = null
            activeUtterance = null
            vozHilo.execute { instance.stop(); instance.shutdown() }
            vozHilo.shutdown()
            loudnessEnhancer?.release()
            loudnessEnhancer = null
            tts = null
        }
    }

    val idioma = Idioma.actual
    var idiomaDeLaVoz by remember { mutableStateOf(idioma) }
    LaunchedEffect(idioma, ttsReady) { if (ttsReady && idiomaDeLaVoz != idioma) { idiomaDeLaVoz = idioma; ponerIdioma() } }

    fun speak(text: String, continueLive: Boolean = false) {
        if (!ttsReady) {
            pendingSpeech = text
            pendingContinuation = continueLive
            return
        }
        val instance = tts ?: return
        pendingSpeech = null
        val voice = availableVoices.firstOrNull { it.name == selectedVoiceName }
        // El motor recuerda la última voz: para volver a la del sistema hay que volver a pedir el idioma.
        val volverAlSistema = voice == null && vozPuesta
        vozPuesta = voice != null
        val velocidad = speechRate
        val gainMillibels = speechGainMillibels(speechVolume)
        loudnessEnhancer?.runCatching {
            setTargetGain(gainMillibels)
            enabled = gainMillibels > 0
        }
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, speechVolume.coerceIn(0f, 1f))
            if (ttsAudioSessionId > 0) {
                putInt(TextToSpeech.Engine.KEY_PARAM_SESSION_ID, ttsAudioSessionId)
            }
        }
        val utteranceId = java.util.UUID.randomUUID().toString()
        activeUtterance = utteranceId
        utteranceStarted = false
        continueAfterUtterance = if (continueLive) utteranceId else null
        speechQueuedAt = SystemClock.elapsedRealtime()
        vozHilo.execute {
            if (voice != null) instance.voice = voice else if (volverAlSistema) instance.language = Idioma.locale
            instance.setSpeechRate(velocidad)
            if (instance.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId) == TextToSpeech.ERROR) mainHandler.post {
                if (activeUtterance == utteranceId) {
                    activeUtterance = null
                    continueAfterUtterance = null
                    viewModel.recordVoiceTiming("tts_enqueue_failed", 0L)
                }
            }
        }
    }

    fun stopSpeech() {
        pendingSpeech = null
        pendingContinuation = false
        continueAfterUtterance = null
        activeUtterance = null
        (uiState as? GeminiUiState.Success)?.let { viewModel.consumeAutomaticSpeech(it.id) }
        tts?.let { vozHilo.execute { it.stop() } }
    }

    LaunchedEffect(ttsReady, pendingSpeech) {
        if (ttsReady) pendingSpeech?.let { speak(it, pendingContinuation) }
        else if (pendingSpeech != null) {
            kotlinx.coroutines.delay(8_000)
            if (!ttsReady && pendingSpeech != null) {
                val resume = pendingContinuation
                stopSpeech()
                viewModel.recordVoiceTiming("tts_initialization_timeout", 8_000)
                if (resume) continuationToken++
            }
        }
    }
    LaunchedEffect(activeUtterance, utteranceStarted) {
        val id = activeUtterance ?: return@LaunchedEffect
        val limit = if (utteranceStarted) 120_000L else 8_000L
        kotlinx.coroutines.delay(limit)
        if (activeUtterance == id) {
            // A missing TTS callback must not hold the screen on or block Live indefinitely.
            val resume = continueAfterUtterance == id
            stopSpeech()
            viewModel.recordVoiceTiming("tts_watchdog_timeout", limit)
            if (resume) continuationToken++
        }
    }

    LaunchedEffect(Unit) {
        com.oficial.gemini.agent.AssistantLifecycleBus.closeRequests.collect {
            mandos.forEach { it.llamada?.cerrar() } // antes de cerrar la app: así el teléfono se entera ya
            stopSpeech()
            viewModel.cancelForNewInput()
            viewModel.onInactive()
            (context as? Activity)?.finishAndRemoveTask()
        }
    }
    LaunchedEffect(Unit) {
        com.oficial.gemini.agent.AssistantLifecycleBus.clearConversationRequests.collect {
            stopSpeech()
            viewModel.clearConversation()
        }
    }

    fun maximizeSystemVolume() {
        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxVolume, AudioManager.FLAG_SHOW_UI)
    }

    LaunchedEffect(uiState, autoSpeak, inOrbit) {
        val success = uiState as? GeminiUiState.Success
        if (success != null && viewModel.consumeAutomaticSpeech(success.id)) {
            if (!inOrbit) return@LaunchedEffect
            if (autoSpeak) speak(success.replyText, continueLive)
            else if (continueLive) continuationToken++
        }
        if (!autoSpeak || uiState is GeminiUiState.Idle) stopSpeech()
    }

    LaunchedEffect(inOrbit) { if (!inOrbit) stopSpeech() }
    val cerrar = { com.oficial.gemini.agent.AssistantLifecycleBus.requestClose(); Unit }
    GeminiAssistantTheme {
        when (currentScreen) {
            Screen.Chat -> AssistantDeck(deck, mandos, solicitud, cerrar) { mando ->
                ChatScreen(
                    viewModel = viewModel,
                    mando = mando,
                    manualVoiceInputMode = voiceInputMode,
                    automaticMode = automaticMode,
                    onEffectiveMode = { continueLive = it == VoiceInputMode.TRANSCRIBE_LIVE },
                    continuationToken = continuationToken,
                    speechActive = activeUtterance != null || pendingSpeech != null,
                    speaking = activeUtterance != null && utteranceStarted,
                    onOpenSettings = { currentScreen = Screen.Settings },
                    onSpeak = { text -> speak(text) },
                    onBeforeListen = { stopSpeech() }
                )
            }
            Screen.Settings -> SeCierraDeslizando({ currentScreen = Screen.Chat }) {
                SettingsScreen(
                    Ajustes(phoneView, automaticMode, voiceInputMode, preferPhone, autoSpeak, availableVoices.map(Voice::getName), selectedVoiceName,
                        speechRate, speechVolume, hasLocalApiKey, registrar),
                    CambiosDeAjustes(
                        // Lo que se guarda en las preferencias vuelve aquí por su aviso de cambio.
                        vista = { prefs.edit().putInt(WatchSettingsStore.KEY_PHONE_VIEW, it).apply() },
                        automatico = { prefs.edit().putBoolean(WatchSettingsStore.KEY_AUTOMATIC_MODE, it).apply() },
                        entrada = { prefs.edit().putString(WatchSettingsStore.KEY_VOICE_INPUT_MODE, it.storedValue).apply() },
                        porTelefono = viewModel::setPreferPhone,
                        leer = { prefs.edit().putBoolean(WatchSettingsStore.KEY_AUTO_SPEAK, it).apply() },
                        voz = { prefs.edit().putString(WatchSettingsStore.KEY_VOICE_NAME, it).apply() },
                        velocidad = { prefs.edit().putFloat(WatchSettingsStore.KEY_SPEECH_RATE, it).apply() },
                        volumen = { prefs.edit().putFloat(WatchSettingsStore.KEY_SPEECH_VOLUME, it).apply() },
                        probar = { speak(tr("Así sonará mi voz al leer tus respuestas.")) },
                        alMaximo = { maximizeSystemVolume() },
                        clave = { nueva ->
                            viewModel.saveApiKey(nueva).exceptionOrNull()?.let { viewModel.showError(it.localizedMessage ?: "No se pudo guardar la clave.") }
                        },
                        borrarClave = viewModel::clearApiKey,
                        idioma = settingsStore::saveLanguage,
                        registrar = { registrar = it; diagnosticos.setConversationEnabled(it) },
                        borrarRegistros = { diagnosticos.clear() },
                        volver = { currentScreen = Screen.Chat }
                    )
                )
            }
        }
    }
}

@Composable
private fun ChatScreen(
    viewModel: GeminiViewModel,
    mando: Mando,
    manualVoiceInputMode: VoiceInputMode,
    automaticMode: Boolean,
    onEffectiveMode: (VoiceInputMode) -> Unit,
    continuationToken: Long,
    speechActive: Boolean,
    speaking: Boolean,
    onOpenSettings: () -> Unit,
    onSpeak: (String) -> Unit,
    onBeforeListen: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val chatHistory by viewModel.chatHistory.collectAsState()
    val context = LocalContext.current
    val connectivity = remember { ForegroundConnectivity(context) }
    val networkRevision by connectivity.revision.collectAsState()
    var voiceInputMode by remember { mutableStateOf(manualVoiceInputMode) }
    var autoChoice by remember { mutableStateOf<AutomaticChoice?>(null) }
    var choosingRoute by remember { mutableStateOf(false) }
    var routeJob by remember { mutableStateOf<Job?>(null) }
    var fallbackRequested by remember { mutableStateOf(false) }
    val view = LocalView.current
    var isListening by remember { mutableStateOf(false) }
    var voiceLevel by remember { mutableFloatStateOf(0f) }
    val captureScope = rememberCoroutineScope()
    val liveLease = remember { LiveLease(captureScope) }
    var captureJob by remember { mutableStateOf<Job?>(null) }
    var captureGeneration by remember { mutableLongStateOf(0L) }
    var restartJob by remember { mutableStateOf<Job?>(null) }
    val continuationGate = remember { LiveContinuationGate(continuationToken) }
    var systemDictationInFlight by rememberSaveable { mutableStateOf(false) }
    val autoStartGate = rememberSaveable(saver = Saver<DictationAutoStartGate, Boolean>(
        save = { it.returningFromDictation }, restore = { DictationAutoStartGate(it) }
    )) { DictationAutoStartGate() }
    var voiceCaptureStartedAt by remember { mutableLongStateOf(0L) }
    var interim by remember { mutableStateOf("") }
    var liveStatus by remember { mutableStateOf("Conectando…") }
    var systemDictationStartedAt by rememberSaveable { mutableLongStateOf(0L) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var chatResumed by remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var resumeGeneration by remember {
        mutableIntStateOf(
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) 1 else 0
        )
    }

    fun startVoiceCapture() {
        if (captureJob?.isActive == true) return
        val generation = ++captureGeneration
        viewModel.beginVoiceInput(voiceInputMode)
        onBeforeListen()
        Log.i(VOICE_LOG_TAG, "capture start")
        voiceCaptureStartedAt = SystemClock.elapsedRealtime()
        interim = ""
        liveStatus = "Activando…"
        isListening = true
        captureJob = captureScope.launch {
            runCatching {
                if (
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    throw VoiceCaptureException(
                        "Se necesita permiso de micrófono para escuchar tu instrucción."
                    )
                }
                if (voiceInputMode == VoiceInputMode.TRANSCRIBE_LIVE) {
                    val text = LiveTranscriber.transcribe(context, lease = liveLease,
                        onStage = { event, millis ->
                            viewModel.recordVoiceTiming(event, millis)
                            captureScope.launch {
                                if (generation != captureGeneration) return@launch
                                if (event == "live_connection_ready") autoChoice?.let { connectivity.recordSetup(it, millis) }
                                if (event == "microphone_ready") view.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
                                liveStatus = when(event) {
                                "microphone_ready" -> "Escuchando"
                                "live_capture_complete" -> "Transcribiendo…"
                                else -> liveStatus
                            } }
                        },
                        onLevel = { level -> captureScope.launch { if (generation == captureGeneration) voiceLevel = level } },
                        preview = { part -> captureScope.launch {
                            if (generation == captureGeneration && isListening) interim = part
                        } },
                        phoneNode = if (automaticMode) autoChoice?.phoneNode else null)
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    if (generation != captureGeneration) throw CancellationException()
                    viewModel.sendMessage(text)
                    null
                } else VoiceRecorder.captureUntilSilence(onReady = {
                    viewModel.recordVoiceTiming("microphone_ready", SystemClock.elapsedRealtime() - voiceCaptureStartedAt)
                }) { level ->
                    captureScope.launch { voiceLevel = level }
                }
            }
                .onSuccess { wav ->
                    if (generation != captureGeneration) return@onSuccess
                    viewModel.recordVoiceTiming("capture_complete", SystemClock.elapsedRealtime() - voiceCaptureStartedAt)
                    if (wav == null) return@onSuccess
                    Log.i(
                        VOICE_LOG_TAG,
                        "capture complete bytes=${wav.size} " +
                            "captureMs=${SystemClock.elapsedRealtime() - voiceCaptureStartedAt}"
                    )
                    viewModel.sendAudioMessage(wav)
                }
                .onFailure { error ->
                    if (error !is CancellationException && generation == captureGeneration) {
                        if (automaticMode && voiceInputMode == VoiceInputMode.TRANSCRIBE_LIVE &&
                            error is com.oficial.gemini.core.network.LiveFailure) {
                            autoChoice?.let { connectivity.failed(it, error) }
                            fallbackRequested = true
                        }
                        Log.w(
                            VOICE_LOG_TAG,
                            "capture failed type=${error.javaClass.simpleName}",
                            error
                        )
                        viewModel.showError(
                            error.localizedMessage ?: "No se pudo capturar la instrucción de voz."
                        )
                    }
                }
            if (generation == captureGeneration) {
                isListening = false
                voiceLevel = 0f
                captureJob = null
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { liveLease.stop(); connectivity.stop(); captureGeneration++; routeJob?.cancel(); restartJob?.cancel(); captureJob?.cancel() }
    }

    DisposableEffect(chatResumed, automaticMode, manualVoiceInputMode) {
        if (chatResumed && (automaticMode || manualVoiceInputMode == VoiceInputMode.TRANSCRIBE_LIVE)) connectivity.start()
        onDispose { connectivity.stop() }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    liveLease.resume()
                    chatResumed = true
                    resumeGeneration += 1
                    Log.i(VOICE_LOG_TAG, "chat resumed generation=$resumeGeneration")
                }
                Lifecycle.Event.ON_PAUSE -> {
                    liveLease.stop()
                    chatResumed = false
                    captureGeneration++
                    routeJob?.cancel()
                    fallbackRequested = false
                    restartJob?.cancel()
                    captureJob?.cancel()
                    captureJob = null
                    isListening = false
                    voiceLevel = 0f
                    Log.i(VOICE_LOG_TAG, "chat paused; capture cancelled")
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val keepAwake = chatResumed && !systemDictationInFlight && (choosingRoute || isListening || uiState is GeminiUiState.Loading || speechActive)
    DisposableEffect(view, keepAwake) {
        view.keepScreenOn = keepAwake
        onDispose {
            if (keepAwake) view.keepScreenOn = false
        }
    }

    val systemDictationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        systemDictationInFlight = false
        val dictationMillis = (SystemClock.elapsedRealtime() - systemDictationStartedAt)
            .coerceAtLeast(0L)
        if (result.resultCode == Activity.RESULT_OK) {
            val recognizedText = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (recognizedText.isNotEmpty()) {
                Log.i(
                    VOICE_LOG_TAG,
                    "system dictation returned characters=${recognizedText.length} " +
                        "dictationMs=$dictationMillis"
                )
                viewModel.sendMessage(recognizedText)
                viewModel.recordVoiceTiming("dictation_completed", dictationMillis)
            } else {
                viewModel.showError(
                    "El dictado terminó sin texto. Toca la órbita para intentar otra vez."
                )
            }
        } else {
            Log.i(
                VOICE_LOG_TAG,
                "system dictation cancelled resultCode=${result.resultCode} " +
                    "dictationMs=$dictationMillis"
            )
        }
    }

    fun startSystemDictation() {
        if (systemDictationInFlight || !chatResumed) return
        viewModel.beginVoiceInput(voiceInputMode)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Idioma.etiqueta)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, Idioma.etiqueta)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            if (automaticMode && autoChoice?.generation == GenerationRoute.OFFLINE)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS,
                300L
            )
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                550L
            )
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
                850L
            )
            putExtra(RecognizerIntent.EXTRA_PROMPT, tr("¿Qué necesitas?"))
        }
        try {
            systemDictationInFlight = true
            systemDictationStartedAt = SystemClock.elapsedRealtime()
            // La pantalla del sistema provoca ON_PAUSE/ON_RESUME. Esta marca evita
            // que el regreso vuelva a abrir Gboard en un bucle.
            autoStartGate.launched()
            Log.i(VOICE_LOG_TAG, "system dictation start")
            systemDictationLauncher.launch(intent)
        } catch (error: ActivityNotFoundException) {
            systemDictationInFlight = false
            autoStartGate.launchFailed()
            Log.w(VOICE_LOG_TAG, "system dictation unavailable", error)
            viewModel.showError("Este reloj no tiene un servicio de dictado compatible.")
        }
    }

    val microphonePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceCapture()
        } else {
            viewModel.showError("Se necesita permiso de micrófono para escuchar tu instrucción.")
        }
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            viewModel.showError(
                "Sin permiso de Contactos sólo puedo llamar o escribir usando un número."
            )
        }
    }

    LaunchedEffect(Unit) {
        PermissionRequestBus.contactPermissionRequests.collect {
            if (
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
            }
        }
    }

    fun requestListen(restarting: Boolean = false) {
        if (!chatResumed || (!restarting && uiState is GeminiUiState.Loading) || isListening || systemDictationInFlight || choosingRoute) return
        onBeforeListen()
        choosingRoute = true
        val generation = captureGeneration
        routeJob = captureScope.launch {
          try {
            if (automaticMode) {
                val choice = connectivity.choose()
                if (generation != captureGeneration) return@launch
                autoChoice = choice
                voiceInputMode = choice.mode
                viewModel.automaticGenerationRoute = choice.generation
            } else {
                voiceInputMode = manualVoiceInputMode
                autoChoice = null
                viewModel.automaticGenerationRoute = null
            }
            onEffectiveMode(voiceInputMode)
            if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@launch
            when (voiceInputMode) {
            VoiceInputMode.FAST_SYSTEM -> startSystemDictation()
            VoiceInputMode.HANDS_FREE, VoiceInputMode.TRANSCRIBE_LIVE -> {
                if (
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    startVoiceCapture()
                } else {
                    // Al cerrarse el aviso del permiso vuelve ON_RESUME: sin esta marca, negarlo lo pediría otra vez sin parar.
                    autoStartGate.launched()
                    microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
            }
          } finally { choosingRoute = false }
        }
    }

    fun restartLiveInput() {
        if (!chatResumed || systemDictationInFlight || restartJob?.isActive == true) return
        onBeforeListen()
        viewModel.cancelForNewInput()
        val previous = captureJob
        captureGeneration++
        routeJob?.cancel()
        choosingRoute = false
        previous?.cancel()
        restartJob = captureScope.launch {
            previous?.join() // Wait until the old microphone and socket are actually released.
            captureJob = null
            isListening = false
            voiceLevel = 0f
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                requestListen(restarting = true)
            }
        }
    }

    LaunchedEffect(continuationToken) {
        if (continuationGate.consume(continuationToken, voiceInputMode == VoiceInputMode.TRANSCRIBE_LIVE,
                chatResumed, isListening || uiState is GeminiUiState.Loading || speechActive || restartJob?.isActive == true)) {
            // Only a short speaker-tail guard, never a background listening timer.
            kotlinx.coroutines.delay(150)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) requestListen()
        }
    }

    // Solo al volver a la esfera: cambiar el modo desde el teléfono no debe encender el micrófono del reloj.
    LaunchedEffect(resumeGeneration) {
        if (resumeGeneration <= 0) return@LaunchedEffect
        // Wait for the first rendered frame, not a fixed 450 ms on every resume.
        withFrameNanos { }
        // A settings update while Gboard covers us must not consume the return guard.
        if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@LaunchedEffect
        if (!autoStartGate.shouldStartOnResume()) {
            Log.i(VOICE_LOG_TAG, "automatic start suppressed after system dictation")
            return@LaunchedEffect
        }
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            requestListen()
        }
    }

    LaunchedEffect(fallbackRequested, isListening) {
        if (fallbackRequested && !isListening && chatResumed && !systemDictationInFlight && !choosingRoute) {
            fallbackRequested = false
            choosingRoute = true
            val generation = captureGeneration
            // En su propia corrutina: apagar la marca, que es clave de este efecto, lo cancelaría mientras se elige la vía.
            routeJob = captureScope.launch {
                try {
                    val choice = connectivity.choose()
                    if (generation != captureGeneration || !lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@launch
                    autoChoice = choice.copy(mode = VoiceInputMode.FAST_SYSTEM)
                    viewModel.automaticGenerationRoute = choice.generation
                    voiceInputMode = VoiceInputMode.FAST_SYSTEM
                    onEffectiveMode(voiceInputMode)
                    startSystemDictation() // A fresh dictation, never replay the failed audio or action.
                } finally { choosingRoute = false }
            }
        }
    }
    LaunchedEffect(networkRevision) {
        // Refresh the next-turn choice without interrupting speech, Gboard, TTS or an action.
        if (automaticMode && chatResumed && !isListening && !systemDictationInFlight && !choosingRoute &&
            uiState !is GeminiUiState.Loading && !speechActive) {
            val choice = connectivity.choose()
            if (!isListening && !choosingRoute && !systemDictationInFlight && chatResumed &&
                uiState !is GeminiUiState.Loading && !speechActive) {
                autoChoice = choice
                voiceInputMode = choice.mode
                viewModel.automaticGenerationRoute = choice.generation
                onEffectiveMode(voiceInputMode)
            }
        }
    }

    val preview by viewModel.preview.collectAsState()
    val configured by viewModel.configured.collectAsState()
    val activeModel by viewModel.activeModel.collectAsState()
    val latest = chatHistory.lastOrNull()
    val loading = uiState is GeminiUiState.Loading
    val lastPrompt = chatHistory.lastOrNull { it.isUser }?.text.orEmpty()
    val command = remember(lastPrompt) { runCatching { com.oficial.gemini.agent.FastCommandRouter.recognize(lastPrompt) }.getOrNull() }
    val media = latest?.modelUsed == "local" && command?.toolName in setOf("control_media", "poweramp_playlist")
    val offline = automaticMode && autoChoice?.generation == GenerationRoute.OFFLINE
    val error = (uiState as? GeminiUiState.Error)?.message
    val cara = caraPrivado(Momento(
        ultimo = latest, modelo = if (offline) tr("Comandos locales") else modelTitle(configured), error = error,
        escuchando = isListening, eligiendo = choosingRoute, parcial = interim,
        aviso = if (voiceInputMode == VoiceInputMode.TRANSCRIBE_LIVE) liveStatus else "Escuchando",
        pensando = loading, activo = activeModel?.let(::modelTitle), previa = preview, hablando = speaking,
        musica = media && !(isListening && interim.isNotEmpty()) && !loading))
    fun shortcut(prompt: String) {
        if (loading || systemDictationInFlight || !chatResumed || choosingRoute) return
        onBeforeListen()
        captureGeneration++
        captureJob?.cancel()
        captureJob = null
        isListening = false
        voiceLevel = 0f
        interim = ""
        viewModel.sendMessage(prompt)
    }
    var rotation by remember { mutableFloatStateOf(0f) }
    var lastRotary by remember { mutableLongStateOf(0L) }
    val listState = rememberLazyListState()
    LaunchedEffect(latest?.id, loading, isListening, error != null) { listState.scrollToItem(0) }
    val enReloj = command?.arguments?.optString("device") == "watch"
    fun leer(text: String) {
        onBeforeListen()
        captureGeneration++
        captureJob?.cancel()
        isListening = false
        onSpeak(text)
    }
    PantallaPrivado(
        cara, chatHistory.asReversed(), mando,
        visible = shouldAnimateVoiceOrb(chatResumed, systemDictationInFlight),
        puedeHablar = chatResumed && !systemDictationInFlight && (voiceInputMode == VoiceInputMode.TRANSCRIBE_LIVE || (!loading && !isListening)),
        ocupado = loading,
        // Al leer una respuesta no hay medida del volumen: se imita el compás de la voz.
        voz = { if (speaking) SystemClock.uptimeMillis().let { t -> .35f + .3f * kotlin.math.abs(kotlin.math.sin(t / 190f) * kotlin.math.sin(t / 83f)) } else voiceLevel },
        acciones = AccionesPrivado(
            hablar = { if (voiceInputMode == VoiceInputMode.TRANSCRIBE_LIVE) restartLiveInput() else requestListen() },
            borrar = viewModel::clearConversation, leer = ::leer, ajustes = onOpenSettings,
            musica = { orden -> shortcut(orden + when {
                enReloj -> tr(" en mi reloj")
                command?.toolName == "poweramp_playlist" || command?.arguments?.optString("player") == "poweramp" -> tr(" en Poweramp")
                else -> tr(" en mi teléfono")
            }) },
            volumen = { giro ->
                val now = SystemClock.elapsedRealtime()
                if (now - lastRotary > 600L) { rotation = 0f; lastRotary = now - 500L }
                rotation += giro
                if (kotlin.math.abs(rotation) >= 12f && now - lastRotary > 420L) {
                    shortcut((if (rotation > 0) tr("sube el volumen") else tr("baja el volumen")) + if (enReloj) tr(" en mi reloj") else tr(" en mi teléfono"))
                    rotation = 0f
                    lastRotary = now
                }
            }
        ),
        lista = listState
    )
}

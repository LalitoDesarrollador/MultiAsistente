package com.oficial.gemini.presentation

import android.content.Context
import android.net.*
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.oficial.gemini.core.network.hasValidatedInternet
import com.oficial.gemini.core.network.LiveFailure
import com.oficial.gemini.core.security.ApiKeyStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Only alive while the chat is resumed. Network callbacks, not a permanent service/wakelock. */
internal class ForegroundConnectivity(context: Context) {
    private val context = context.applicationContext
    private val manager = context.getSystemService(ConnectivityManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val diagnostics = DiagnosticStore(context)
    private var scope: CoroutineScope? = null
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var wifi: ConnectivityManager.NetworkCallback? = null
    private var phone = PhoneInternet()
    private var phoneAt = 0L
    private var probing: Deferred<PhoneInternet>? = null
    private var lastRoute: Pair<String, GenerationRoute>? = null
    private var watchBlockedUntil = 0L
    private var phoneBlockedUntil = 0L
    private val watchLatency = LiveLatency()
    fun recordSetup(choice: AutomaticChoice, millis: Long) {
        if (choice.phoneNode == null && watchLatency.slow(millis)) {
            watchBlockedUntil = SystemClock.elapsedRealtime() + 30_000
            diagnostics.record("auto_slow_setup", mapOf("ms" to millis))
        }
    }
    private var wifiAttempted = false
    private val _revision = MutableStateFlow(0L)
    val revision = _revision.asStateFlow()
    val watchOnline get() = hasValidatedInternet(context)
    private val wifiTimeout = Runnable { releaseWifi() }

    fun start() {
        if (scope != null) return
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val listener = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { handler.post { changed() } }
            override fun onLost(network: Network) { handler.post { changed() } }
        }
        callback = listener
        runCatching { manager.registerDefaultNetworkCallback(listener) }
            .onFailure { diagnostics.record("auto_network_observer_unavailable") }
        changed()
        // Phone recovery checks only when no watch internet, only while this foreground owner exists.
        scope?.launch {
            while (isActive) {
                if (!watchOnline) { refreshPhone(); _revision.value++ }
                delay(30_000)
            }
        }
        diagnostics.record("auto_connectivity_started")
    }
    private fun changed() {
        if (scope == null) return
        if (!watchOnline) requestWifi()
        _revision.value++
    }
    private fun requestWifi() {
        if (wifiAttempted) return
        wifiAttempted = true
        val request = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) handler.post {
                    if (wifi === this) handler.removeCallbacks(wifiTimeout)
                }
            }
            override fun onAvailable(network: Network) { handler.post {
                if (scope != null) { diagnostics.record("auto_wifi_available"); _revision.value++ }
            } }
        }
        wifi = request
        runCatching {
            manager.requestNetwork(NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), request)
            // Never keep a failed request scanning all day. A connected lease lasts until leaving chat.
            handler.postDelayed(wifiTimeout, 12_000)
            diagnostics.record("auto_wifi_requested")
        }.onFailure { releaseWifi(); diagnostics.record("auto_wifi_request_unavailable") }
    }
    private fun releaseWifi() {
        handler.removeCallbacks(wifiTimeout)
        wifi?.let { runCatching { manager.unregisterNetworkCallback(it) } }
        wifi = null
    }
    private suspend fun refreshPhone(): PhoneInternet {
        if (phoneAt > 0 && SystemClock.elapsedRealtime() - phoneAt < 5_000) return phone
        probing?.let { return it.await() }
        val owner = scope ?: return PhoneInternet()
        val task = owner.async {
            try { probePhoneInternet(context) }
            catch (error: CancellationException) { throw error }
            catch (_: Exception) { PhoneInternet() }
        }
        probing = task
        try {
            phone = task.await()
            phoneAt = SystemClock.elapsedRealtime()
            diagnostics.record("auto_phone_health", mapOf("online" to phone.online, "available" to (phone.node != null)))
            return phone
        } finally { if (probing === task) probing = null }
    }
    suspend fun choose(): AutomaticChoice {
        val now = SystemClock.elapsedRealtime()
        val key = runCatching { ApiKeyStore(context).hasKey() }.getOrDefault(false)
        if (!watchOnline || !key || now < watchBlockedUntil) refreshPhone()
        val freshPhone = if (SystemClock.elapsedRealtime() - phoneAt < 35_000) phone else PhoneInternet()
        return AutomaticInputPolicy.choose(watchOnline, key, freshPhone, now >= watchBlockedUntil || (watchLatency.preferAlternative && !(freshPhone.live && freshPhone.online && freshPhone.hasKey && freshPhone.node != null && now >= phoneBlockedUntil)), now >= phoneBlockedUntil)
            .also {
                // La red avisa con cada cambio de señal: solo se apunta cuando cambia la decisión.
                val route = it.reason to it.generation
                if (route != lastRoute) { lastRoute = route; diagnostics.record("auto_route_selected", mapOf("reason" to it.reason, "generation" to it.generation.name)) }
            }
    }
    fun failed(choice: AutomaticChoice, error: Throwable) {
        watchLatency.reset()
        val kind = (error as? LiveFailure)?.kind ?: "connection"
        val wait = when(kind) { "credentials", "protocol" -> 300_000L; "quota" -> 60_000L; else -> 30_000L }
        if (choice.phoneNode == null) watchBlockedUntil = SystemClock.elapsedRealtime() + wait
        else phoneBlockedUntil = SystemClock.elapsedRealtime() + wait
        if (kind == "quota" || kind == "service") {
            watchBlockedUntil = SystemClock.elapsedRealtime() + wait
            phoneBlockedUntil = watchBlockedUntil
        }
        diagnostics.record("auto_live_fallback", mapOf("kind" to kind, "cooldownMs" to wait))
        _revision.value++
    }
    fun stop() {
        if (scope == null && callback == null && wifi == null) return
        scope?.cancel()
        scope = null
        probing = null
        callback?.let { runCatching { manager.unregisterNetworkCallback(it) } }
        callback = null
        releaseWifi()
        wifiAttempted = false
        diagnostics.record("auto_connectivity_stopped")
    }
}

internal class LiveLatency {
    private var count = 0
    val preferAlternative get() = count >= 2
    fun slow(ms: Long): Boolean {
        count = if (ms >= 2400L) count + 1 else 0
        return preferAlternative
    }
    fun reset() { count = 0 }
}

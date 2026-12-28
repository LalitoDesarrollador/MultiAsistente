package com.oficial.gemini.companion

import android.content.Context
import android.net.Uri
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.oficial.gemini.core.proxy.CompanionProtocol
import com.oficial.gemini.core.proxy.PendingSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Lleva [AjustesReloj] de la pantalla a la memoria del teléfono y al reloj. Cada cambio viaja como dato del sistema, que lo entrega aunque
 * el reloj esté lejos. Todo ocurre en el hilo principal.
 */
class EnlaceAjustes(context: Context, private val cliente: WatchCompanionClient, private val alRechazar: (String) -> Unit) : DataClient.OnDataChangedListener {
    private val memoria = context.applicationContext.getSharedPreferences("ajustes_reloj", Context.MODE_PRIVATE)
    private val registro = PhoneDiagnosticStore(context)
    private val datos = Wearable.getDataClient(context.applicationContext)
    // No depende de la pantalla: un envío en curso termina aunque se cierre la app.
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val turno = Mutex()
    private val estado = MutableStateFlow(
        AjustesReloj(
            conocidos = memoria.getString(CONOCIDOS, null)?.let { runCatching { JSONObject(it) }.getOrNull() },
            pendientes = PendingSettings.fromJson(memoria.getString(PENDIENTES, null))
        )
    )
    val ajustes: StateFlow<AjustesReloj> = estado.asStateFlow()

    fun escuchar() { datos.addListener(this) }
    fun callar() { datos.removeListener(this) }

    fun tocar(clave: String, valor: Any) {
        guardar(estado.value.tocar(clave, valor, System.currentTimeMillis()))
        enviar()
    }

    /** Al abrir: primero lo que el reloj contestó con la app cerrada; lo que siga sin confirmar se envía otra vez. */
    suspend fun ponerAlDia() {
        intentar("applied_read") {
            val leidos = withTimeout(5_000) { datos.getDataItems(uri(CompanionProtocol.SETTINGS_APPLIED_PATH)).await() }
            try { leidos.mapNotNull { it.data } } finally { leidos.release() }
        }?.forEach(::recibir)
        if (!estado.value.pendientes.isEmpty) enviar(otraVez = true)
    }

    suspend fun cargar() {
        repeat(2) {
            val alPedir = estado.value
            val leido = cliente.loadSettings()
            estado.value.cargado(leido, alPedir)?.let { guardar(it); return }
        }
    }

    /** Ajustes que el reloj devolvió junto a otra respuesta. */
    suspend fun recibidos(leido: JSONObject, alPedir: AjustesReloj) {
        val nuevo = estado.value.cargado(leido, alPedir)
        if (nuevo != null) guardar(nuevo) else intentar("settings_reload") { cargar() }
    }

    /** Espera a que no quede nada por confirmar. Null si el reloj no contestó a tiempo. */
    suspend fun confirmado(plazoMs: Long): AjustesReloj? = withTimeoutOrNull(plazoMs) { estado.first { it.pendientes.isEmpty } }

    override fun onDataChanged(eventos: DataEventBuffer) {
        eventos.filter { it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.path == CompanionProtocol.SETTINGS_APPLIED_PATH }
            .mapNotNull { it.dataItem.data }.forEach(::recibir)
    }

    private fun recibir(bytes: ByteArray) {
        val respuesta = runCatching { JSONObject(String(bytes)) }.getOrNull() ?: return
        val antes = estado.value
        val error = if (respuesta.isNull(CompanionProtocol.FIELD_ERROR)) null else respuesta.optString(CompanionProtocol.FIELD_ERROR).takeIf(String::isNotBlank)
        val ahora = antes.aplicado(respuesta.optLong(CompanionProtocol.FIELD_ID), error)
        if (ahora === antes) return
        registro.record(if (error == null) "watch_settings_confirmed" else "watch_settings_rejected")
        guardar(ahora)
        enviar()
        // Con otro idioma el reloj tiene otras voces.
        if (error == null && ahora.pendientes.isEmpty && CompanionProtocol.SETTING_LANGUAGE in antes.pendientes.changes)
            ambito.launch { intentar("settings_reload") { cargar() } }
        if (error != null) {
            alRechazar(error)
            ambito.launch { intentar("settings_reload") { cargar() } }
        }
    }

    /**
     * Deja el dato del sistema como los pendientes de este momento: los envía o, si no queda ninguno, lo borra. Va de uno en uno y mira los
     * pendientes al llegarle el turno; así un borrado atrasado no se lleva un cambio nuevo.
     *
     * [otraVez] añade la hora: un dato idéntico al anterior no avisa al reloj, y uno que actualizó su app después no lo atendería nunca.
     */
    private fun enviar(otraVez: Boolean = false) {
        ambito.launch {
            turno.withLock {
                intentar("settings_send") {
                    withTimeout(5_000) {
                        val pendientes = estado.value.pendientes
                        if (pendientes.isEmpty) datos.deleteDataItems(uri(CompanionProtocol.SETTINGS_PENDING_PATH)).await()
                        else {
                            val texto = pendientes.toJson().let { if (otraVez) JSONObject(it).put("reenviado", System.currentTimeMillis()).toString() else it }
                            datos.putDataItem(PutDataRequest.create(CompanionProtocol.SETTINGS_PENDING_PATH).setData(texto.toByteArray()).setUrgent()).await()
                        }
                    }
                }
            }
        }
    }

    private fun guardar(nuevo: AjustesReloj) {
        estado.value = nuevo
        memoria.edit().putString(CONOCIDOS, nuevo.conocidos?.toString()).putString(PENDIENTES, nuevo.pendientes.toJson()).apply()
    }

    private suspend fun <T> intentar(que: String, accion: suspend () -> T): T? = try { accion() } catch (error: Exception) {
        if (error is CancellationException && error !is TimeoutCancellationException) throw error
        registro.record("watch_settings_link_failed", mapOf("step" to que, "type" to error.javaClass.simpleName))
        null
    }

    /** Sin nodo: el dato aplicado lo crea el reloj, no este teléfono. */
    private fun uri(path: String) = Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).path(path).build()

    private companion object {
        const val CONOCIDOS = "conocidos"
        const val PENDIENTES = "pendientes"
    }
}

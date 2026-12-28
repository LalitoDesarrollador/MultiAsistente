package com.oficial.gemini.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.api.ApiException
import com.oficial.gemini.AppTelefono
import com.oficial.gemini.PhoneApp
import com.oficial.gemini.PhoneAppCatalog
import com.oficial.gemini.companion.EnlaceAjustes
import com.oficial.gemini.companion.EstadoTelefono
import com.oficial.gemini.companion.PhoneDiagnosticStore
import com.oficial.gemini.companion.Puente
import com.oficial.gemini.companion.WatchCompanionClient
import com.oficial.gemini.companion.buildDiagnosticExport
import com.oficial.gemini.companion.nombreDelDiagnostico
import com.oficial.gemini.core.idioma.Idioma
import com.oficial.gemini.core.idioma.traducir
import com.oficial.gemini.core.network.GeminiModelCatalog
import com.oficial.gemini.core.proxy.CompanionProtocol
import com.oficial.gemini.core.security.ApiKeyStore
import com.oficial.gemini.media.PowerampCatalog
import com.oficial.gemini.media.PowerampException
import com.oficial.gemini.puente.Activacion
import com.oficial.gemini.puente.Activador
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** El estado de la app del teléfono y lo que hace cada botón. Sobrevive a los giros de pantalla. */
internal class AppViewModel(private val app: Application) : AndroidViewModel(app), Acciones {
    private val claves = ApiKeyStore(app)
    private val cliente = WatchCompanionClient(app)
    private val registro = PhoneDiagnosticStore(app)
    private val memoria = app.getSharedPreferences("interfaz", Context.MODE_PRIVATE)
    private val enlace = EnlaceAjustes(app, cliente) { avisar(it) }
    var estado by mutableStateOf(Estado(EstadoTelefono.version(app)))
        private set
    /** Nombre del archivo que hay que pedir a Android para guardar el informe ya preparado. */
    var archivoPorCrear by mutableStateOf<String?>(null)
    /** La última pestaña, para volver a ella también después de cerrar la app del todo. */
    var destino: Destino
        get() = Destino.entries.firstOrNull { it.name == memoria.getString("destino", null) } ?: Destino.INICIO
        set(valor) = memoria.edit().putString("destino", valor.name).apply()
    private var informe: String? = null
    private var comprobacion: Job? = null
    private var espera: Job? = null
    private var retirada: Job? = null

    init { viewModelScope.launch { enlace.ajustes.collect {
        poner { copy(ajustes = it.vistos) }
        // El idioma es uno para los dos: vale el último que se eligió, también si fue en el reloj.
        it.vistos?.language?.let { idioma -> if (idioma != Idioma.actual) AppTelefono.elegir(app, idioma) }
    } } }

    private inline fun poner(cambio: Estado.() -> Estado) { estado = estado.cambio() }

    fun alMostrar() { enlace.escuchar(); comprobar() }
    fun alOcultar() = enlace.callar()

    /** Sin sondeo: al abrir, al volver y con el botón. Lo que ya se sabía sigue a la vista mientras tanto. */
    private fun comprobar() {
        poner {
            copy(gemini = EstadoTelefono.instalada(app, EstadoTelefono.GEMINI), duet = EstadoTelefono.instalada(app, EstadoTelefono.DUET),
                microfono = EstadoTelefono.permitido(app, Manifest.permission.RECORD_AUDIO), contactos = EstadoTelefono.permitido(app, Manifest.permission.READ_CONTACTS),
                claveTelefono = claves.hasKey(), vinculado = Activador.vinculado(app), caduca = Activador.caduca(app))
        }
        memoria.edit().apply { if (estado.microfono) remove("negado:${Manifest.permission.RECORD_AUDIO}"); if (estado.contactos) remove("negado:${Manifest.permission.READ_CONTACTS}") }.apply()
        comprobacion?.cancel()
        comprobacion = viewModelScope.launch {
            launch {
                val puente = withContext(Dispatchers.IO) { EstadoTelefono.puente(app) }; poner { copy(puente = puente) }
                if (puente == Puente.ACTIVO) poner { copy(falloPuente = null) } else if (Activador.enCurso) activarPuente() // lo pidió el reloj o acaba de arrancar el teléfono
            }
            val reloj = mirarReloj()
            poner { copy(reloj = reloj) }
        }
    }

    private suspend fun mirarReloj(): Reloj {
        enlace.ponerAlDia()
        val hay = try { cliente.hayReloj() } catch (error: CancellationException) { throw error } catch (error: Exception) { return if (sinWear(error)) Reloj.SIN_WEAR else Reloj.LEJOS }
        if (!hay) return Reloj.LEJOS
        return try { enlace.cargar(); Reloj.LISTO } catch (error: CancellationException) { throw error } catch (_: Exception) { Reloj.SIN_RESPUESTA }
    }

    override fun buscarOtraVez() { poner { copy(reloj = Reloj.COMPROBANDO, puente = Puente.COMPROBANDO) }; comprobar() }

    override fun activarPuente() {
        if (estado.activando) return
        poner { copy(activando = true, falloPuente = null) }
        viewModelScope.launch {
            val fin = withContext(Dispatchers.IO) { runCatching { Activador.activar(app).get(Activador.PLAZO_S, TimeUnit.SECONDS) }.getOrDefault(Activacion.FALLO) }
            val puente = withContext(Dispatchers.IO) { EstadoTelefono.puente(app) }
            poner { copy(activando = false, puente = puente, vinculado = Activador.vinculado(app), falloPuente = fin.takeIf { puente != Puente.ACTIVO }) }
            if (puente == Puente.ACTIVO) avisar("Puente activo", hecho = true)
        }
    }

    override fun ajustar(clave: String, valor: Any) {
        enlace.tocar(clave, valor)
        espera?.cancel()
        espera = viewModelScope.launch {
            val aTiempo = enlace.confirmado(3_000)
            if (aTiempo == null) {
                avisar(if (enlace.ajustes.value.antiguo) "Actualiza la app del reloj para guardar cambios" else "Se guardará cuando vuelva el reloj")
                comprobar() // Quizá se alejó: Inicio no debe seguir diciendo que está enlazado.
            }
            // Si vuelve más tarde con la app abierta, también se dice. Un rechazo ya trae su propio aviso.
            if ((aTiempo ?: enlace.ajustes.first { it.pendientes.isEmpty }).error == null) avisar("Guardado en el reloj", hecho = true)
            if (aTiempo == null && estado.reloj != Reloj.LISTO) comprobar()
        }
    }

    override fun elegirIdioma(idioma: String) { AppTelefono.elegir(app, idioma); ajustar(CompanionProtocol.SETTING_LANGUAGE, idioma) }

    /** Si Android todavía enseñará el aviso del permiso; si no, solo queda la pantalla de ajustes. [explica] es shouldShowRequestPermissionRationale. */
    fun puedePreguntar(permiso: String, explica: Boolean): Boolean {
        // Android solo pide explicación tras una negativa. Si ya hubo una y ahora no la pide, es que fueron dos: no volverá a preguntar.
        if (explica) memoria.edit().putBoolean("negado:$permiso", true).apply()
        return explica || !memoria.getBoolean("negado:$permiso", false)
    }

    fun alResponderPermiso(dado: Boolean) {
        comprobar()
        avisar(if (dado) "Permiso concedido" else "Sin ese permiso. También puedes darlo en los ajustes de Android", hecho = dado)
    }

    override fun probarVoz() = tarea(Tarea.PROBAR) {
        val alDia = enlace.confirmado(2_000) != null
        cliente.previewWatchVoice()
        avisar(if (alDia) "Suena la voz en el reloj" else "Suena la voz en el reloj, aún sin tus últimos cambios")
    }

    override fun volumenAlMaximo() = tarea(Tarea.VOLUMEN) { cliente.maximizeWatchVolume(); avisar("Volumen del reloj al máximo", hecho = true) }

    override fun guardarClave(clave: String, alGuardar: () -> Unit) = tarea(Tarea.CLAVE) {
        try { withContext(Dispatchers.IO) { claves.save(clave) } } catch (error: CancellationException) { throw error } catch (_: Exception) {
            return@tarea avisar("No se pudo guardar la clave en el teléfono")
        }
        poner { copy(claveTelefono = true) }
        if (claveAlReloj(clave, "Se guardó en el teléfono, pero el reloj no lo confirmó.")) { alGuardar(); avisar("Clave guardada en el teléfono y el reloj", hecho = true) }
    }

    override fun borrarClave() = tarea(Tarea.CLAVE) {
        withContext(Dispatchers.IO) { claves.clear() }
        poner { copy(claveTelefono = false) }
        if (claveAlReloj(null, "Se borró del teléfono, pero el reloj no lo confirmó.")) avisar("Clave borrada del teléfono y del reloj", hecho = true)
    }

    /** La clave va por mensaje y nunca queda pendiente: si el reloj no está, se dice y hay que repetirlo. */
    private suspend fun claveAlReloj(clave: String?, siFalla: String): Boolean = try {
        val alPedir = enlace.ajustes.value
        enlace.recibidos(cliente.updateWatchApiKey(clave, clear = clave == null), alPedir)
        true
    } catch (error: CancellationException) { throw error } catch (error: Exception) {
        avisar("${traducir(siFalla)} ${traducir(explicar(error))}")
        comprobar() // Quizá sí lo hizo y se perdió la respuesta.
        false
    }

    override fun descubrirModelos() {
        if (estado.catalogo.cargando) return
        poner { copy(catalogo = catalogo.copy(cargando = true, error = "")) }
        viewModelScope.launch {
            try {
                val modelos = withContext(Dispatchers.IO) { GeminiModelCatalog.fetch(claves.load().orEmpty()) }
                poner { copy(catalogo = Lista(elementos = modelos), catalogoDeGoogle = true) }
            } catch (error: CancellationException) { throw error } catch (error: Exception) {
                poner { copy(catalogo = catalogo.copy(cargando = false, error = if (error is IOException) "No se pudo conectar con Google. Se conserva la lista anterior."
                    else error.localizedMessage ?: "No se pudo consultar el catálogo.")) }
            }
        }
    }

    override fun cargarPlaylists() {
        if (estado.playlists.cargando) return
        poner { copy(playlists = playlists.copy(cargando = true, error = "")) }
        viewModelScope.launch {
            val lista = try { Lista(elementos = withContext(Dispatchers.IO) { PowerampCatalog.load(app) }) } catch (error: CancellationException) { throw error } catch (error: Exception) {
                Lista(error = (error as? PowerampException)?.message ?: "No se pudo leer el catálogo. Abre Poweramp, revisa su biblioteca y vuelve a actualizar.")
            }
            poner { copy(playlists = lista) }
        }
    }

    override fun cargarApps() {
        if (estado.apps.cargando) return
        poner { copy(apps = apps.copy(cargando = true, error = "")) }
        viewModelScope.launch {
            try {
                val (lista, preferidas) = withContext(Dispatchers.IO) { PhoneAppCatalog.load(app).let { it to PhoneAppCatalog.preferred(app, it) } }
                poner { copy(apps = Lista(elementos = lista), preferidas = preferidas) }
            } catch (error: CancellationException) { throw error } catch (_: Exception) {
                poner { copy(apps = apps.copy(cargando = false, error = "No se pudo consultar la lista. Pulsa Actualizar.")) }
            }
        }
    }

    override fun preferir(app: PhoneApp) {
        PhoneAppCatalog.prefer(this.app, app)
        poner { copy(preferidas = PhoneAppCatalog.preferred(this@AppViewModel.app, apps.elementos)) }
        avisar("«${app.label}» abrirá esta", hecho = true)
    }

    override fun exportar() = tarea(Tarea.EXPORTAR) {
        val delReloj = cliente.loadDiagnostics(); val ahora = System.currentTimeMillis()
        informe = buildDiagnosticExport(estado.version, registro.entries(), delReloj, ahora)
        archivoPorCrear = nombreDelDiagnostico(ahora)
    }

    fun guardarInforme(destino: Uri?) {
        val texto = informe
        informe = null
        if (destino == null) return
        viewModelScope.launch {
            val guardado = withContext(Dispatchers.IO) {
                runCatching { app.contentResolver.openOutputStream(destino)!!.bufferedWriter().use { it.write(texto!!) } }.isSuccess.also {
                    // Android ya creó el archivo: vacío o a medias parecería un informe.
                    if (!it) runCatching { DocumentsContract.deleteDocument(app.contentResolver, destino) }
                }
            }
            if (guardado) registro.record("diagnostics_exported")
            avisar(if (guardado) "Diagnóstico exportado" else if (texto == null) "Android cerró la app y el informe se perdió. Expórtalo otra vez" else "No se pudo guardar el archivo", hecho = guardado)
        }
    }

    override fun borrarRegistro() { registro.clear(); avisar("Registro del teléfono borrado", hecho = true) }

    /** Una orden al reloj a la vez. Si falla, lo explica. */
    private fun tarea(cual: Tarea, accion: suspend () -> Unit) {
        if (estado.tarea != null) return
        poner { copy(tarea = cual) }
        viewModelScope.launch {
            try { accion() } catch (error: CancellationException) { throw error } catch (error: Exception) { avisar(explicar(error)) } finally { poner { copy(tarea = null) } }
        }
    }

    private fun avisar(texto: String, hecho: Boolean = false) {
        poner { copy(aviso = Aviso(texto, hecho)) }
        retirada?.cancel()
        retirada = viewModelScope.launch {
            val base = 1_700 + (texto.length - 25).coerceAtLeast(0) * 60
            delay(app.getSystemService(AccessibilityManager::class.java).getRecommendedTimeoutMillis(base, AccessibilityManager.FLAG_CONTENT_TEXT).toLong())
            poner { copy(aviso = null) }
        }
    }
}

private fun sinWear(error: Throwable) = error is ApiException && (error.statusCode == ConnectionResult.API_UNAVAILABLE || "API_UNAVAILABLE" in error.message.orEmpty())

private fun explicar(error: Throwable): String = when {
    sinWear(error) -> "Este teléfono no tiene conexión con Wear OS. Comprueba la vinculación del reloj."
    error is ApiException -> "No pude hablar con el reloj. Acércalo y prueba otra vez."
    else -> error.localizedMessage ?: "Algo falló. Prueba otra vez."
}

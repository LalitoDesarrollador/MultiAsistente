package com.oficial.gemini.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.oficial.gemini.core.idioma.tr
import com.oficial.gemini.core.idioma.traducir
import com.oficial.gemini.home.GoogleHomeActivity
import kotlin.math.min
import kotlin.math.roundToInt

/** La app conectada a sus datos: aquí solo queda lo que necesita la actividad (permisos, archivos y otras pantallas). */
@Composable
internal fun AppDelTelefono(modelo: AppViewModel) {
    val actividad = LocalActivity.current!!
    var destino by rememberSaveable { mutableStateOf(modelo.destino) }
    var hoja by rememberSaveable { mutableStateOf<Hoja?>(null) }
    val permisos = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), modelo::alResponderPermiso)
    val archivos = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain"), modelo::guardarInforme)
    LaunchedEffect(modelo.archivoPorCrear) { modelo.archivoPorCrear?.let { modelo.archivoPorCrear = null; archivos.launch(it) } }
    val acciones = remember(modelo) {
        object : Acciones by modelo {
            override fun pedirPermiso(permiso: String) {
                if (modelo.puedePreguntar(permiso, actividad.shouldShowRequestPermissionRationale(permiso))) permisos.launch(permiso)
                else actividad.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", actividad.packageName, null)))
            }
            override fun abrirDesarrollador() {
                try { actividad.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) } catch (_: ActivityNotFoundException) { actividad.startActivity(Intent(Settings.ACTION_SETTINGS)) }
            }
            override fun verDispositivos() = actividad.startActivity(Intent(actividad, GoogleHomeActivity::class.java))
        }
    }
    App(modelo.estado, acciones, destino, { destino = it; modelo.destino = it }, hoja) {
        // La app se vincula desde la laptop con esta hoja abierta: al cerrarla toca mirar si ya funciona.
        if (hoja == Hoja.PUENTE && it == null) modelo.buscarOtraVez()
        hoja = it
    }
}

/** Toda la interfaz a partir de su estado. [baja] la abre ya desplazada, en dp: lo usa la galería. */
@Composable
internal fun App(e: Estado, acciones: Acciones, destino: Destino, alIr: (Destino) -> Unit, hoja: Hoja?, baja: Int = 0, alAbrir: (Hoja?) -> Unit) {
    var borrarRegistro by rememberSaveable { mutableStateOf(false) }
    val acento = when (destino) { Destino.INICIO -> Tinta.Menta; Destino.PRIVADO -> Tinta.Lima; else -> Tinta.Neutro }
    CompositionLocalProvider(LocalPaleta provides Paleta(acento)) {
        Column(Modifier.fillMaxSize().background(Tinta.Fondo)) {
            Box(Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
                key(destino) {
                    val inicial = with(LocalDensity.current) { baja.dp.roundToPx() }
                    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState(inicial)), Alignment.TopCenter) {
                        Box(Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp)) {
                            when (destino) {
                                Destino.INICIO -> PantallaInicio(e, acciones, alAbrir)
                                Destino.PRIVADO -> PantallaPrivado(e, acciones, alAbrir)
                                Destino.CASA -> PantallaCasa(acciones, alAbrir)
                                Destino.REGISTRO -> PantallaRegistro(e, acciones) { borrarRegistro = true }
                            }
                        }
                    }
                }
                if (hoja == null) AvisoBreve(e.aviso, Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 22.dp))
            }
            BarraInferior(destino, alIr)
        }
        if (hoja != null) Hojas(hoja, e, acciones) { alAbrir(null) }
        if (borrarRegistro) Confirmar(tr("¿Borrar el registro del teléfono?"), tr("Se perderán los tiempos y errores que ayudan a averiguar un fallo."), tr("Borrar"), acciones::borrarRegistro) { borrarRegistro = false }
    }
}

@Composable
private fun BarraInferior(destino: Destino, alIr: (Destino) -> Unit) = Row(Modifier.fillMaxWidth().background(Tinta.Barra)
    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal).union(WindowInsets(bottom = 18.dp)))
    .padding(start = 8.dp, end = 8.dp, top = 8.dp).selectableGroup()) {
    Destino.entries.forEach { d ->
        val si = d == destino
        Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).selectable(si, role = Role.Tab) { alIr(d) }, Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
            Box(Modifier.size(60.dp, 32.dp).background(if (si) Tinta.BarraElegida else Color.Transparent, RoundedCornerShape(16.dp)), Alignment.Center) {
                Dibujo(d.icono, 23.dp, if (!si) Tinta.BarraApagada else when (d) { Destino.INICIO -> Tinta.Menta; Destino.PRIVADO -> Tinta.Lima; else -> Color.White })
            }
            // Con la letra muy grande el nombre partiría en dos: hay un cuarto de pantalla para cada uno.
            val densidad = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(densidad.density, min(densidad.fontScale, 1.4f))) {
                Text(traducir(d.nombre), color = if (si) Color.White else Tinta.BarraApagada, maxLines = 1, style = Letra.Barra)
            }
        }
    }
}

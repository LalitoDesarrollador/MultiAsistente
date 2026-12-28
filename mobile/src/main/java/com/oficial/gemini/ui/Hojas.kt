package com.oficial.gemini.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.oficial.gemini.core.idioma.tr
import com.oficial.gemini.core.idioma.traducir
import com.oficial.gemini.puente.Activacion
import com.oficial.gemini.companion.Puente
import com.oficial.gemini.PhoneApp
import com.oficial.gemini.appNameKey
import com.oficial.gemini.core.network.GeminiCatalogModel
import com.oficial.gemini.core.proxy.CompanionProtocol
import com.oficial.gemini.media.playlistKey
import kotlinx.coroutines.launch

/** Hoja que sube desde abajo. El contenido se desplaza; «Listo» siempre queda a la vista. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HojaBase(titulo: String, aviso: Aviso?, alCerrar: () -> Unit, contenido: LazyListScope.() -> Unit) {
    val hoja = rememberModalBottomSheetState(skipPartiallyExpanded = true); val ambito = rememberCoroutineScope()
    ModalBottomSheet(alCerrar, sheetState = hoja, shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp), containerColor = Tinta.Hoja, contentColor = Tinta.Texto,
        scrimColor = Color(0xA6000000), dragHandle = null,
        contentWindowInsets = { WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Bottom).union(WindowInsets(bottom = 30.dp)) }) {
        CompositionLocalProvider(LocalPaleta provides LocalPaleta.current.enHoja()) {
            Box(Modifier.padding(start = 24.dp, end = 24.dp, top = 26.dp)) {
                Column {
                    LazyColumn(Modifier.weight(1f, fill = false)) {
                        item { Text(titulo, Modifier.padding(bottom = 10.dp).semantics { heading() }, style = Letra.Hoja) }
                        contenido()
                    }
                    BotonLleno(tr("Listo"), { ambito.launch { hoja.hide() }.invokeOnCompletion { alCerrar() } }, Modifier.fillMaxWidth().padding(top = 14.dp))
                }
                AvisoBreve(aviso, Modifier.align(Alignment.BottomCenter).padding(bottom = 66.dp))
            }
        }
    }
}

@Composable
internal fun Hojas(cual: Hoja, e: Estado, acciones: Acciones, alCerrar: () -> Unit) = when (cual) {
    Hoja.PUENTE -> HojaPuente(e, acciones, alCerrar)
    Hoja.VOZ -> HojaVoz(e, acciones, alCerrar)
    Hoja.MODELO -> HojaModelo(e, acciones, alCerrar)
    Hoja.CLAVE -> HojaClave(e, acciones, alCerrar)
    Hoja.CONSUMO -> HojaConsumo(e, alCerrar)
    Hoja.PLAYLISTS -> HojaPlaylists(e, acciones, alCerrar)
    Hoja.APPS -> HojaApps(e, acciones, alCerrar)
}

/** Lo que va entre ** se escribe en negrita. */
private fun conNegritas(texto: String) = buildAnnotatedString {
    texto.split("**").forEachIndexed { i, trozo -> if (i % 2 == 0) append(trozo) else withStyle(SpanStyle(fontFamily = Letra.Fuerte.fontFamily, fontWeight = FontWeight(640))) { append(trozo) } }
}

private fun LazyListScope.parrafo(texto: String, arriba: Int = 14) = item { Text(conNegritas(texto), Modifier.padding(top = arriba.dp), color = Tinta.Suave, style = Letra.Cuerpo) }

/** Filas con las esquinas de un [Grupo], pero creadas solo al verse: puede haber cientos. */
private fun <T> LazyListScope.grupo(elementos: List<T>, clave: (T) -> Any, fila: @Composable (T) -> Unit) {
    // Los datos vienen del reloj y de otras apps, y una clave repetida cerraría la pantalla.
    val unicos = elementos.distinctBy(clave)
    itemsIndexed(unicos, { _, x -> clave(x) }) { i, x ->
        val arriba = if (i == 0) 26.dp else 8.dp; val abajo = if (i == unicos.lastIndex) 26.dp else 8.dp
        Box(Modifier.padding(top = if (i == 0) 10.dp else 3.dp).clip(RoundedCornerShape(arriba, arriba, abajo, abajo))) { fila(x) }
    }
}

@Composable
private fun Campo(valor: String, alCambiar: (String) -> Unit, rotulo: String, secreto: Boolean = false) = OutlinedTextField(valor, alCambiar,
    Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 54.dp), label = { Text(rotulo, style = Letra.Nota) }, singleLine = true, shape = RoundedCornerShape(16.dp),
    textStyle = Letra.Cuerpo, colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = LocalPaleta.current.acento, focusedLabelColor = LocalPaleta.current.acento, cursorColor = LocalPaleta.current.acento,
        unfocusedBorderColor = Tinta.Borde, unfocusedLabelColor = Tinta.Suave),
    visualTransformation = if (secreto) PasswordVisualTransformation() else VisualTransformation.None,
    keyboardOptions = if (secreto) KeyboardOptions(keyboardType = KeyboardType.Password) else KeyboardOptions.Default)

@Composable
internal fun Confirmar(titulo: String, texto: String, boton: String, alConfirmar: () -> Unit, peligro: Boolean = true, alCerrar: () -> Unit) = AlertDialog(alCerrar,
    { TextButton({ alConfirmar(); alCerrar() }) { Text(boton, color = if (peligro) Tinta.Peligro else Tinta.Menta) } }, dismissButton = { TextButton(alCerrar) { Text(tr("Cancelar"), color = Tinta.Texto) } },
    title = { Text(titulo) }, text = { Text(texto, style = Letra.Cuerpo) })

private val pasos = listOf(
    "Conecta el teléfono a la laptop con el cable USB, con la Wi-Fi encendida.",
    "En la laptop, ejecuta **puente.ps1 -Vincular** o dile a Claude «vincula el puente».",
    "En el teléfono aparece «¿Permitir depuración?». Marca **Permitir siempre** y acepta.",
    "Después pregunta por tu red Wi-Fi. Marca otra vez **Permitir siempre** y acepta.",
    "Cuando diga «Listo» ya puedes quitar el cable.")

@Composable
private fun HojaPuente(e: Estado, acciones: Acciones, alCerrar: () -> Unit) = HojaBase(tr("Puente con el reloj"), e.aviso, alCerrar) {
    val vincular = !e.vinculado || e.falloPuente == Activacion.RECHAZADA
    item { Grupo { FilaDato(tr("Estado"), traducir(textoPuente(e).substringBefore(". ")), if (e.puente == Puente.ACTIVO) tr("Gemini y Duet te oyen por el reloj") else null) } }
    if (!vincular) {
        item { BotonLleno(if (e.activando) tr("Activando…") else if (e.puente == Puente.ACTIVO) tr("Ya está activo") else tr("Activar el puente"), acciones::activarPuente,
            Modifier.padding(top = 14.dp), activo = !e.activando && e.puente != Puente.ACTIVO, coral = true) }
        e.falloPuente?.let { fallo ->
            parrafo(traducir(explicar(fallo)))
            if (fallo == Activacion.SIN_PERMISO || fallo == Activacion.SIN_PUERTO) item { TextButton(acciones::abrirDesarrollador) { Text(tr("Opciones de desarrollador"), color = LocalPaleta.current.acento) } }
        }
        parrafo(tr("Se activa solo al reiniciar el teléfono, en cuanto lo desbloqueas y tiene Wi-Fi. Si no, lo hace cuando llamas desde el reloj. Reiniciar el reloj no lo apaga."))
        parrafo(tr("Para eso la app enciende unos segundos la depuración inalámbrica y la vuelve a apagar. No quites la depuración USB: sin ella el puente se cierra."))
        if (e.caduca) {
            parrafo(tr("**La vinculación caduca a los 7 días.** Para que no caduque, enciende en las opciones de desarrollador el ajuste que inhabilita el **tiempo de espera de autorización de ADB**. Vale también para las computadoras que ya autorizaste."))
            item { TextButton(acciones::abrirDesarrollador) { Text(tr("Opciones de desarrollador"), color = LocalPaleta.current.acento) } }
        }
        return@HojaBase
    }
    parrafo(tr("Hazlo una vez. Después se activará solo, también al reiniciar el teléfono."))
    itemsIndexed(pasos) { i, paso ->
        Row(Modifier.padding(top = if (i == 0) 14.dp else 9.dp).semantics(mergeDescendants = true) {}) {
            Text("${i + 1}.", Modifier.padding(end = 8.dp), style = Letra.Cuerpo)
            Text(conNegritas(traducir(paso)), style = Letra.Cuerpo)
        }
    }
    item { TextButton(acciones::abrirDesarrollador) { Text(tr("Opciones de desarrollador"), color = LocalPaleta.current.acento) } }
    parrafo(tr("Vincularla permite a esta app usar la depuración de este teléfono, igual que la laptop. Su clave se crea aquí y no sale del teléfono."))
}

@Composable
private fun HojaVoz(e: Estado, acciones: Acciones, alCerrar: () -> Unit) = HojaBase(tr("Voz de Privado"), e.aviso, alCerrar) {
    val a = e.ajustes ?: return@HojaBase parrafo(tr("El reloj aún no ha contestado."), 0)
    // Una voz elegida que ya no está en la lista se enseña igual: es la que el reloj tiene guardada.
    val voces = listOf("") + a.availableVoices + listOfNotNull(a.voiceName?.takeIf { it !in a.availableVoices })
    grupo(voces, { it }) { voz ->
        val i = a.availableVoices.indexOf(voz)
        Opcion(if (voz.isEmpty()) tr("La del sistema") else if (i >= 0) tr("Voz {0} del reloj", i + 1) else voz, voz.takeIf { i >= 0 }, voz == a.voiceName.orEmpty()) {
            acciones.ajustar(CompanionProtocol.SETTING_VOICE_NAME, voz)
        }
    }
    parrafo(if (a.availableVoices.isEmpty()) tr("Abre una vez la app del reloj para cargar sus voces.") else tr("La lista sale de las voces instaladas en el reloj."))
}

@Composable
private fun HojaModelo(e: Estado, acciones: Acciones, alCerrar: () -> Unit) {
    val elegido = e.ajustes?.manualModel.orEmpty()
    var manual by rememberSaveable(elegido.isNotBlank()) { mutableStateOf(elegido.isNotBlank()) }
    var busca by rememberSaveable { mutableStateOf("") }
    HojaBase(tr("Modelo de Gemini"), e.aviso, alCerrar) {
        if (e.ajustes == null) return@HojaBase parrafo(tr("El reloj aún no ha contestado."), 0)
        item {
            Grupo(opciones = true) {
                Opcion(tr("Automático"), cadenaAutomatica(), !manual) { manual = false; if (elegido.isNotBlank()) acciones.ajustar(CompanionProtocol.SETTING_MANUAL_MODEL, "") }
                Opcion(tr("Elegir uno"), tr("Se usa solo ese, aunque falle"), manual) { manual = true }
            }
        }
        if (!manual) parrafo(tr("En automático nunca se usan Flash 3.6, 3.7 ni 3.8."))
        else {
            if (elegido.isBlank()) parrafo(tr("Toca un modelo para usarlo. Hasta entonces sigue en automático."))
            item { Campo(busca, { busca = it }, tr("Buscar modelo")) }
            val buscado = busca.trim()
            val vistos = e.catalogo.elementos.filter { m -> listOf(m.id, m.displayName, nombreModelo(m.id)).any { it.contains(buscado, true) } }
            // El elegido puede faltar en la lista sugerida.
            val falta = elegido.isNotBlank() && busca.isBlank() && e.catalogo.elementos.none { it.id == elegido }
            grupo(if (falta) listOf(GeminiCatalogModel(elegido, elegido)) + vistos else vistos, { it.id }) { modelo ->
                Opcion(if (modelo.displayName == modelo.id) nombreModelo(modelo.id) else modelo.displayName, modelo.id, modelo.id == elegido) {
                    acciones.ajustar(CompanionProtocol.SETTING_MANUAL_MODEL, modelo.id)
                }
            }
            if (vistos.isEmpty()) parrafo(if (busca.isBlank()) tr("Google no devolvió modelos de conversación.") else tr("Ningún modelo se llama así."))
        }
        item { Boton(if (e.catalogo.cargando) tr("Consultando Google…") else tr("Descubrir modelos de Google"), acciones::descubrirModelos, Modifier.fillMaxWidth().padding(top = 10.dp), !e.catalogo.cargando) }
        parrafo(traducir(e.catalogo.error).ifBlank {
            if (e.catalogoDeGoogle) tr("{0} modelos de conversación encontrados; están en «Elegir uno». La lista no confirma cuota, precio ni compatibilidad de voz y herramientas.", e.catalogo.elementos.size)
            else tr("La lista es la sugerida. Descubrir usa la clave guardada en el teléfono.")
        })
        parrafo(tr("Se omiten los modelos de imagen, voz y embeddings. Cambiar de modelo puede cambiar el costo y la rapidez."))
    }
}

@Composable
private fun HojaClave(e: Estado, acciones: Acciones, alCerrar: () -> Unit) {
    // Ni rememberSaveable ni el modelo: la clave sin cifrar no debe acabar en el estado que guarda Android.
    var borrador by remember { mutableStateOf("") }
    var borrar by remember { mutableStateOf(false) }
    val libre = e.tarea == null; val reloj = e.ajustes?.hasWatchApiKey
    HojaBase(tr("Clave de API"), e.aviso, alCerrar) {
        parrafo(if (e.claveTelefono || reloj == true) traducir(textoClave(e.claveTelefono, reloj).replace("Guardada", "Guardada y cifrada")) + "." else tr("Pega aquí tu clave de Gemini. Se guarda cifrada."), 0)
        item { Campo(borrador, { borrador = it }, tr("Pegar una clave nueva"), secreto = true) }
        item { Boton(if (e.tarea == Tarea.CLAVE) tr("Un momento…") else tr("Guardar en ambos"), { acciones.guardarClave(borrador.trim()) { borrador = "" } }, Modifier.fillMaxWidth().padding(top = 10.dp), libre && borrador.isNotBlank()) }
        if (e.claveTelefono || reloj == true) item { Boton(tr("Borrar de ambos"), { borrar = true }, Modifier.fillMaxWidth().padding(top = 10.dp), libre, color = Tinta.Peligro) }
    }
    if (borrar) Confirmar(tr("¿Borrar la clave?"), tr("Se quitará del teléfono y del reloj. Privado dejará de responder hasta que pongas otra."), tr("Borrar de ambos"), acciones::borrarClave) { borrar = false }
}

@Composable
private fun HojaConsumo(e: Estado, alCerrar: () -> Unit) {
    val consumo = Consumo(e.ajustes?.usage.orEmpty())
    HojaBase(consumo.titulo, e.aviso, alCerrar) {
        if (consumo.datos.isEmpty()) parrafo(tr("El reloj aún no ha enviado el consumo."), 0)
        else item { Grupo { consumo.datos.forEach { Fila(traducir(it)) } } }
        parrafo(tr("Es una estimación del mes para Live y 3.5 Flash-Lite, sin descuentos."))
        parrafo(tr("Es una referencia: no descuenta créditos ni limita la facturación. El presupuesto se configura en Google AI Studio."))
    }
}

@Composable
private fun HojaPlaylists(e: Estado, acciones: Acciones, alCerrar: () -> Unit) {
    var busca by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { acciones.cargarPlaylists() }
    HojaBase(tr("Playlists de Poweramp"), e.aviso, alCerrar) {
        parrafo(tr("Di «reproduce la playlist Favoritas» y sonará en Poweramp, en el teléfono. Los nombres se consultan aquí con cada orden; el catálogo no se envía a Gemini."), 0)
        busqueda(busca, { busca = it }, tr("Buscar playlist"), e.playlists, tr("{0} playlists. Si añadiste archivos, actualiza primero la biblioteca de Poweramp.", e.playlists.elementos.size), acciones::cargarPlaylists)
        grupo(e.playlists.elementos.filter { playlistKey(it.name).contains(playlistKey(busca)) }, { it.id }) {
            Fila(it.name, tr("{0} canciones · id {1}\n{2}", it.tracks, it.id, it.path))
        }
    }
}

@Composable
private fun HojaApps(e: Estado, acciones: Acciones, alCerrar: () -> Unit) {
    var busca by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { acciones.cargarApps() }
    HojaBase(tr("Aplicaciones del teléfono"), e.aviso, alCerrar) {
        val repetidas = e.apps.elementos.groupingBy { appNameKey(it.label) }.eachCount().filterValues { it > 1 }.keys
        parrafo(tr("Di «abre [nombre] en mi teléfono». La lista se consulta aquí con cada orden; no se envía a Gemini.") +
            if (repetidas.isEmpty()) "" else tr(" Si varias se llaman igual, marca la que quieras que se abra."), 0)
        busqueda(busca, { busca = it }, tr("Buscar aplicación"), e.apps, tr("{0} aplicaciones que se pueden abrir.", e.apps.elementos.size), acciones::cargarApps)
        val vistas = e.apps.elementos.filter { appNameKey(it.label).contains(appNameKey(busca)) || appNameKey(it.packageName).contains(appNameKey(busca)) }
        grupo(vistas, PhoneApp::packageName) { app ->
            if (appNameKey(app.label) in repetidas) Opcion(app.label, app.packageName, app.packageName in e.preferidas) { acciones.preferir(app) }
            else Fila(app.label, app.packageName)
        }
    }
}

private fun LazyListScope.busqueda(valor: String, alCambiar: (String) -> Unit, rotulo: String, lista: Lista<*>, cuenta: String, alActualizar: () -> Unit) {
    item { Campo(valor, alCambiar, rotulo) }
    parrafo(if (lista.cargando) tr("Cargando…") else traducir(lista.error).ifBlank { cuenta }, 10)
    item { Boton(tr("Actualizar"), alActualizar, Modifier.padding(top = 10.dp), !lista.cargando) }
}

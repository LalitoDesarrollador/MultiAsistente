package com.oficial.gemini.ui

import com.oficial.gemini.PhoneApp
import com.oficial.gemini.companion.Puente
import com.oficial.gemini.companion.RemoteWatchSettings
import com.oficial.gemini.core.dibujo.Icono
import com.oficial.gemini.core.idioma.Idioma
import com.oficial.gemini.core.idioma.tr
import com.oficial.gemini.core.network.GeminiCatalogModel
import com.oficial.gemini.core.network.GeminiModelPolicy
import com.oficial.gemini.media.PowerampPlaylist
import com.oficial.gemini.puente.Activacion
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

enum class Destino(val icono: Icono, val nombre: String) {
    INICIO(Icono.PUENTE, "Inicio"), PRIVADO(Icono.PRIVADO, "Privado"), CASA(Icono.CASA, "Casa"), REGISTRO(Icono.REGISTRO, "Registro")
}

enum class Hoja { PUENTE, VOZ, MODELO, CLAVE, CONSUMO, PLAYLISTS, APPS }

enum class Reloj { COMPROBANDO, LISTO, LEJOS, SIN_RESPUESTA, SIN_WEAR }

/** Orden al reloj en curso: mientras dura no se puede dar otra. */
enum class Tarea { CLAVE, EXPORTAR, PROBAR, VOLUMEN }

/** [hecho] lleva la marca de verificación: lo pedido ya está hecho, no solo enviado. */
data class Aviso(val texto: String, val hecho: Boolean = false)

data class Lista<T>(val cargando: Boolean = false, val error: String = "", val elementos: List<T> = emptyList())

internal data class Estado(
    val version: String = "",
    val reloj: Reloj = Reloj.COMPROBANDO,
    val puente: Puente = Puente.COMPROBANDO,
    /** Null si el reloj nunca contestó. */
    val ajustes: RemoteWatchSettings? = null,
    /** La app puede activar el puente ella sola. */
    val vinculado: Boolean = false,
    val activando: Boolean = false,
    /** Por qué no se pudo activar la última vez que se intentó desde aquí. */
    val falloPuente: Activacion? = null,
    /** Android olvidará la vinculación a los 7 días de hacerla. */
    val caduca: Boolean = false,
    val gemini: Boolean = false,
    val duet: Boolean = false,
    val microfono: Boolean = false,
    val contactos: Boolean = false,
    val claveTelefono: Boolean = false,
    val tarea: Tarea? = null,
    val aviso: Aviso? = null,
    val catalogo: Lista<GeminiCatalogModel> = Lista(elementos = GeminiModelPolicy.suggestedManualModels.map { GeminiCatalogModel(it, it) }),
    /** Los modelos vienen de Google y no de la lista sugerida. */
    val catalogoDeGoogle: Boolean = false,
    val playlists: Lista<PowerampPlaylist> = Lista(),
    val apps: Lista<PhoneApp> = Lista(),
    /** Paquetes elegidos entre las apps que se llaman igual. */
    val preferidas: Set<String> = emptySet()
)

/** Lo que se puede hacer desde las pantallas. Vacío por defecto, para la galería y las pruebas. */
internal interface Acciones {
    fun ajustar(clave: String, valor: Any) {}
    fun elegirIdioma(idioma: String) {}
    fun buscarOtraVez() {}
    fun activarPuente() {}
    fun abrirDesarrollador() {}
    fun pedirPermiso(permiso: String) {}
    fun probarVoz() {}
    fun volumenAlMaximo() {}
    fun guardarClave(clave: String, alGuardar: () -> Unit) {}
    fun borrarClave() {}
    fun descubrirModelos() {}
    fun verDispositivos() {}
    fun cargarPlaylists() {}
    fun cargarApps() {}
    fun preferir(app: PhoneApp) {}
    fun exportar() {}
    fun borrarRegistro() {}
}

internal enum class Remedio { NINGUNO, ACTIVAR, VINCULAR, BUSCAR }
internal data class Titular(val titulo: String, val detalle: String, val remedio: Remedio = Remedio.NINGUNO)

/** En español, como todo lo que decide qué enseñar: la pantalla lo traduce. Lo primero que falta, en el orden en que hay que resolverlo: el reloj, las apps y el puente. */
internal fun titular(e: Estado): Titular {
    val apps = listOfNotNull("Gemini".takeIf { e.gemini }, "Duet".takeIf { e.duet })
    return when {
        e.reloj == Reloj.COMPROBANDO || e.puente == Puente.COMPROBANDO && e.reloj == Reloj.LISTO ->
            Titular("Comprobando…", "Busco el reloj y miro si el puente está activo.")
        e.reloj == Reloj.SIN_WEAR -> Titular("No hay un reloj vinculado", "Este teléfono no tiene conexión con Wear OS. Comprueba la vinculación del reloj.", Remedio.BUSCAR)
        e.reloj == Reloj.LEJOS -> Titular("No encuentro el reloj", "Acércalo o revisa que tenga el Bluetooth encendido.", Remedio.BUSCAR)
        e.reloj == Reloj.SIN_RESPUESTA -> Titular("El reloj no contesta", "Está conectado, pero su app no respondió. Ábrela en el reloj y busca otra vez.", Remedio.BUSCAR)
        apps.isEmpty() -> Titular("Falta un asistente", "Instala Gemini o Duet en este teléfono para hablar con ellos desde el reloj.")
        e.puente != Puente.ACTIVO && e.activando -> Titular("Activando el puente…", "Tarda unos segundos. No apagues la Wi-Fi.")
        e.puente != Puente.ACTIVO && (!e.vinculado || e.falloPuente == Activacion.RECHAZADA) ->
            Titular("Falta activar el puente", if (e.vinculado) explicar(Activacion.RECHAZADA) else "Vincula la app una vez y después se activará sola.", Remedio.VINCULAR)
        e.puente != Puente.ACTIVO -> Titular("Falta activar el puente", e.falloPuente?.let(::explicar) ?: "Se apaga al reiniciar el teléfono o cambiar el modo USB.", Remedio.ACTIVAR)
        else -> Titular("Todo listo", "En el reloj, desliza hasta ${apps.joinToString(tr(" o "))} y habla.")
    }
}

/** Qué hacer cuando el puente no se activa. */
internal fun explicar(fallo: Activacion): String = when (fallo) {
    Activacion.ACTIVO, Activacion.OCUPADO -> ""
    Activacion.SIN_VINCULAR -> "Vincula la app una vez y después se activará sola."
    Activacion.SIN_WIFI -> "Android solo deja activarlo con Wi-Fi. Conecta el teléfono a la tuya y prueba otra vez."
    Activacion.SIN_PERMISO -> "Enciende «Depuración inalámbrica» en las opciones de desarrollador, vuelve aquí y prueba otra vez."
    Activacion.SIN_PUERTO -> "Comprueba que la depuración USB esté encendida. Si Android pregunta por esta red Wi-Fi, elige permitirla siempre."
    Activacion.RECHAZADA -> "El teléfono ya no reconoce la app. Hay que vincularla otra vez."
    Activacion.FALLO -> "No arrancó. Deja el teléfono desbloqueado y prueba otra vez."
}

/** El estado del puente en una línea, esté como esté lo demás. */
internal fun textoPuente(e: Estado): String = when {
    e.activando -> "Activándose…"
    e.puente == Puente.COMPROBANDO -> "Comprobando…"
    e.puente == Puente.ACTIVO -> "Activo"
    !e.vinculado -> "Apagado. Falta vincular la app"
    else -> "Apagado"
}

/** «gemini-3.5-flash-lite» → «3.5 Flash-Lite». Un nombre con otra forma se deja como está. */
internal fun nombreModelo(id: String): String = Regex("gemini-(\\d[\\d.]*)-([a-z]+(?:-[a-z]+)*)").matchEntire(id)?.let { m ->
    m.groupValues[1] + " " + m.groupValues[2].split('-').joinToString("-") { parte -> parte.replaceFirstChar { it.uppercase() } }
} ?: id

/** «3.5 Flash-Lite y, si falla, 3.1»: del segundo basta el número si son de la misma familia. */
internal fun cadenaAutomatica(ids: List<String> = GeminiModelPolicy.automaticChain): String {
    val nombres = ids.map(::nombreModelo); val familia = nombres.first().substringAfter(' ', "")
    return nombres.mapIndexed { i, n -> if (i > 0 && familia.isNotEmpty() && n.endsWith(" $familia")) n.substringBefore(' ') else n }.joinToString(tr(" y, si falla, "))
}

internal fun textoVoz(a: RemoteWatchSettings): String = when (val i = a.availableVoices.indexOf(a.voiceName)) {
    -1 -> a.voiceName ?: tr("La del sistema")
    else -> tr("Voz {0} del reloj", i + 1)
}

internal fun textoVelocidad(v: Float) = String.format(Locale.US, "%.2f×", v).let { if (Idioma.ingles) it else it.replace('.', ',') }
internal fun textoVolumen(v: Float) = "${Math.round(v * 100)} %"

/** Dónde está guardada la clave. Sin noticias del reloj no se afirma nada de él. */
internal fun textoClave(telefono: Boolean, reloj: Boolean?): String = when {
    telefono && reloj == true -> "Guardada en el teléfono y el reloj"
    telefono && reloj == false -> "Guardada en el teléfono; falta en el reloj"
    telefono -> "Guardada en el teléfono"
    reloj == true -> "Guardada en el reloj; falta en el teléfono"
    else -> "Sin configurar"
}

/** El resumen del reloj («2026-12  ·  ≈ USD 0.01\n1.0 min Live  ·  …»), separado en el mes y sus datos. */
internal class Consumo(uso: String) {
    private val partes = uso.split('·', '\n').map(String::trim).filter(String::isNotEmpty)
    private val mes = partes.firstOrNull()?.let { runCatching { YearMonth.parse(it) }.getOrNull() }
    val datos = if (mes == null) partes else partes.drop(1)
    val titulo = mes?.let { tr("Consumo de {0}", it.month.getDisplayName(TextStyle.FULL, Idioma.locale)) } ?: tr("Consumo")
}

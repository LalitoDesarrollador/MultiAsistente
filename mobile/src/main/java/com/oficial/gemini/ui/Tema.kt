package com.oficial.gemini.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.oficial.gemini.core.R as Comun

internal object Tinta {
    val Fondo = Color(0xFF05080D)
    val Texto = Color(0xFFEEF3F7)
    val Suave = Color(0xFFB4C0CB)
    val Rotulo = Color(0xFFCFD9E2)
    val Icono = Color(0xFF93A1AE)
    val Fila = Color(0xFF121920)
    val Tono = Color(0xFF1F2932)
    val Riel = Color(0xFF2C3741)
    val Barra = Color(0xFF0B1016)
    val BarraApagada = Color(0xFFA5B2BE)
    val BarraElegida = Color(0xFF22303A)
    val Hoja = Color(0xFF161E26)
    val HojaTono = Color(0xFF2A3742)
    val Borde = Color(0xFF52616E)
    val Coral = Color(0xFFFF9A8A)
    val SobreCoral = Color(0xFF2B0B06)
    val Peligro = Color(0xFFFFB0A3)
    val Menta = Color(0xFF91F4DC)
    val SobreMenta = Color(0xFF04221C)
    val Lima = Color(0xFFB7EB73)
    val SobreLima = Color(0xFF0C1607)
    val Durazno = Color(0xFFFFC491)
    val Neutro = Color(0xFFD5E2EE)
}

/** Colores que cambian según dónde esté la pieza: el acento de cada destino y las filas, más claras dentro de una hoja. */
internal data class Paleta(val acento: Color = Tinta.Menta, val fila: Color = Tinta.Fila, val elegida: Color = Color(0xFF1B2A14), val tono: Color = Tinta.Tono) {
    fun enHoja() = copy(acento = if (acento == Tinta.Neutro) Tinta.Menta else acento, fila = Tinta.BarraElegida, elegida = Color(0xFF243A1B), tono = Tinta.HojaTono)
}
internal val LocalPaleta = staticCompositionLocalOf { Paleta() }

@OptIn(ExperimentalTextApi::class)
private fun flex(peso: Int, ancho: Float) = FontFamily(Font(Comun.font.roboto_flex, FontWeight(peso),
    variationSettings = FontVariation.Settings(FontVariation.weight(peso), FontVariation.width(ancho))))

private fun letra(tam: Float, peso: Int = 400, ancho: Float = 100f, alto: Float = 1.35f, corte: LineBreak = LineBreak.Simple, cifras: Boolean = false) = TextStyle(
    fontFamily = flex(peso, ancho), fontWeight = FontWeight(peso), fontSize = tam.sp, lineHeight = alto.em, lineBreak = corte,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None), fontFeatureSettings = if (cifras) "tnum" else null)

internal object Letra {
    val Titulo = letra(32f, 560, 116f, 1.08f, LineBreak.Heading)
    val Hoja = letra(23f, 560, 112f, corte = LineBreak.Heading)
    val Ficha = letra(19f, 560, 108f)
    val Cuerpo = letra(16f, corte = LineBreak.Paragraph)
    val Fuerte = letra(16f, 640)
    val Rotulo = letra(15f, 600)
    val Nota = letra(14f, corte = LineBreak.Paragraph)
    val Fila = letra(16.5f, 540)
    val Detalle = letra(14f, alto = 1.3f)
    val Dato = letra(14f, cifras = true)
    val Segmento = letra(14.5f, 560)
    val Doble = letra(16f, 560)
    val Tono = letra(15f, 560)
    val Barra = letra(12.5f, 560)
    val Figura = letra(13f, 540)
}

private val colores = darkColorScheme(
    primary = Tinta.Menta, onPrimary = Tinta.SobreMenta, secondary = Tinta.Neutro, onSecondary = Tinta.Fondo,
    background = Tinta.Fondo, onBackground = Tinta.Texto, surface = Tinta.Fondo, onSurface = Tinta.Texto,
    surfaceVariant = Tinta.Fila, onSurfaceVariant = Tinta.Suave, outline = Tinta.Borde, outlineVariant = Tinta.Tono,
    surfaceContainerLowest = Tinta.Fondo, surfaceContainerLow = Tinta.Fila, surfaceContainer = Tinta.Fila,
    surfaceContainerHigh = Tinta.Hoja, surfaceContainerHighest = Tinta.Tono, error = Tinta.Coral, onError = Tinta.SobreCoral)

private val letras = Typography().run {
    val normal = flex(400, 100f); val media = flex(560, 100f); val peso = FontWeight(560)
    Typography(
        headlineSmall = Letra.Hoja, titleLarge = Letra.Hoja, titleMedium = Letra.Fila,
        // Los campos de texto funden bodyLarge con bodySmall, y Compose no sabe mezclar interlíneas en em y en sp.
        bodyLarge = Letra.Cuerpo, bodyMedium = bodyMedium.copy(fontFamily = normal), bodySmall = letra(12f),
        labelLarge = Letra.Tono, labelMedium = labelMedium.copy(fontFamily = media, fontWeight = peso), labelSmall = labelSmall.copy(fontFamily = media, fontWeight = peso))
}

@Composable
internal fun TemaApp(content: @Composable () -> Unit) = MaterialTheme(colores, typography = letras) {
    Surface(color = Tinta.Fondo, contentColor = Tinta.Texto) { CompositionLocalProvider(LocalPaleta provides Paleta(), content = content) }
}

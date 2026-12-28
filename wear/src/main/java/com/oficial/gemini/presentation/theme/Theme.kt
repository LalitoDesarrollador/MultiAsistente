package com.oficial.gemini.presentation.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Typography
import com.oficial.gemini.core.R
import com.oficial.gemini.core.dibujo.Tinte

/** Roboto Flex con el peso y la anchura que pide cada texto. */
@OptIn(ExperimentalTextApi::class)
private fun flex(peso: Int, ancho: Float = 100f) = FontFamily(Font(R.font.roboto_flex, FontWeight(peso),
    variationSettings = FontVariation.Settings(FontVariation.weight(peso), FontVariation.width(ancho))))

private fun letra(tam: Float, peso: Int, ancho: Float = 100f, linea: Float = 1.2f) =
    TextStyle(fontFamily = flex(peso, ancho), fontWeight = FontWeight(peso), fontSize = tam.sp, lineHeight = linea.em, lineBreak = LineBreak.Heading)

internal object Letra {
    val titulo = letra(17f, 540, 96f, 1.14f)
    val apoyo = letra(13f, 450)
    val respuesta = letra(17f, 460, linea = 1.24f)
    val respuestaLarga = letra(15f, 460, linea = 1.34f).copy(lineBreak = LineBreak.Paragraph)
    val burbuja = letra(14f, 420, linea = 1.3f).copy(lineBreak = LineBreak.Paragraph)
    val autor = letra(12f, 560)
    // El texto curvo solo admite alturas de línea en sp.
    val nombre = letra(13f, 640, 118f).copy(lineHeight = 15.sp)
    val hora = letra(13f, 520).copy(lineHeight = 15.sp, fontFeatureSettings = "tnum")
    val boton = letra(14f, 600)
    val cabecera = letra(14f, 600, 112f)
    val grupo = letra(12.5f, 560)
    val fila = letra(14.5f, 540, linea = 1.18f)
    val detalle = letra(12f, 420)
}

internal object Tono {
    val fila = Color(0xFF171D22)
    val filaActiva = Color(0xFF20301A)
    val boton = Color(0xFF1B2126)
    val cerrar = Color(0xFF23292F)
    val cerrarPulsado = Color(0xFF4A545E)
    val colgar = Color(0xFFC9301F)
    val secundario = Color(0xFFAAB6C2)
    val icono = Color(0xFFE8EEF3)
    val tinta = Color(0xFF10180A)
}

internal fun color(rgb: Int) = Color(0xFF000000 or rgb.toLong())
internal val Tinte.color get() = color(acento)

@Composable
fun GeminiAssistantTheme(content: @Composable () -> Unit) =
    MaterialTheme(typography = Typography(defaultFontFamily = Letra.apoyo.fontFamily!!), content = content)

package com.oficial.gemini

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.oficial.gemini.ui.AppDelTelefono
import com.oficial.gemini.ui.AppViewModel
import com.oficial.gemini.ui.TemaApp

class MainActivity : ComponentActivity() {
    private val modelo: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bordeABorde()
        setContent { TemaApp { AppDelTelefono(modelo) } }
    }

    override fun onStart() { super.onStart(); modelo.alMostrar() }
    override fun onStop() { modelo.alOcultar(); super.onStop() }
}

/** La app siempre es oscura, aunque el teléfono esté en modo claro: las barras del sistema también. */
internal fun ComponentActivity.bordeABorde() = SystemBarStyle.dark(Color.TRANSPARENT).let { enableEdgeToEdge(it, it) }

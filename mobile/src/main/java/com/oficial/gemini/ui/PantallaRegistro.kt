package com.oficial.gemini.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oficial.gemini.core.dibujo.Icono

@Composable
internal fun PantallaRegistro(e: Estado, acciones: Acciones, alBorrar: () -> Unit) = Column {
    Encabezado("Registro", "Para averiguar qué pasó cuando algo falla.")
    Grupo(Modifier.padding(top = 20.dp)) {
        FilaSigue(Icono.COMPARTIR, "Exportar diagnóstico", if (e.tarea == Tarea.EXPORTAR) "Pidiendo el informe al reloj…" else "Tiempos, errores y ajustes, sin audio ni clave", e.tarea == null, acciones::exportar)
        FilaSigue(Icono.BORRAR, "Borrar el registro del teléfono", "El del reloj se borra en sus ajustes", alTocar = alBorrar)
    }
    Nota("Puede incluir conversaciones: apagar su registro en el reloj no borra las ya guardadas. Revísalo antes de compartirlo.")
    Rotulo("Esta app")
    Grupo {
        FilaDato("Versión", e.version)
        Fila("Puedes cerrarla", "Android la despierta cuando el reloj la necesita.")
    }
}

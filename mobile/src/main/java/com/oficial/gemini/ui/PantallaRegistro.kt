package com.oficial.gemini.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oficial.gemini.core.dibujo.Icono
import com.oficial.gemini.core.idioma.tr

@Composable
internal fun PantallaRegistro(e: Estado, acciones: Acciones, alBorrar: () -> Unit) = Column {
    Encabezado(tr("Registro"), tr("Para averiguar qué pasó cuando algo falla."))
    Grupo(Modifier.padding(top = 20.dp)) {
        FilaSigue(Icono.COMPARTIR, tr("Exportar diagnóstico"), if (e.tarea == Tarea.EXPORTAR) tr("Pidiendo el informe al reloj…") else tr("Tiempos, errores y ajustes, sin audio ni clave"), e.tarea == null, acciones::exportar)
        FilaSigue(Icono.BORRAR, tr("Borrar el registro del teléfono"), tr("El del reloj se borra en sus ajustes"), alTocar = alBorrar)
    }
    Nota(tr("Puede incluir conversaciones: apagar su registro en el reloj no borra las ya guardadas. Revísalo antes de compartirlo."))
    Rotulo(tr("Esta app"))
    Grupo {
        FilaDato(tr("Versión"), e.version)
        Fila(tr("Puedes cerrarla"), tr("Android la despierta cuando el reloj la necesita."))
    }
}

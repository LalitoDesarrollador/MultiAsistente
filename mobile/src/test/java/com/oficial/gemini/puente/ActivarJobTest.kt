package com.oficial.gemini.puente

import org.junit.Assert.*
import org.junit.Test

class ActivarJobTest {
    @Test fun trasActualizarInsisteAunqueElAyudanteViejoFuncione() {
        for (f in listOf(Activacion.SIN_PUERTO, Activacion.FALLO, Activacion.OCUPADO)) {
            assertTrue(f.name, ActivarJob.repetir(f, reiniciar = true, activo = true))
            assertFalse(f.name, ActivarJob.repetir(f, reiniciar = false, activo = true))
        }
        assertTrue(ActivarJob.repetir(Activacion.FALLO, reiniciar = false, activo = false))
    }

    @Test fun noRepiteLoQueYaFuncionaNiLoQueNecesitaAlDueno() {
        for (f in listOf(Activacion.ACTIVO, Activacion.SIN_VINCULAR, Activacion.SIN_PERMISO, Activacion.RECHAZADA, Activacion.SIN_WIFI))
            assertFalse(f.name, ActivarJob.repetir(f, reiniciar = true, activo = false))
    }

    /** Tras forzar la detención, Android manda BOOT_COMPLETED al volver a abrir la app: borrar entonces la clave dejaba «Apagado» un puente vivo. */
    @Test fun soloEsUnReinicioSiCambiaElContadorDelTelefono() {
        assertFalse(ArranqueReceiver.reinicio(visto = 7, actual = 7))
        assertTrue(ArranqueReceiver.reinicio(visto = 7, actual = 8))
        assertTrue(ArranqueReceiver.reinicio(visto = -1, actual = 8))
        assertTrue(ArranqueReceiver.reinicio(visto = -1, actual = -1))
    }
}

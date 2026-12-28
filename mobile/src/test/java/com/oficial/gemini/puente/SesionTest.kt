package com.oficial.gemini.puente

import com.oficial.gemini.core.puente.Canal
import org.junit.Assert.*
import org.junit.Test

class SesionTest {
    private val gemini = Canal.GEMINI.toInt()
    private val duet = Canal.DUET.toInt()

    private data class Estado(val tipo: Byte, val app: Int, val id: Int, val texto: String)

    private inner class Telefono : Sesion.Telefono {
        var ahora = 0L
        val abiertas = mutableSetOf<Int>()
        val porAparecer = mutableMapOf<Int, Long>()
        val pasos = mutableListOf<String>()
        val estados = mutableListOf<Estado>()
        var bloqueado = false; var telefonica = false; var tarda = 500L; var abre = true; var cuelga = true; var fallaMicrofono = false; var conBoton = false; var ocultaBoton = false; var falta = false
        var salida = 0; var microfono = 0
        override fun instalada(app: Int) = !falta
        override fun activa(app: Int): Boolean { porAparecer[app]?.let { if (ahora >= it) { abiertas += app; porAparecer -= app } }; return app in abiertas }
        override fun visible(app: Int) = conBoton
        override fun llamadaTelefonica() = telefonica
        override fun bloqueado() = bloqueado
        override fun encender() { pasos += "encender" }
        override fun abrir(app: Int): Boolean { pasos += "abrir$app"; if (abre) porAparecer[app] = ahora + tarda; return abre }
        override fun colgar(app: Int, soloEnPantalla: Boolean): Boolean {
            if (telefonica) return false
            pasos += if (soloEnPantalla) "insistir$app" else "colgar$app"; ahora += 300; if (cuelga) { abiertas -= app; if (ocultaBoton) conBoton = false }; return true
        }
        override fun desviarSalida(app: Int) { pasos += "salida$app"; salida = app }
        override fun desviarMicrofono(app: Int) { if (fallaMicrofono) error("no"); assertTrue(app in abiertas); pasos += "microfono$app"; microfono = app }
        override fun retirar() { salida = 0; microfono = 0 }
        override fun decir(estado: Byte, app: Int, id: Int, texto: String) { estados += Estado(estado, app, id, texto) }
        val ultimo get() = estados.last()
    }

    private val tel = Telefono()
    private val sesion = Sesion(tel) { tel.ahora }
    private var id = 0
    private fun pedir(app: Int): Int { sesion.pedir(app, ++id); return id }
    private fun pasar(ms: Long) { val fin = tel.ahora + ms; while (tel.ahora < fin) { tel.ahora += 50; sesion.paso() } }
    private fun veces(paso: String) = tel.pasos.count { it == paso }
    private fun nadaAbierto() {
        assertTrue(tel.abiertas.isEmpty() && tel.porAparecer.isEmpty())
        assertEquals(0, tel.salida); assertEquals(0, tel.microfono); assertFalse(sesion.ocupada())
    }

    @Test fun desviaLaSalidaAntesDeAbrirYElMicrofonoDespues() {
        pedir(duet); pasar(4_000)
        assertEquals(listOf("encender", "salida$duet", "abrir$duet", "microfono$duet"), tel.pasos)
        assertEquals(Canal.LISTA, tel.ultimo.tipo)
        sesion.cancelar(); pasar(2_000); nadaAbierto()
        assertEquals(Canal.FIN, tel.ultimo.tipo); assertEquals(0L, sesion.espera())
    }

    @Test fun siLaAppNoEstaInstaladaLoDiceSinAbrirNada() {
        tel.falta = true; pedir(duet); pasar(500)
        assertEquals(Canal.FALLO, tel.ultimo.tipo); assertTrue(tel.pasos.isEmpty()); nadaAbierto()
    }

    @Test fun trasMorirElAyudanteLoQueNoSeDejaColgarOyeSilencio() {
        tel.abiertas += duet; tel.cuelga = false; sesion.recuperar(duet); pasar(25_000)
        assertEquals(duet, tel.microfono); assertEquals(Canal.FALLO, tel.ultimo.tipo)
        tel.cuelga = true; pasar(25_000); nadaAbierto()
    }

    @Test fun cerrarMientrasSeAbreCuelgaEnCuantoAparece() {
        tel.tarda = 3_000
        pedir(gemini); pasar(200); sesion.cancelar(); pasar(6_000)
        assertEquals(1, veces("colgar$gemini")); assertEquals(0, veces("microfono$gemini")); nadaAbierto()
        assertEquals(Canal.FIN, tel.ultimo.tipo)
    }

    @Test fun cambiarDeEsferaCuelgaUnaAntesDeAbrirLaOtra() {
        pedir(gemini); pasar(1_000); pedir(duet); pasar(6_000)
        assertEquals(setOf(duet), tel.abiertas); assertEquals(duet, tel.microfono)
        assertTrue(tel.pasos.indexOf("colgar$gemini") < tel.pasos.indexOf("abrir$duet"))
    }

    @Test fun elFinDeUnaLlamadaNoTerminaLaSiguiente() {
        val vieja = pedir(gemini); pasar(4_000)
        tel.cuelga = false; sesion.cancelar(vieja); pasar(100); val nueva = pedir(gemini); tel.cuelga = true; tel.abiertas.clear(); pasar(5_000)
        assertEquals(2, veces("abrir$gemini")); assertEquals(Canal.LISTA, tel.ultimo.tipo); assertEquals(nueva, tel.ultimo.id)
        assertEquals(listOf(vieja), tel.estados.filter { it.tipo == Canal.FIN }.map { it.id })
    }

    @Test fun unCierreAtrasadoNoTocaLaLlamadaNueva() {
        val vieja = pedir(gemini); pasar(4_000)
        val nueva = pedir(gemini); sesion.cancelar(vieja); pasar(3_000)
        assertEquals(0, veces("colgar$gemini")); assertEquals(1, veces("abrir$gemini")); assertEquals(nueva, tel.ultimo.id)
        assertTrue(sesion.tiene(nueva)); assertFalse(sesion.tiene(vieja))
    }

    @Test fun reabreDuetSiYaEstabaEnLlamadaPeroAprovechaGemini() {
        tel.abiertas += duet; pedir(duet); pasar(5_000)
        assertEquals(listOf("encender", "colgar$duet", "salida$duet", "abrir$duet", "microfono$duet"), tel.pasos)
        sesion.cancelar(); pasar(2_000); tel.pasos.clear()
        tel.abiertas += gemini; pedir(gemini); pasar(3_000)
        assertEquals(0, veces("abrir$gemini")); assertEquals(gemini, tel.microfono)
    }

    @Test fun bloqueadoEsperaYSigueAlDesbloquear() {
        tel.bloqueado = true; pedir(gemini); pasar(3_000)
        assertEquals(0, veces("abrir$gemini")); assertEquals("Desbloquea el teléfono", tel.ultimo.texto)
        tel.bloqueado = false; pasar(4_000); assertEquals(Canal.LISTA, tel.ultimo.tipo)
    }

    @Test fun bloqueadoSeRindeOSeCancelaSinAbrirNada() {
        tel.bloqueado = true; pedir(duet); pasar(32_000)
        assertEquals(Canal.FALLO, tel.ultimo.tipo); nadaAbierto()
        pedir(duet); pasar(1_000); sesion.cancelar(); pasar(100)
        assertEquals(Canal.FIN, tel.ultimo.tipo); assertEquals(0, veces("abrir$duet")); nadaAbierto()
    }

    @Test fun noTocaNadaDuranteUnaLlamadaTelefonica() {
        tel.ahora = 60_000; tel.telefonica = true; pedir(gemini); pasar(1_000)
        assertEquals(Canal.FALLO, tel.ultimo.tipo); assertTrue(tel.pasos.isEmpty()); nadaAbierto()
    }

    @Test fun reciénColgadaEsperaAQueSeLibereElAudio() {
        pedir(duet); pasar(4_000); pedir(gemini); while (veces("colgar$duet") == 0) pasar(50)
        tel.telefonica = true; pasar(1_000); assertTrue(tel.estados.none { it.tipo == Canal.FALLO })
        tel.telefonica = false; pasar(4_000); assertEquals(Canal.LISTA, tel.ultimo.tipo); assertEquals(gemini, tel.microfono)
    }

    @Test fun unaLlamadaQueApareceTardeSeCuelga() {
        tel.tarda = 15_000; pedir(duet); pasar(9_000)
        assertEquals(Canal.FALLO, tel.ultimo.tipo); assertFalse(sesion.ocupada()); assertTrue(sesion.espera() > 0)
        pasar(8_000); assertEquals(1, veces("colgar$duet")); nadaAbierto()
        pasar(60_000); assertEquals(0L, sesion.espera())
        tel.abiertas += duet; pasar(5_000); assertEquals(setOf(duet), tel.abiertas) // esta la abrió el usuario en su teléfono
    }

    @Test fun siNoSePuedeColgarSigueSinOírElMicrofonoReal() {
        tel.cuelga = false; pedir(duet); pasar(4_000); sesion.cancelar(); pasar(20_000)
        assertEquals(Sesion.INTENTOS, veces("colgar$duet")); assertEquals("No pude colgar: hazlo en el teléfono", tel.ultimo.texto)
        assertEquals(duet, tel.microfono); assertEquals(duet, tel.salida)
        pedir(gemini); pasar(100); assertEquals(Canal.FALLO, tel.ultimo.tipo); assertEquals(gemini, tel.ultimo.app)
        val otra = pedir(duet); pasar(100); assertEquals(Canal.LISTA, tel.ultimo.tipo); assertEquals(otra, tel.ultimo.id)
        tel.cuelga = true; sesion.cancelar(); pasar(1_000); nadaAbierto()
    }

    @Test fun siSePierdeElAudioCuelgaYDiceElMotivo() {
        pedir(gemini); pasar(4_000); sesion.averia("Se cortó el audio"); pasar(1_000)
        assertEquals(Canal.FALLO, tel.ultimo.tipo); assertEquals("Se cortó el audio", tel.ultimo.texto); assertEquals(1, veces("colgar$gemini")); nadaAbierto()
        pedir(gemini); pasar(4_000); assertEquals("la avería era de la llamada anterior", Canal.LISTA, tel.ultimo.tipo)
    }

    @Test fun unaLlamadaTelefonicaNoGastaLosIntentos() {
        pedir(duet); pasar(4_000); tel.telefonica = true; sesion.cancelar(); pasar(60_000)
        assertEquals(0, veces("colgar$duet")); assertEquals(duet, tel.microfono)
        tel.telefonica = false; pasar(6_000); assertEquals(1, veces("colgar$duet")); nadaAbierto()
    }

    @Test fun siVuelveTrasUnaLlamadaTelefonicaSeCuelga() {
        pedir(gemini); pasar(4_000); tel.telefonica = true; tel.abiertas.clear(); pasar(120_000)
        assertEquals(Canal.FIN, tel.ultimo.tipo)
        tel.telefonica = false; tel.abiertas += gemini; pasar(2_000); assertEquals(1, veces("colgar$gemini")); nadaAbierto()
    }

    @Test fun enPausaNoSeDaPorTerminada() {
        tel.conBoton = true; pedir(gemini); pasar(4_000); tel.abiertas.clear(); pasar(20_000)
        assertEquals(Canal.LISTA, tel.ultimo.tipo); assertEquals(gemini, tel.microfono)
        tel.conBoton = false; pasar(4_000); assertEquals(Canal.FIN, tel.ultimo.tipo); nadaAbierto()
    }

    @Test fun enPausaCuelgaYCompruebaQueYaNoSeVe() {
        tel.conBoton = true; tel.ocultaBoton = true; pedir(gemini); pasar(4_000); tel.abiertas.clear(); pasar(5_000)
        sesion.cancelar(); pasar(2_000)
        assertEquals(1, veces("colgar$gemini")); assertEquals(Canal.FIN, tel.ultimo.tipo); nadaAbierto()
    }

    @Test fun enPausaSiSigueALaVistaInsisteYLoDice() {
        tel.conBoton = true; pedir(gemini); pasar(4_000); tel.abiertas.clear(); pasar(5_000)
        sesion.cancelar(); pasar(4_000); assertEquals("no debe darse por terminada con el botón a la vista", Canal.COLGANDO, tel.ultimo.tipo)
        pasar(25_000); assertEquals(Sesion.INTENTOS, veces("colgar$gemini"))
        assertEquals(Canal.FALLO, tel.ultimo.tipo); assertEquals("No pude colgar: hazlo en el teléfono", tel.ultimo.texto); nadaAbierto()
    }

    @Test fun siTerminaEnElTelefonoNoVuelveALlamar() {
        pedir(gemini); pasar(4_000); tel.abiertas.clear(); pasar(10_000)
        assertEquals(1, veces("abrir$gemini")); assertEquals(Canal.FIN, tel.ultimo.tipo); nadaAbierto(); assertFalse(sesion.tiene(id))
    }

    @Test fun sabeSiUnaLlamadaYaTieneRelevo() {
        val primera = pedir(gemini); pasar(4_000); assertFalse(sesion.otra(primera))
        val segunda = pedir(duet); assertTrue(sesion.otra(primera)); assertFalse(sesion.otra(segunda))
        sesion.cancelar(segunda); assertFalse(sesion.otra(primera)); pasar(8_000); nadaAbierto()
    }

    @Test fun siElMicrofonoNoSePuedeDesviarCuelgaYLoDice() {
        tel.fallaMicrofono = true; pedir(gemini); pasar(5_000); nadaAbierto(); assertEquals(Canal.FALLO, tel.ultimo.tipo)
    }

    @Test fun cuelgaLoQueDejoUnAyudanteAnterior() {
        tel.abiertas += duet; sesion.recuperar(duet); assertEquals(duet, sesion.pendiente())
        pasar(500); assertEquals(1, veces("colgar$duet")); nadaAbierto()
    }
}

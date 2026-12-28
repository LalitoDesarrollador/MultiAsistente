package com.oficial.gemini.core.puente

/** El reloj pide al teléfono, por Wear Data Layer, cómo llegar al ayudante; la voz va aparte por [Canal]. */
object PuenteProtocolo {
    const val PEDIR = "/gemini/puente/pedir"
    const val DATOS = "/gemini/puente/datos"
    /** El teléfono está activando el puente y contestará con [DATOS] cuando termine. */
    const val ESPERA = "/gemini/puente/espera"
    /** Canal de la voz, ya cifrada, entre el reloj y la app del teléfono. */
    const val AUDIO = "/gemini/puente/audio"
}

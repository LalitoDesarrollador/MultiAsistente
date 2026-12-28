package com.oficial.gemini.core.dibujo

/** Un trazo de un icono de 24 x 24, en el formato de los caminos SVG. Con [relleno] no lleva borde. */
class Trazo(val d: String, val relleno: Boolean = false, val grosor: Float = 1.9f, val guiones: List<Float> = emptyList())

/** Iconos propios, los mismos en el reloj y en el teléfono. */
enum class Icono(vararg val trazos: Trazo) {
    CERRAR(
        Trazo("M6 6l12 12M18 6L6 18")
    ),
    COLGAR(
        Trazo("M3.2 14.6c-.5-1-.4-2.2.4-3C5.7 9.5 8.7 8.4 12 8.4s6.3 1.1 8.4 3.2c.8.8.9 2 .4 3l-.8 1.3c-.4.7-1.2.9-1.9.6l-2.5-1a1.5 1.5 0 0 1-.9-1.6l.2-1.5a10 10 0 0 0-5.8 0l.2 1.5c.1.7-.3 1.3-.9 1.6l-2.5 1c-.7.3-1.5.1-1.9-.6z", relleno = true)
    ),
    AJUSTES(
        Trazo("M4 7h9M17 7h3M4 17h3M11 17h9"),
        Trazo("M12.8 7a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0z"),
        Trazo("M6.8 17a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0z")
    ),
    BORRAR(
        Trazo("M5 7h14M10 7V4.5h4V7M7 7l.8 12.5h8.4L17 7M10.5 11v5M13.5 11v5")
    ),
    ALTAVOZ(
        Trazo("M4 9.5v5h3.5L12 18.5v-13L7.5 9.5z"),
        Trazo("M15.5 9a4.2 4.2 0 0 1 0 6M18.2 6.5a8 8 0 0 1 0 11")
    ),
    PREVIA(
        Trazo("M18 6v12l-9-6zM6.5 6v12")
    ),
    SIGUIENTE(
        Trazo("M6 6v12l9-6zM17.5 6v12")
    ),
    PAUSA(
        Trazo("M9 6v12M15 6v12", grosor = 3f)
    ),
    ATRAS(
        Trazo("M14.5 5.5L8 12l6.5 6.5")
    ),
    FLECHA(
        Trazo("M9.5 5.5L16 12l-6.5 6.5")
    ),
    LISTO(
        Trazo("M5 12.5l4.5 4.5L19 7.5")
    ),
    AVISO(
        Trazo("M12 4l9 16H3zM12 10v4.5M12 17.2v.3")
    ),
    CASA(
        Trazo("M4 11.5L12 4.5l8 7M6.5 10v9.5h11V10")
    ),
    PUENTE(
        Trazo("M3 17V9M21 17V9M3 12c4.5 0 5-5 9-5s4.5 5 9 5M3 17h18M8.5 9.2V17M15.5 9.2V17")
    ),
    PRIVADO(
        Trazo("M4.2058 7.5A9 3.8 30 1 0 19.7942 16.5A9 3.8 30 1 0 4.2058 7.5z"),
        Trazo("M12 3A9 3.8 90 1 0 12 21A9 3.8 90 1 0 12 3z"),
        Trazo("M19.7942 7.5A9 3.8 150 1 0 4.2058 16.5A9 3.8 150 1 0 19.7942 7.5z")
    ),
    REGISTRO(
        Trazo("M6 4h9l3.5 3.5V20H6zM9 11h6.5M9 15h6.5")
    ),
    LLAVE(
        Trazo("M4 15a4 4 0 1 0 8 0a4 4 0 1 0 -8 0z"),
        Trazo("M11 12l8-8M16 7l2.5 2.5")
    ),
    MUSICA(
        Trazo("M9 18V6l10-2v12"),
        Trazo("M4 18a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z"),
        Trazo("M14 16a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z")
    ),
    APPS(
        Trazo("M5 5h5v5H5zM14 5h5v5h-5zM5 14h5v5H5zM14 14h5v5h-5z")
    ),
    COMPARTIR(
        Trazo("M12 15V4.5M8 8l4-3.5L16 8M5 13v6.5h14V13")
    ),
    VISTA(
        Trazo("M9.2 3h5.6a2.2 2.2 0 0 1 2.2 2.2v13.6a2.2 2.2 0 0 1 -2.2 2.2h-5.6a2.2 2.2 0 0 1 -2.2 -2.2v-13.6a2.2 2.2 0 0 1 2.2 -2.2z"),
        Trazo("M9.8 6h4.4a0.8 0.8 0 0 1 0.8 0.8v9.4a0.8 0.8 0 0 1 -0.8 0.8h-4.4a0.8 0.8 0 0 1 -0.8 -0.8v-9.4a0.8 0.8 0 0 1 0.8 -0.8z", relleno = true)
    ),
    FONDO(
        Trazo("M9.2 3h5.6a2.2 2.2 0 0 1 2.2 2.2v13.6a2.2 2.2 0 0 1 -2.2 2.2h-5.6a2.2 2.2 0 0 1 -2.2 -2.2v-13.6a2.2 2.2 0 0 1 2.2 -2.2z"),
        Trazo("M9.5 16.5h5", grosor = 2.6f)
    ),
    OCULTO(
        Trazo("M9.2 3h5.6a2.2 2.2 0 0 1 2.2 2.2v13.6a2.2 2.2 0 0 1 -2.2 2.2h-5.6a2.2 2.2 0 0 1 -2.2 -2.2v-13.6a2.2 2.2 0 0 1 2.2 -2.2z", guiones = listOf(2.6f, 2.2f))
    ),
    BLUETOOTH(
        Trazo("M7 7.5l10 9-5 4V3.5l5 4-10 9")
    ),
    REINTENTAR(
        Trazo("M19 12a7 7 0 1 1-2-4.9M19 4v4h-4")
    )
}

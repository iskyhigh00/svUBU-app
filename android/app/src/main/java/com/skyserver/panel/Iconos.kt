package com.skyserver.panel

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

private fun trazo(vararg trazos: String): ImageVector {
    val b = ImageVector.Builder(
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    )
    for (d in trazos) {
        try {
            b.addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        } catch (e: Exception) {

        }
    }
    return b.build()
}

private const val CIRCULO = "M3,12 a9,9 0 1 0 18,0 a9,9 0 1 0 -18,0 z"

object Iconos {
    val Inicio by lazy { trazo("M3 11l9-8 9 8", "M5 10v10h14V10") }
    val Sistema by lazy {
        trazo(
            "M5,4 h14 a2,2 0 0 1 2,2 v3 a2,2 0 0 1 -2,2 H5 a2,2 0 0 1 -2,-2 V6 a2,2 0 0 1 2,-2 z",
            "M5,13 h14 a2,2 0 0 1 2,2 v3 a2,2 0 0 1 -2,2 H5 a2,2 0 0 1 -2,-2 v-3 a2,2 0 0 1 2,-2 z",
            "M7 7.5h.01", "M7 16.5h.01",
        )
    }
    val Medios by lazy { trazo(CIRCULO, "M10 8.5l6 3.5-6 3.5z") }
    val Trades by lazy { trazo("M3 17l6-6 4 4 8-8", "M15 7h6v6") }
    val IA by lazy { trazo("M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8z", "M19 16v4M17 18h4") }
    val Ajustes by lazy {
        trazo(
            "M4 7h10M18 7h2M4 17h2M10 17h10",
            "M14,7 a2,2 0 1 0 4,0 a2,2 0 1 0 -4,0 z",
            "M6,17 a2,2 0 1 0 4,0 a2,2 0 1 0 -4,0 z",
        )
    }
    val Pelicula by lazy {
        trazo(
            "M5,4 h14 a2,2 0 0 1 2,2 v12 a2,2 0 0 1 -2,2 H5 a2,2 0 0 1 -2,-2 V6 a2,2 0 0 1 2,-2 z",
            "M7 4v16M17 4v16M3 9h4M3 15h4M17 9h4M17 15h4",
        )
    }
    val Descarga by lazy { trazo("M12 4v11M7 11l5 5 5-5M5 20h14") }
    val Chat by lazy { trazo("M4 5h16v11H9l-5 4z") }
    val Libro by lazy { trazo("M5 4h10a3 3 0 0 1 3 3v13H8a3 3 0 0 1-3-3z", "M5 17a3 3 0 0 1 3-3h10") }
    val Musica by lazy { trazo("M9 18V5l11-2v13", "M3,18 a3,3 0 1 0 6,0 a3,3 0 1 0 -6,0 z", "M14,16 a3,3 0 1 0 6,0 a3,3 0 1 0 -6,0 z") }
    val Procesador by lazy {
        trazo(
            "M8,6 h8 a2,2 0 0 1 2,2 v8 a2,2 0 0 1 -2,2 H8 a2,2 0 0 1 -2,-2 V8 a2,2 0 0 1 2,-2 z",
            "M9 2v3M15 2v3M9 19v3M15 19v3M2 9h3M2 15h3M19 9h3M19 15h3",
        )
    }
    val Globo by lazy { trazo(CIRCULO, "M3 12h18M12 3a14 14 0 0 1 0 18M12 3a14 14 0 0 0 0 18") }
    val Reloj by lazy { trazo(CIRCULO, "M12 7v5l3 2") }
    val Termometro by lazy { trazo("M14 14.8V4a2 2 0 0 0-4 0v10.8a4 4 0 1 0 4 0z") }
    val Memoria by lazy {
        trazo(
            "M4,7 h16 a2,2 0 0 1 2,2 v6 a2,2 0 0 1 -2,2 H4 a2,2 0 0 1 -2,-2 V9 a2,2 0 0 1 2,-2 z",
            "M6 11v2M10 11v2M14 11v2M18 11v2",
        )
    }
    val Disco by lazy {
        trazo("M4,6 a8,3 0 1 0 16,0 a8,3 0 1 0 -16,0 z", "M4 6v12c0 1.7 3.6 3 8 3s8-1.3 8-3V6M4 12c0 1.7 3.6 3 8 3s8-1.3 8-3")
    }
}

fun iconoDeServicio(clave: String): ImageVector = when (clave) {
    "film" -> Iconos.Pelicula
    "download" -> Iconos.Descarga
    "chat" -> Iconos.Chat
    "book" -> Iconos.Libro
    "music" -> Iconos.Musica
    "cpu" -> Iconos.Procesador
    else -> Iconos.Sistema
}

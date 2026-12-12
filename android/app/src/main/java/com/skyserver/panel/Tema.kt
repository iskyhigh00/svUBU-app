package com.skyserver.panel

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Paleta {
    val Fondo = Color(0xFF0D0A09)
    val Tarjeta = Color(0xFF261E1A)
    val Borde = Color(0x1FFFFFFF)
    val BordeFuerte = Color(0x2EFFFFFF)
    val Texto = Color(0xFFF2ECE6)
    val Suave = Color(0xFFA39A92)
    val Tenue = Color(0xFF8A8179)
    val Ok = Color(0xFF34D399)
    val Aviso = Color(0xFFFBBF24)
    val Alto = Color(0xFFFB7185)
    val Acento = Color(0xFFE8955F)
    val Celeste = Color(0xFFF0B08A)

    val SobreAcento = Color(0xFF2A1608)
    val Degradado: Brush = Brush.horizontalGradient(listOf(Color(0xFFE8955F), Color(0xFFD97B45)))
}

@Composable
fun Tema(contenido: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Paleta.Acento,
            secondary = Paleta.Celeste,
            background = Paleta.Fondo,
            surface = Paleta.Tarjeta,
            onPrimary = Paleta.SobreAcento,
            onBackground = Paleta.Texto,
            onSurface = Paleta.Texto,
        ),
        content = contenido,
    )
}

fun Modifier.fondoPanel(): Modifier = drawBehind {
    drawRect(Paleta.Fondo)
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x33C2663A), Color.Transparent),
            center = Offset(0f, 0f),
            radius = size.width * 0.95f,
        ),
    )
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x1AC2663A), Color.Transparent),
            center = Offset(size.width, size.height * 0.14f),
            radius = size.width * 0.8f,
        ),
    )
}

enum class Nivel { OK, AVISO, ALTO }

fun nivelDe(porcentaje: Double, aviso: Double = 60.0, alto: Double = 85.0): Nivel =
    if (porcentaje >= alto) Nivel.ALTO else if (porcentaje >= aviso) Nivel.AVISO else Nivel.OK

fun Nivel.color(): Color = when (this) {
    Nivel.OK -> Paleta.Ok
    Nivel.AVISO -> Paleta.Aviso
    Nivel.ALTO -> Paleta.Alto
}

fun Nivel.relleno(): Brush = when (this) {
    Nivel.OK -> Paleta.Degradado
    Nivel.AVISO -> Brush.horizontalGradient(listOf(Color(0xFFF59E0B), Paleta.Aviso))
    Nivel.ALTO -> Brush.horizontalGradient(listOf(Color(0xFFF43F5E), Paleta.Alto))
}

@Composable
fun Tarjeta(
    modifier: Modifier = Modifier,
    relleno: Dp = 14.dp,
    contenido: @Composable ColumnScope.() -> Unit,
) {
    val forma = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .clip(forma)
            .background(Paleta.Tarjeta.copy(alpha = 0.82f))
            .border(1.dp, Paleta.Borde, forma)
            .padding(relleno),
        content = contenido,
    )
}

@Composable
fun BarraFina(fraccion: Float, nivel: Nivel, modifier: Modifier = Modifier, alto: Dp = 5.dp) {
    val f by animateFloatAsState(targetValue = fraccion.coerceIn(0f, 1f), label = "barra")
    val forma = RoundedCornerShape(99.dp)
    Box(
        modifier
            .fillMaxWidth()
            .height(alto)
            .clip(forma)
            .background(Color(0x12FFFFFF)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(f)
                .fillMaxHeight()
                .clip(forma)
                .background(nivel.relleno()),
        )
    }
}

@Composable
fun BotonPrimario(texto: String, modifier: Modifier = Modifier, habilitado: Boolean = true, alPulsar: () -> Unit) {
    val forma = RoundedCornerShape(12.dp)
    Box(
        modifier
            .fillMaxWidth()
            .height(50.dp)
            .alpha(if (habilitado) 1f else 0.5f)
            .clip(forma)
            .background(Paleta.Degradado)
            .clickable(enabled = habilitado, onClick = alPulsar),
        contentAlignment = Alignment.Center,
    ) {
        Text(texto, color = Paleta.SobreAcento, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    }
}

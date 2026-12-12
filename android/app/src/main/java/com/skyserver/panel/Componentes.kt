package com.skyserver.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun MiniMetricas(
    m: Metricas?,
    modifier: Modifier = Modifier,
    tamano: Int = 12,
    separacion: Int = 14,
    compacta: Boolean = false,
    sinDisco: Boolean = false,
    repartir: Boolean = false,
) {
    val t = m?.temp
    val c = m?.cpu
    val r = m?.ram
    Row(
        modifier,
        horizontalArrangement = if (repartir) Arrangement.SpaceEvenly else Arrangement.spacedBy(separacion.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!compacta) MiniDato("Temp", if (t != null) "${t.roundToInt()}°" else "–", if (t != null) nivelDe(t, 65.0, 80.0) else Nivel.OK, tamano)
        MiniDato("CPU", if (c != null) "${c.percent.roundToInt()}%" else "–", if (c != null) nivelDe(c.percent) else Nivel.OK, tamano)
        if (!compacta) MiniDato("RAM", if (r != null) "${r.percent.roundToInt()}%" else "–", if (r != null) nivelDe(r.percent, 70.0, 90.0) else Nivel.OK, tamano)
        val d = m?.discos.orEmpty().mapNotNull { it.activo }.maxOrNull()
        if (!compacta) m?.red?.let { MiniDato("↓", fmtVelCorta(it.baja), Nivel.OK, tamano) }
        if (d != null && !compacta && !sinDisco) MiniDato("Disco", "${d.roundToInt()}%", nivelDe(d, 50.0, 85.0), tamano)
    }
}

@Composable
private fun MiniDato(etiqueta: String, valor: String, nivel: Nivel, tamano: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(etiqueta, color = Paleta.Suave, fontSize = tamano.sp)
        Spacer(Modifier.width(4.dp))
        Text(
            valor,
            color = if (nivel == Nivel.OK) Paleta.Texto else nivel.color(),
            fontSize = tamano.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun BarraSuperior(
    host: String,
    conectado: Boolean,
    metricas: Metricas?,
    mostrarMini: Boolean,
    alSalir: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Paleta.Degradado),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Iconos.Sistema, contentDescription = null, tint = Paleta.SobreAcento, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(host.ifBlank { "skyserver" }, color = Paleta.Texto, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (conectado) Paleta.Ok else Paleta.Alto),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(if (conectado) "En línea" else "Sin conexión", color = Paleta.Suave, fontSize = 12.sp)
                }
            }
            Box(
                Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, Paleta.BordeFuerte, RoundedCornerShape(10.dp))
                    .clickable(onClick = alSalir)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text("Salir", color = Paleta.Texto, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (mostrarMini) {
            HorizontalDivider(color = Paleta.Borde)

            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp)) {
                val angosta = maxWidth / androidx.compose.ui.platform.LocalDensity.current.fontScale < 420.dp
                MiniMetricas(metricas, Modifier.fillMaxWidth(), tamano = 13, sinDisco = angosta, repartir = true)
            }
            HorizontalDivider(color = Paleta.Borde)
        }
    }
}

@Composable
fun Chip(icono: ImageVector, texto: String, modifier: Modifier = Modifier) {
    val forma = RoundedCornerShape(99.dp)
    Row(
        modifier
            .clip(forma)
            .background(Paleta.Tarjeta.copy(alpha = 0.82f))
            .border(1.dp, Paleta.Borde, forma)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icono, contentDescription = null, tint = Paleta.Suave, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(8.dp))
        Text(texto, color = Paleta.Texto, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

@Composable
fun Divisor() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Color(0x0FFFFFFF)),
    )
}

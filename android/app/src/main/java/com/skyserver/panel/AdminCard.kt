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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun conFormato(t: String): AnnotatedString = buildAnnotatedString {
    Regex("(\\*\\*[^*]+\\*\\*|`[^`]+`)").let { re ->
        var desde = 0
        for (m in re.findAll(t)) {
            append(t.substring(desde, m.range.first))
            val s = m.value
            withStyle(SpanStyle(fontWeight = if (s.startsWith("**")) FontWeight.Bold else FontWeight.Medium, color = if (s.startsWith("`")) Paleta.Celeste else Color.Unspecified)) {
                append(if (s.startsWith("**")) s.substring(2, s.length - 2) else s.substring(1, s.length - 1))
            }
            desde = m.range.last + 1
        }
        append(t.substring(desde))
    }
}

private fun hora(ts: Double) = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date((ts * 1000).toLong()))

@Composable
fun SeccionAdmin(
    estado: AdminEstado?,
    pensando: Boolean,
    alPreguntar: (String) -> Unit,
    alRevisar: () -> Unit,
    alAbrir: () -> Unit,
    alDecidir: (String, String) -> Unit = { _, _ -> },
    alLimpiar: () -> Unit = {},
    alVerCompleto: () -> Unit = {},
) {
    if (estado == null) return
    var texto by remember { mutableStateOf("") }
    var abierto by remember { mutableStateOf(false) }

    val items = (estado.mensajes.map { it.copy(rol = "admin") } + estado.chat.filter { it.rol.isNotBlank() }).withIndex().sortedWith(compareBy({ it.value.ts }, { it.index })).map { it.value }
    val visibles = if (abierto) items else items.takeLast(2)
    val ultimo = items.lastOrNull()
    val sugerencias = if (ultimo != null && ultimo.rol == "admin") ultimo.sugerencias else if (items.isEmpty()) listOf("¿Cómo está todo?", "¿Qué descargas hay en proceso?") else emptyList()
    val scroll = rememberScrollState()

    var pegado by remember { mutableStateOf(true) }
    LaunchedEffect(scroll) { snapshotFlow { scroll.isScrollInProgress }.collect { if (!it) pegado = scroll.maxValue - scroll.value < 120 } }
    LaunchedEffect(items.size, pensando, abierto) { if (pegado) { androidx.compose.runtime.withFrameNanos { }; scroll.scrollTo(scroll.maxValue) } }

    val noEmpujar = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = available
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity = available
        }
    }
    fun enviar(t: String) { val x = t.trim(); if (x.isNotEmpty() && !pensando) { texto = ""; abierto = true; alPreguntar(x) } }

    Tarjeta(Modifier.fillMaxWidth(), relleno = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Paleta.Degradado), contentAlignment = Alignment.Center) {
                Icon(Iconos.IA, contentDescription = null, tint = Paleta.SobreAcento, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).clickable { alAbrir(); alVerCompleto() }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Claude", color = Paleta.Texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    if (estado.noLeidos > 0 && !abierto) {
                        Spacer(Modifier.width(8.dp))
                        Text("${estado.noLeidos}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(Paleta.Alto).padding(horizontal = 7.dp, vertical = 1.dp))
                    }
                }
                Text("Administrador del servidor", color = Paleta.Suave, fontSize = 12.sp, maxLines = 1)
            }
            Pulsable(Modifier.clip(RoundedCornerShape(99.dp)), descripcion = if (abierto) "Contraer la conversación" else "Expandir la conversación", onClick = { abierto = !abierto; if (abierto) alAbrir() }) {
                Text(if (abierto) "⌃" else "⌄", color = Paleta.Texto, fontSize = 16.sp, modifier = Modifier.clearAndSetSemantics { }.padding(horizontal = 6.dp))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
            Text(
                when {
                    pensando -> "Pensando…"
                    !estado.activo -> "Apagado (IA → Conexiones)"
                    estado.ia -> "En línea · ✓ listo, sin nada pendiente"
                    else -> "Sin IA disponible"
                },
                color = Paleta.Suave, fontSize = 12.sp, maxLines = 2, modifier = Modifier.weight(1f),
            )
            Pulsable(Modifier.clip(RoundedCornerShape(99.dp)), enabled = !pensando, onClick = { abierto = true; alRevisar() }) {
                Text("Revisar", color = Paleta.Texto, fontSize = 13.sp,
                    modifier = Modifier.border(1.dp, Paleta.BordeFuerte, RoundedCornerShape(99.dp)).padding(horizontal = 12.dp, vertical = 7.dp))
            }
            Pulsable(Modifier.clip(RoundedCornerShape(99.dp)), enabled = !pensando && items.isNotEmpty(), onClick = { alLimpiar() }) {
                Text("Limpiar", color = Paleta.Suave, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 8.dp))
            }
        }
        if (estado.ia && estado.activo) {
            Text("Motor: " + estado.ultimoMotor.ifBlank { if (estado.modelo == "gratis") "rotando entre IA gratis" else estado.modelo.ifBlank { "IA" } } + if (estado.modelo == "gratis") " · rotación gratis" else "",
                color = Paleta.Tenue, fontSize = 11.5.sp, modifier = Modifier.padding(top = 6.dp))
        }
        estado.cupo?.let { c ->
            val color = if (c.siete >= 90 || c.cinco >= 90) Paleta.Alto else if (c.siete >= 75 || c.cinco >= 75) Paleta.Aviso else Paleta.Tenue
            Text("Cupo de Claude · 5 h: ${c.cinco.toInt()} % · 7 días: ${c.siete.toInt()} %" + if (c.pausado) " · no actúa solo" else "",
                color = color, fontSize = 11.5.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().heightIn(max = if (abierto) 340.dp else 220.dp).testTag("admin-chat").nestedScroll(noEmpujar).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (items.isEmpty()) {
                Burbuja(false, "Hola, soy **Claude**, tu administrador. Miro el servidor por ti: discos, descargas, servicios, la IA… Pregúntame lo que quieras o dime «revisa todo».", "")
            }
            visibles.forEach { x -> Burbuja(x.rol == "yo", x.texto, listOf(if (x.ts > 0) hora(x.ts) else "", if (x.tipo == "aviso") "⚠ aviso" else if (x.tipo == "resumen") "☀ resumen" else "", x.modelo).filter { it.isNotBlank() }.joinToString(" · "), x.propuesta, pensando, alDecidir) }
            if (pensando) Burbuja(false, "Mirando el estado del servidor y pensando…", "")
        }
        if (sugerencias.isNotEmpty() && !pensando) {
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                sugerencias.take(3).forEach { s ->
                    Pulsable(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, Paleta.BordeFuerte, RoundedCornerShape(14.dp)), onClick = { enviar(s) }) {
                        Text(s, color = Paleta.Texto, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = texto,
                onValueChange = { texto = it.take(800) },
                placeholder = { Text("Pregúntale a Claude", color = Paleta.Suave, fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Paleta.Acento, unfocusedBorderColor = Paleta.BordeFuerte, cursorColor = Paleta.Acento,
                    focusedTextColor = Paleta.Texto, unfocusedTextColor = Paleta.Texto,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { enviar(texto) }),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Pulsable(Modifier.clip(RoundedCornerShape(12.dp)).background(Paleta.Degradado), enabled = !pensando, onClick = { enviar(texto) }) {
                Text("Enviar", color = Paleta.SobreAcento, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp))
            }
        }
    }
}

@Composable
private fun Burbuja(mio: Boolean, texto: String, meta: String, propuesta: AdminPropuesta? = null, ocupado: Boolean = false, alDecidir: (String, String) -> Unit = { _, _ -> }) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mio) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier.clip(RoundedCornerShape(14.dp)).background(if (mio) Color(0x33E8955F) else Color(0x14FFFFFF)).padding(horizontal = 12.dp, vertical = 9.dp).weight(1f, fill = false),
        ) {
            Text(conFormato(texto), color = Paleta.Texto, fontSize = 13.5.sp, lineHeight = 19.sp)
            if (propuesta != null) Propuesta(propuesta, ocupado, alDecidir)
            if (meta.isNotBlank()) Text(meta, color = Paleta.Tenue, fontSize = 10.5.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun Propuesta(p: AdminPropuesta, ocupado: Boolean, alDecidir: (String, String) -> Unit) {
    val color = when { p.estado == "hecha" -> Paleta.Ok; p.estado == "fallo" || (p.peligro && p.estado == "pendiente") -> Paleta.Alto; else -> Paleta.Acento }
    Column(Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.10f)).padding(10.dp)) {
        Text(p.texto, color = Paleta.Texto, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        if (p.estado == "pendiente") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (p.peligro) "Borrar definitivamente" else "Confirmar", color = if (p.peligro) Color.White else Paleta.SobreAcento, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(if (p.peligro) androidx.compose.ui.graphics.SolidColor(Paleta.Alto) else Paleta.Degradado).heightIn(min = 48.dp).clickable(enabled = !ocupado, role = Role.Button) { alDecidir(p.id, "confirmar") }.padding(horizontal = 16.dp, vertical = 14.dp))
                Text("Cancelar", color = Paleta.Texto, fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(99.dp)).border(1.dp, Paleta.BordeFuerte, RoundedCornerShape(99.dp)).heightIn(min = 48.dp).clickable(enabled = !ocupado, role = Role.Button) { alDecidir(p.id, "cancelar") }.padding(horizontal = 16.dp, vertical = 14.dp))
            }
            Text("No se hace nada hasta que confirmes.", color = Paleta.Tenue, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        } else {
            val e = mapOf("hecha" to "✓ Hecho", "fallo" to "✗ No se pudo", "cancelada" to "Cancelada", "vencida" to "Venció: pídeselo de nuevo", "ejecutando" to "Ejecutando…")[p.estado] ?: p.estado
            Text(e + if (p.resultado.isNotBlank()) " · ${p.resultado}" else "", color = Paleta.Suave, fontSize = 12.sp)
        }
    }
}

@Composable
private fun Pulsable(modifier: Modifier, enabled: Boolean = true, descripcion: String? = null, onClick: () -> Unit, contenido: @Composable () -> Unit) {
    Box(
        modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { if (descripcion != null) contentDescription = descripcion },
        contentAlignment = Alignment.Center,
    ) { contenido() }
}

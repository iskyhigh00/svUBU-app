package com.skyserver.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    vm: AppState,
    alAbrirServicio: (ServicioEstado) -> Unit,
    alVerAdminCompleto: () -> Unit = {},
    alControlar: (ServicioEstado) -> Unit,
    alVerDescargas: () -> Unit = {},
    alIrA: (String) -> Unit = {},
) {
    val m by vm.metricas.collectAsState()
    val servicios by vm.servicios.collectAsState()
    val procesos by vm.procesos.collectAsState()
    val orden by vm.orden.collectAsState()
    val abiertos by vm.procesosAbiertos.collectAsState()
    val procSel by vm.procSeleccionado.collectAsState()
    val procDet by vm.procDetalle.collectAsState()
    val versionNueva by vm.versionNueva.collectAsState()
    val actualizando by vm.actualizando.collectAsState()
    val descargas by vm.descargas.collectAsState()
    val admin by vm.admin.collectAsState()
    val adminPensando by vm.adminPensando.collectAsState()
    val operador by vm.operador.collectAsState()
    val red by vm.red.collectAsState()
    val antenaAbierta by vm.antenaAbierta.collectAsState()
    val usoAntena by vm.usoAntena.collectAsState()
    val usoError by vm.usoError.collectAsState()
    HomeContenido(
        red = red,
        antenaAbierta = antenaAbierta,
        usoAntena = usoAntena,
        usoError = usoError,
        alAlternarAntena = { vm.alternarAntena(it) },
        admin = admin,
        operador = operador,
        adminPensando = adminPensando,
        alPreguntarAdmin = { vm.adminPreguntar(it) },
        alRevisarAdmin = { vm.adminRevisar() },
        alAbrirAdmin = { vm.adminLeidos() },
        alLimpiarAdmin = { vm.adminLimpiar() },
        alVerAdminCompleto = alVerAdminCompleto,
        alIrA = alIrA,
        alDecidirAdmin = { id, que -> vm.adminDecidir(id, que) },
        descargas = descargas,
        alVerDescargas = alVerDescargas,
        alAccionTorrent = { h, a -> vm.accionTorrent(h, a) },
        m = m,
        servicios = servicios,
        procesos = procesos,
        orden = orden,
        abiertos = abiertos,
        alCambiarOrden = { vm.cambiarOrden(it) },
        alAlternarProcesos = { vm.alternarProcesos() },
        procSeleccionado = procSel,
        procDetalle = procDet,
        alElegirProceso = { vm.elegirProceso(it) },
        alAbrirServicio = alAbrirServicio,
        alControlar = alControlar,
        versionNueva = versionNueva,
        actualizando = actualizando,
        alActualizar = { vm.actualizarApp() },
    )
}

@Composable
fun HomeContenido(
    m: Metricas?,
    servicios: List<ServicioEstado>,
    procesos: Procesos?,
    orden: String,
    abiertos: Boolean,
    alCambiarOrden: (String) -> Unit,
    alAlternarProcesos: () -> Unit,
    alAbrirServicio: (ServicioEstado) -> Unit,
    alControlar: (ServicioEstado) -> Unit,
    procSeleccionado: String? = null,
    procDetalle: DetalleGrupo? = null,
    alElegirProceso: (String) -> Unit = {},
    versionNueva: String? = null,
    actualizando: String? = null,
    alActualizar: () -> Unit = {},
    descargas: Descargas? = null,
    alVerDescargas: () -> Unit = {},
    alAccionTorrent: (String, String) -> Unit = { _, _ -> },
    admin: AdminEstado? = null,
    operador: OperadorEstado? = null,
    adminPensando: Boolean = false,
    alPreguntarAdmin: (String) -> Unit = {},
    alRevisarAdmin: () -> Unit = {},
    alAbrirAdmin: () -> Unit = {},
    alLimpiarAdmin: () -> Unit = {},
    alVerAdminCompleto: () -> Unit = {},
    alDecidirAdmin: (String, String) -> Unit = { _, _ -> },
    red: RedInternet? = null,
    antenaAbierta: String? = null,
    usoAntena: UsoAntena? = null,
    usoError: String? = null,
    alAlternarAntena: (String) -> Unit = {},
    alIrA: (String) -> Unit = {},
) {
    val desplazamiento = rememberScrollState()
    val alcance = androidx.compose.runtime.rememberCoroutineScope()

    val aProgramas: (String) -> Unit = { clave ->
        alCambiarOrden(clave)
        alcance.launch { desplazamiento.animateScrollTo(desplazamiento.maxValue) }
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(desplazamiento)
            .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        if (versionNueva != null) AvisoVersion(versionNueva, actualizando, alActualizar)
        Resumen(m, alIrA)
        SeccionAdmin(admin, adminPensando, alPreguntarAdmin, alRevisarAdmin, alAbrirAdmin, alDecidirAdmin, alLimpiarAdmin, alVerAdminCompleto)
        if (operador != null) SeccionOperador(operador)
        Indicadores(m, aProgramas, { alIrA("red") })
        SeccionInternet(red ?: m?.red, antenaAbierta, usoAntena, usoError, alAlternarAntena)
        SeccionDiscos(m) { alIrA("almacenamiento") }
        if (descargas != null) SeccionDescargas(descargas, alVerDescargas, alAccionTorrent)
        SeccionServicios(servicios, alAbrirServicio, alControlar)
        TarjetaProcesos(procesos, orden, abiertos, alCambiarOrden, alAlternarProcesos, procSeleccionado, procDetalle, alElegirProceso)
    }
}

@Composable
private fun AvisoVersion(url: String, actualizando: String?, alActualizar: () -> Unit) {
    val forma = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(forma)
            .border(1.dp, Paleta.Celeste.copy(alpha = 0.55f), forma)
            .background(Paleta.Celeste.copy(alpha = 0.10f))
            .clickable {
                alActualizar()
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Iconos.Descarga, contentDescription = null, tint = Paleta.Celeste, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Hay una versión nueva de la app", color = Paleta.Texto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (actualizando != null) Text(actualizando, color = Paleta.Suave, fontSize = 12.sp)
            val pct = Regex("""Descargando (\d+) %""").find(actualizando.orEmpty())?.groupValues?.get(1)?.toIntOrNull()
            if (pct != null) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)), color = Paleta.Celeste, trackColor = Paleta.Celeste.copy(alpha = 0.18f))
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(if (actualizando?.startsWith("Descargando") == true || actualizando?.startsWith("Preparando") == true) "…" else "Actualizar", color = Paleta.Celeste, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Resumen(m: Metricas?, alIrA: (String) -> Unit) {

    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Chip(Iconos.Globo, m?.ips?.let { textoIps(it) } ?: "…", Modifier.clip(RoundedCornerShape(99.dp)).clickable { alIrA("red") })
        Chip(Iconos.Reloj, "Encendido " + (m?.uptime?.let { fmtUptimeCorto(it) } ?: "…"), Modifier.clip(RoundedCornerShape(99.dp)).clickable { alIrA("servidor") })
    }
}

@Composable
private fun Indicadores(m: Metricas?, alProgramas: (String) -> Unit, alRed: () -> Unit) {
    val t = m?.temp
    val c = m?.cpu
    val r = m?.ram
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Indicador(
                "TEMPERATURA", Iconos.Termometro,
                if (t != null) "${t.roundToInt()} °C" else "n/d",
                if (t != null) (if (t >= 80) "Muy caliente" else if (t >= 65) "Caliente" else "Normal") else "",
                (t ?: 0.0) / 90.0, if (t != null) nivelDe(t, 65.0, 80.0) else Nivel.OK, Modifier.weight(1f), alTocar = { alProgramas("cpu") },
            )
            Indicador(
                "PROCESADOR", Iconos.Procesador,
                if (c != null) "${c.percent.roundToInt()} %" else "n/d",
                if (c != null) (if (c.percent >= 85) "Muy ocupado" else if (c.percent >= 40) "Ocupado" else "Tranquilo") else "",
                (c?.percent ?: 0.0) / 100.0, if (c != null) nivelDe(c.percent) else Nivel.OK, Modifier.weight(1f), alTocar = { alProgramas("cpu") },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Indicador(
                "MEMORIA", Iconos.Memoria,
                if (r != null) "${r.percent.roundToInt()} %" else "n/d",
                if (r != null) "${fmtMem(r.used).removeSuffix(" GB")} / ${fmtMem(r.total)}" else "",
                (r?.percent ?: 0.0) / 100.0, if (r != null) nivelDe(r.percent, 70.0, 90.0) else Nivel.OK, Modifier.weight(1f), alTocar = { alProgramas("ram") },
            )

            val red = m?.red
            Indicador(
                "INTERNET", Iconos.Descarga,
                if (red != null) "↓ ${fmtVel(red.baja.toDouble())}" else "n/d",
                if (red != null) "↑ ${fmtVel(red.sube.toDouble())}" else "",
                (red?.baja ?: 0L) / 12_500_000.0, Nivel.OK, Modifier.weight(1f), alTocar = alRed,
            )
        }
    }
}

@Composable
private fun SeccionInternet(red: RedInternet?, abierta: String?, uso: UsoAntena?, usoError: String?, alAlternar: (String) -> Unit) {
    val antenas = red?.interfaces.orEmpty()
    if (red == null || antenas.isEmpty()) return
    val tope = maxOf(1_048_576L, antenas.maxOf { it.baja }).toFloat()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.Bottom) {
            Text("Internet", color = Paleta.Texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("↓ ${fmtVel(red.baja.toDouble())}  ↑ ${fmtVel(red.sube.toDouble())}", color = Paleta.Suave, fontSize = 12.sp)
        }
        antenas.forEach { a ->
            val abiertaEsta = abierta == a.id
            Tarjeta(Modifier.fillMaxWidth().clickable { alAlternar(a.id) }, relleno = 14.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(a.nombre, color = Paleta.Texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(if (a.ssid != null) "«${a.ssid}»" + (if (a.banda != null) " · ${a.banda}" else "") else "sin red", color = Paleta.Suave, fontSize = 12.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("↓ ${fmtVel(a.baja.toDouble())}", color = Paleta.Texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text("↑ ${fmtVel(a.sube.toDouble())}", color = Paleta.Suave, fontSize = 12.sp)
                        }
                    }
                    LinearProgressIndicator(
                        progress = { (a.baja / tope).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = Paleta.Celeste, trackColor = Paleta.Celeste.copy(alpha = 0.18f),
                    )
                    if (abiertaEsta) {
                        val propio = uso != null && uso.antena == a.id
                        when {
                            usoError != null && !propio -> Text(usoError, color = Paleta.Aviso, fontSize = 12.sp)
                            !propio -> Text("Mirando qué programas la usan… (unos 2 s)", color = Paleta.Suave, fontSize = 12.sp)
                            uso!!.procesos.isEmpty() -> Text("Ningún programa con conexiones TCP activas por esta antena ahora. ${uso.nota}", color = Paleta.Suave, fontSize = 12.sp)
                            else -> {
                                uso.procesos.forEach { p ->
                                    Row(Modifier.fillMaxWidth()) {
                                        Text(p.proceso + if (p.pids > 1) " ×${p.pids}" else "", color = Paleta.Suave, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("↓ ${fmtVel(p.baja.toDouble())}  ↑ ${fmtVel(p.sube.toDouble())}", color = Paleta.Texto, fontSize = 13.sp)
                                    }
                                }
                                Text(uso.nota, color = Paleta.Suave, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SeccionDiscos(m: Metricas?, alTocar: () -> Unit = {}) {
    val discos = m?.discos.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.Bottom) {
            Text("Discos", color = Paleta.Texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("qué tan ocupados están ahora", color = Paleta.Suave, fontSize = 12.sp)
        }
        if (discos.isEmpty()) {

            val d = m?.disk
            if (d != null) TarjetaDisco(DiscoEstado(rol = "Disco del sistema", espacio = d), alTocar)
            m?.movies?.let { TarjetaDisco(DiscoEstado(rol = "Disco de películas", espacio = it), alTocar) }
            if (d == null) Text("Cargando…", color = Paleta.Suave, fontSize = 13.sp, modifier = Modifier.padding(4.dp))
        }
        discos.forEach { TarjetaDisco(it, alTocar) }
    }
}

@Composable
private fun TarjetaDisco(d: DiscoEstado, alTocar: () -> Unit = {}) {
    val a = d.activo ?: 0.0
    val mueve = (d.lee ?: 0.0) + (d.escribe ?: 0.0) > 0.0
    Tarjeta(Modifier.fillMaxWidth().clickable(onClickLabel = "Ver almacenamiento", onClick = alTocar), relleno = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Iconos.Disco, contentDescription = null, tint = Paleta.Suave, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(7.dp))
            Text(d.rol.uppercase(), color = Paleta.Suave, fontSize = 10.5.sp, letterSpacing = 1.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (d.tipo.isNotBlank()) {
                val forma = RoundedCornerShape(99.dp)
                Text(
                    if (d.tipo == "HDD") "Disco duro" else "SSD",
                    color = Paleta.Suave, fontSize = 10.sp,
                    modifier = Modifier.clip(forma).border(1.dp, Paleta.Borde, forma).padding(horizontal = 8.dp, vertical = 1.dp),
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        if (d.activo != null) {
            Text("${a.roundToInt()} %", color = Paleta.Texto, fontSize = 23.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(
                (if (d.smart != null) "Autoprueba SMART en curso · falta ${d.smart} %" else estadoDisco(a)) + if (mueve) " · lee ${fmtVel(d.lee)} · escribe ${fmtVel(d.escribe)}" else "",
                color = Paleta.Suave, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            BarraFina((a / 100.0).toFloat(), nivelDe(a, 50.0, 85.0))
        }
        d.espacio?.let { e ->
            Spacer(Modifier.height(if (d.activo != null) 8.dp else 0.dp))
            if (d.activo != null) {

                Row {
                    Text("Espacio: ${fmtMem(e.used)} usados de ${fmtMem(e.total)}", color = Paleta.Suave, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text("${e.percent.roundToInt()} %", color = Paleta.Suave, fontSize = 12.sp)
                }
                Text("${fmtMem(e.total - e.used)} libres", color = Paleta.Texto, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(5.dp))
                BarraFina((e.percent / 100.0).toFloat(), nivelDe(e.percent, 80.0, 92.0), alto = 3.dp)
            } else {
                Text("${e.percent.roundToInt()} % ocupado", color = Paleta.Texto, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
                Text("${fmtMem(e.total - e.used)} libres de ${fmtMem(e.total)}", color = Paleta.Suave, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                BarraFina((e.percent / 100.0).toFloat(), nivelDe(e.percent, 80.0, 92.0))
            }
        }
    }
}

@Composable
private fun Indicador(
    titulo: String,
    icono: ImageVector,
    valor: String,
    detalle: String,
    fraccion: Double,
    nivel: Nivel,
    modifier: Modifier,
    lineasDetalle: Int = 1,
    alTocar: (() -> Unit)? = null,
) {
    Tarjeta((if (alTocar != null) modifier.clickable(onClickLabel = "Ver detalle", onClick = alTocar) else modifier)
        .semantics(mergeDescendants = true) { contentDescription = "$titulo: $valor" + (if (detalle.isNotBlank()) ", $detalle" else "") + (if (nivel == Nivel.AVISO) ", aviso" else if (nivel == Nivel.ALTO) ", crítico" else "") }, relleno = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icono, contentDescription = null, tint = Paleta.Suave, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(7.dp))
            Text(titulo, color = Paleta.Suave, fontSize = 10.5.sp, letterSpacing = 1.sp, maxLines = 1)
        }
        Spacer(Modifier.height(2.dp))
        Text(valor, color = if (nivel == Nivel.OK) Paleta.Texto else nivel.color(), fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(detalle.ifBlank { " " }, color = if (nivel == Nivel.OK) Paleta.Suave else nivel.color(), fontSize = 12.sp, maxLines = lineasDetalle, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        BarraFina(fraccion.toFloat(), nivel)
    }
}

@Composable
private fun SeccionDescargas(d: Descargas, alVer: () -> Unit, alAccion: (String, String) -> Unit) {
    val bajando = d.torrents.filter { it.progreso < 100.0 }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.Bottom) {
            Text("Descargas", color = Paleta.Texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("↓ ${fmtVel(d.bajada.toDouble())}  ↑ ${fmtVel(d.subida.toDouble())}", color = Paleta.Suave, fontSize = 12.sp)
        }
        Tarjeta(Modifier.fillMaxWidth().clickable { alVer() }, relleno = 14.dp) {
            when {
                d.error.isNotBlank() -> Text(d.error, color = Paleta.Suave, fontSize = 13.sp)
                bajando.isEmpty() && d.enProceso.isEmpty() -> Text("No hay nada bajando ni en proceso.", color = Paleta.Suave, fontSize = 13.sp)
            }
            bajando.take(5).forEachIndexed { i, t ->
                if (i > 0) Spacer(Modifier.height(12.dp))
                Text(t.nombre, color = Paleta.Texto, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                BarraFina((t.progreso / 100.0).toFloat(), Nivel.OK)
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${t.progreso.toInt()} % · ${fmtMem(t.hecho)} de ${fmtMem(t.tam)} · " +
                            if (t.grupo == "baja") "↓ ${fmtVel(t.bajada.toDouble())} · falta ${fmtFalta(t.eta)}" else t.estado,
                        color = Paleta.Suave, fontSize = 12.sp, modifier = Modifier.weight(1f),
                    )
                    if (t.hash.isNotBlank()) {
                        val pausado = t.grupo == "pausa"
                        Text(
                            if (pausado) "Reanudar" else "Pausar",
                            color = Paleta.Celeste, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(99.dp))
                                .clickable(role = androidx.compose.ui.semantics.Role.Button) { alAccion(t.hash, if (pausado) "reanudar" else "pausar") }
                                .minimumInteractiveComponentSize()
                                .padding(horizontal = 10.dp),
                        )
                    }
                }
            }
            if (bajando.size > 5) {
                Spacer(Modifier.height(10.dp))
                Text("y ${bajando.size - 5} más", color = Paleta.Suave, fontSize = 12.sp)
            }
            if (d.enProceso.isNotEmpty()) {
                if (bajando.isNotEmpty()) Spacer(Modifier.height(14.dp))
                Text("EN PROCESO (DISCO DEL SISTEMA)", color = Paleta.Suave, fontSize = 10.5.sp, letterSpacing = 1.sp)
                d.enProceso.take(6).forEach { p ->
                    Spacer(Modifier.height(8.dp))
                    Text((if (p.serie) "Episodio · " else "") + p.nombre, color = Paleta.Texto, fontSize = 13.sp)
                    Text(etapaEnProceso(p.estado), color = if (p.estado == "revisar") Paleta.Aviso else Paleta.Suave, fontSize = 12.sp)
                }
            }
        }
    }
}

private fun etapaEnProceso(estado: String) = when (estado) {
    "bajando" -> "Descargando"
    "ordenando" -> "Ordenando"
    "convirtiendo" -> "Pasando a MKV"
    "subtitulos" -> "Buscando subtítulo en español"
    "incrustando" -> "Incrustando el subtítulo"
    "listo" -> "Lista: se guarda en el disco de películas"
    "revisar" -> "Revisar en el panel"
    else -> estado
}

@Composable
private fun SeccionServicios(
    servicios: List<ServicioEstado>,
    alAbrir: (ServicioEstado) -> Unit,
    alControlar: (ServicioEstado) -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.Bottom) {
            Text("Servicios", color = Paleta.Texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        if (servicios.isEmpty()) {
            Text("Cargando servicios…", color = Paleta.Suave, fontSize = 13.sp, modifier = Modifier.padding(4.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            servicios.forEach { FilaServicio(it, alAbrir, alControlar) }
        }
    }
}

@Composable
private fun FilaServicio(s: ServicioEstado, alAbrir: (ServicioEstado) -> Unit, alControlar: (ServicioEstado) -> Unit) {
    val forma = RoundedCornerShape(16.dp)
    val abre = s.web && s.activo
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .alpha(if (s.activo) 1f else 0.9f)
            .clip(forma)
            .background(Paleta.Tarjeta.copy(alpha = 0.82f))
            .border(1.dp, Paleta.Borde, forma),
    ) {
        Row(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clickable { if (abre) alAbrir(s) else alControlar(s) }
                .padding(start = 12.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x29E8955F)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(iconoDeServicio(s.icono), contentDescription = null, tint = Color(0xFFF5C9AD), modifier = Modifier.size(20.dp))
                }
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .offset(3.dp, 3.dp)
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(Paleta.Tarjeta)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(if (s.activo) Paleta.Ok else Color(0xFF64748B)),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(s.nombre, color = Paleta.Texto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (s.activo) s.descripcion.ifBlank { "Funcionando" } else "Detenido",
                    color = Paleta.Suave, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(Paleta.Borde))
        Box(
            Modifier
                .width(48.dp)
                .fillMaxHeight()
                .clickable { alControlar(s) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Iconos.Ajustes, contentDescription = "Controles de ${s.nombre}", tint = Paleta.Suave, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun TarjetaProcesos(
    procesos: Procesos?,
    orden: String,
    abiertos: Boolean,
    alCambiarOrden: (String) -> Unit,
    alAlternar: () -> Unit,
    seleccionado: String? = null,
    detalle: DetalleGrupo? = null,
    alElegir: (String) -> Unit = {},
) {
    Tarjeta {

        Row(verticalAlignment = Alignment.Bottom) {
            Text("Programas", color = Paleta.Texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(8.dp))
            Text("lo que más consume", color = Paleta.Suave, fontSize = 12.sp, modifier = Modifier.padding(bottom = 2.dp))
        }
        Spacer(Modifier.height(10.dp))
        Segmento(orden) { alCambiarOrden(it) }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            Text("PROGRAMA", color = Paleta.Tenue, fontSize = 10.sp, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
            Text("CPU", color = Paleta.Tenue, fontSize = 10.sp, letterSpacing = 0.5.sp, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.width(84.dp))
            Text("MEMORIA", color = Paleta.Tenue, fontSize = 10.sp, letterSpacing = 0.5.sp, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.width(66.dp))
        }
        val items = procesos?.items.orEmpty()
        if (items.isEmpty()) {
            Text("Cargando…", color = Paleta.Suave, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
        }
        items.forEachIndexed { i, p ->
            if (i > 0) Divisor()
            FilaProceso(p) { alElegir(p.nombre) }
            if (p.nombre == seleccionado) DetalleProceso(detalle)
        }
        if ((procesos?.grupos ?: 0) > 5) {
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, Paleta.Borde, RoundedCornerShape(10.dp))
                    .heightIn(min = 48.dp)
                    .clickable { alAlternar() },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (abiertos) "Ver menos" else "Ver todos (${procesos?.grupos})",
                    color = Paleta.Texto, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun FilaProceso(p: Proceso, alTocar: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().clickable { alTocar() }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(p.nombre, color = Paleta.Texto, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (p.n > 1) Text(" ×${p.n}", color = Paleta.Suave, fontSize = 12.sp)
        }
        Column(Modifier.width(84.dp), horizontalAlignment = Alignment.End) {
            Text(String.format(Locale.US, "%.1f%%", p.cpu), color = Paleta.Suave, fontSize = 12.5.sp)
            Spacer(Modifier.height(3.dp))
            BarraFina((p.cpu / 100.0).toFloat(), nivelDe(p.cpu), Modifier.padding(start = 12.dp), alto = 4.dp)
        }
        Text(fmtMem(p.ram), color = Paleta.Suave, fontSize = 12.5.sp, textAlign = TextAlign.End, modifier = Modifier.width(66.dp))
    }
}

@Composable
private fun DetalleProceso(d: DetalleGrupo?) {
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (d == null) {
            Text("Leyendo…", color = Paleta.Suave, fontSize = 12.sp)
            return@Column
        }
        Text("AHORA", color = Paleta.Tenue, fontSize = 10.sp, letterSpacing = 1.sp)
        val ahora = if (d.activo.isEmpty()) listOf("Sin información de este servicio.") else d.activo
        ahora.forEach { Text(it, color = Paleta.Texto, fontSize = 13.sp) }
        if (d.procesos.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text("PROCESOS", color = Paleta.Tenue, fontSize = 10.sp, letterSpacing = 1.sp)
            d.procesos.forEach { p ->
                Text(p.cmd.ifBlank { "proceso ${p.pid}" }, color = Paleta.Texto, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                val io = if (p.lee != null) " · disco ↓${fmtVelDisco(p.lee)} ↑${fmtVelDisco(p.escribe)}" else ""
                Text(
                    String.format(Locale.US, "CPU %.1f%%", p.cpu) + " · ${fmtMem(p.ram)} · ${p.hilos} hilos · activo ${fmtActivo(p.activoSeg)}" + io,
                    color = Paleta.Suave, fontSize = 11.5.sp,
                )
            }
        }
        if (d.puede.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text("PUEDE ESTAR HACIENDO", color = Paleta.Tenue, fontSize = 10.sp, letterSpacing = 1.sp)
            d.puede.forEach { Text("• $it", color = Paleta.Suave, fontSize = 12.5.sp) }
        }
    }
}

@Composable
private fun Segmento(actual: String, alCambiar: (String) -> Unit) {
    val forma = RoundedCornerShape(99.dp)
    Row(Modifier.clip(forma).border(1.dp, Paleta.Borde, forma)) {
        listOf("Procesador" to "cpu", "Memoria" to "ram").forEach { (texto, clave) ->
            Box(
                Modifier
                    .background(if (actual == clave) Color(0x4DD97B45) else Color.Transparent)
                    .heightIn(min = 44.dp)
                    .clickable { alCambiar(clave) }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(texto, color = if (actual == clave) Color.White else Paleta.Suave, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private fun horaIncidente(ts: Long) = java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.getDefault()).format(java.util.Date(ts * 1000))

@Composable
private fun SeccionOperador(o: OperadorEstado) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.Bottom) {
            Text("Operador", color = Paleta.Texto, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(
                if (o.abiertos == 0) "Todo en orden" else "${o.abiertos} sin resolver",
                color = if (o.abiertos == 0) Paleta.Ok else Paleta.Alto, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            )
        }
        Tarjeta(Modifier.fillMaxWidth(), relleno = 14.dp) {
            val informe = o.informe
            if (informe != null) {
                Text("Informe · ${horaIncidente(informe.ts)}", color = Paleta.Suave, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                Text(informe.texto, color = Paleta.Texto, fontSize = 13.sp)
            }
            if (o.ultimos.isEmpty()) {
                if (informe != null) Spacer(Modifier.height(8.dp))
                Text("Sin incidentes registrados.", color = Paleta.Suave, fontSize = 13.sp)
            }
            o.ultimos.take(4).forEach { i ->
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(i.objetivo, color = Paleta.Texto, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    Text(
                        if (i.resuelto != null) "resuelto" else "abierto",
                        color = if (i.resuelto != null) Paleta.Ok else Paleta.Alto, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    )
                }
                Text("${horaIncidente(i.ts)} · ${i.problema}", color = Paleta.Suave, fontSize = 12.sp)
                if (i.acciones.isNotEmpty()) Text(i.acciones.joinToString("; "), color = Paleta.Tenue, fontSize = 12.sp)
            }
        }
    }
}

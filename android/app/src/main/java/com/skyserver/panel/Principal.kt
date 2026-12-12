package com.skyserver.panel

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private val SECCIONES: List<Pair<String, ImageVector>>
    get() = listOf(
        "Inicio" to Iconos.Inicio,
        "Sistema" to Iconos.Sistema,
        "Medios" to Iconos.Medios,
        "IA" to Iconos.IA,
        "Trades" to Iconos.Trades,
        "Ajustes" to Iconos.Ajustes,
    )

private val GRUPO_DE_TAB = mapOf(

    "sistema" to "Sistema", "usb" to "Sistema", "discos" to "Sistema", "almacenamiento" to "Sistema", "servicios" to "Sistema",
    "jellyfin" to "Sistema", "kodi" to "Sistema", "audiolibros" to "Sistema", "navidrome" to "Sistema", "ollama" to "Sistema",
    "qbittorrent" to "Medios", "modelos" to "IA", "chat" to "IA", "admin" to "IA",
    "openwebui" to "Ajustes", "libre" to "Ajustes", "wifi" to "Ajustes", "red" to "Ajustes",
)

@Composable
fun Principal(vm: AppState) {
    val contexto = LocalContext.current
    val selector = rememberSelectorArchivos()
    var seccion by remember { mutableStateOf("Inicio") }
    var servicio by remember { mutableStateOf<Pair<String, String>?>(null) }
    var confirmarSalir by remember { mutableStateOf(false) }
    var ultimoAtras by remember { mutableStateOf(0L) }
    val metricas by vm.metricas.collectAsState()
    val error by vm.error.collectAsState()

    val panel = remember {
        PanelWeb(contexto, vm.base, selector, alActualizar = { vm.actualizarApp() }, estadoActualizar = { vm.actualizando.value.orEmpty() }, alCaducar = { vm.sesionCaducada() }) { url, titulo ->
            val destino = url.toHttpUrlOrNull()?.host
            val servidor = vm.hostDelServidor()
            val mismoDominio = servidor.any { it.isLetter() } && servidor.count { it == '.' } >= 2 && destino?.endsWith("." + servidor.substringAfter('.')) == true
            if (titulo.contains("Jellyfin", ignoreCase = true)) {
                abrirEnNavegador(contexto, url)
            } else if (destino != null && (destino == servidor || mismoDominio)) {
                servicio = titulo to url
            } else {

                try {
                    contexto.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                } catch (e: Exception) {   }
            }
        }
    }
    DisposableEffect(panel) { onDispose { panel.destruir() } }

    LaunchedEffect(seccion) {
        vm.enInicio = seccion == "Inicio"
        if (seccion == "Inicio") vm.refrescarYa() else panel.irAGrupo(seccion)
    }

    BackHandler(enabled = servicio == null && seccion != "Inicio") {

        panel.atras { atendido -> if (!atendido) seccion = "Inicio" }
    }

    BackHandler(enabled = servicio == null && seccion == "Inicio") {
        val ahora = System.currentTimeMillis()
        if (ahora - ultimoAtras < 2000) {
            (contexto as? android.app.Activity)?.finish()
        } else {
            ultimoAtras = ahora
            android.widget.Toast.makeText(contexto, "Pulsa otra vez para salir", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    if (confirmarSalir) {
        AlertDialog(
            onDismissRequest = { confirmarSalir = false },
            title = { Text("¿Cerrar sesión?") },
            text = { Text("Tendrás que escribir la contraseña de nuevo.") },
            confirmButton = { TextButton(onClick = { confirmarSalir = false; vm.cerrarSesion() }) { Text("Salir") } },
            dismissButton = { TextButton(onClick = { confirmarSalir = false }) { Text("Cancelar") } },
        )
    }

    androidx.compose.runtime.LaunchedEffect(servicio) {
        if (servicio != null) panel.webView.onPause() else panel.webView.onResume()
    }

    Box(Modifier.fillMaxSize().fondoPanel()) {
        MarcoPrincipal(
            host = metricas?.hostname.orEmpty(),
            conectado = error == null,
            metricas = metricas,
            seccion = seccion,
            alSalir = { confirmarSalir = true },
            alElegir = { seccion = it },
        ) {
            if (seccion == "Inicio") {
                HomeScreen(
                    vm = vm,
                    alAbrirServicio = { s ->
                        val ruta = if (s.ruta.isBlank()) "" else s.ruta
                        val direccion = s.url.ifBlank { "http://${vm.hostDelServidor()}:${s.puerto}$ruta" }
                        if (s.nombre.contains("Jellyfin", ignoreCase = true)) abrirEnNavegador(contexto, direccion) else servicio = s.nombre to direccion
                    },
                    alVerAdminCompleto = {
                        seccion = "IA"
                        panel.irATab("admin")
                    },
                    alControlar = { s ->
                        seccion = GRUPO_DE_TAB[s.tab] ?: "Sistema"
                        panel.irATab(s.tab)
                    },
                    alIrA = { id ->
                        seccion = GRUPO_DE_TAB[id] ?: "Sistema"
                        panel.irATab(id)
                    },
                    alVerDescargas = {
                        seccion = "Medios"
                        panel.irATab("qbittorrent")
                    },
                )
            } else {
                PanelOps(panel)
            }
        }

        androidx.compose.runtime.LaunchedEffect(servicio != null) {
            if (servicio != null) panel.webView.onPause() else panel.webView.onResume()
            vm.enInicio = servicio == null && seccion == "Inicio"
        }
        servicio?.let { (titulo, url) ->
            ServicioScreen(titulo = titulo, url = url, vm = vm, selector = selector, alCerrar = { servicio = null })
        }
    }
}

@Composable
fun MarcoPrincipal(
    host: String,
    conectado: Boolean,
    metricas: Metricas?,
    seccion: String,
    alSalir: () -> Unit,
    alElegir: (String) -> Unit,
    contenido: @Composable () -> Unit,
) {
    val tecladoVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.statusBarsPadding()) {
            BarraSuperior(
                host = host,
                conectado = conectado,
                metricas = metricas,
                mostrarMini = seccion != "Inicio",
                alSalir = alSalir,
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { contenido() }
        if (!tecladoVisible) NavigationBar(containerColor = Color(0xF7090A14), tonalElevation = 0.dp) {
            SECCIONES.forEach { (nombre, icono) ->
                NavigationBarItem(
                    selected = seccion == nombre,
                    onClick = { alElegir(nombre) },
                    icon = { Icon(icono, contentDescription = nombre) },
                    label = { Text(nombre, fontSize = 11.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Paleta.Celeste,
                        selectedTextColor = Color.White,
                        unselectedIconColor = Paleta.Suave,
                        unselectedTextColor = Paleta.Suave,
                        indicatorColor = Color(0x2E8B7CFF),
                    ),
                )
            }
        }
    }
}

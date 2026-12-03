package com.skyserver.panel

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.graphics.Bitmap
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

@Composable
fun ServicioScreen(
    titulo: String,
    url: String,
    vm: AppState,
    selector: SelectorArchivos,
    alCerrar: () -> Unit,
) {
    val contexto = LocalContext.current
    var vistaCompleta by remember { mutableStateOf<View?>(null) }
    var cierraVistaCompleta by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var cargando by remember { mutableStateOf(true) }
    var fallo by remember { mutableStateOf<String?>(null) }
    val esJellyfin = titulo.contains("Jellyfin", ignoreCase = true)
    var preparando by remember { mutableStateOf(esJellyfin) }
    val paginaPrevia = remember { kotlinx.coroutines.CompletableDeferred<Unit>() }

    val web = remember {
        crearWebView(contexto, selector, zoom = false) { vista, cb ->
            vistaCompleta = vista
            cierraVistaCompleta = cb
        }.also { wv ->
            wv.webViewClient = object : WebViewClient() {

                override fun shouldOverrideUrlLoading(view: WebView?, request: android.webkit.WebResourceRequest?): Boolean {
                    val destino = request?.url?.toString()
                    if (request?.isForMainFrame != true || request.isRedirect || !abrirFuera(destino, url)) return false
                    abrirEnNavegador(contexto, destino!!)
                    return true
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    cargando = true
                    fallo = null
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    if (preparando) { paginaPrevia.complete(Unit); return }
                    cargando = false
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: android.webkit.WebResourceRequest?,
                    error: android.webkit.WebResourceError?,
                ) {
                    if (request?.isForMainFrame == true) fallo = "No se pudo abrir $titulo. ¿Está iniciado el servicio?"
                }
            }
            if (!esJellyfin) wv.loadUrl(url)
        }
    }

    LaunchedEffect(esJellyfin) {
        if (!esJellyfin) return@LaunchedEffect
        try {
            val s = kotlinx.coroutines.withTimeoutOrNull(12000) { vm.sesionJellyfin() }
            if (s != null) {
                web.loadUrl(Uri.parse(url).buildUpon().encodedPath("/System/Info/Public").encodedQuery(null).fragment(null).build().toString())
                if (kotlinx.coroutines.withTimeoutOrNull(8000) { paginaPrevia.await() } != null) {
                    val js = jsCredencialesJellyfin(s.optString("ServerId"), s.optString("ServerName"), s.optString("UserId"), s.optString("AccessToken"))
                    kotlinx.coroutines.withTimeoutOrNull(3000) { kotlinx.coroutines.suspendCancellableCoroutine<Unit> { k -> web.evaluateJavascript(js) { if (k.isActive) k.resumeWith(Result.success(Unit)) } } }
                }
            }
        } finally {
            preparando = false
        }
        fallo = null
        web.loadUrl(url)
    }

    DisposableEffect(web) {
        onDispose {
            web.stopLoading()
            web.destroy()
        }
    }

    LaunchedEffect(vistaCompleta) {
        val ventana = (contexto as? Activity)?.window
        if (ventana != null) {
            val control = WindowCompat.getInsetsController(ventana, ventana.decorView)
            if (vistaCompleta != null) {
                control.hide(WindowInsetsCompat.Type.systemBars())
                control.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                control.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            (contexto as? Activity)?.window?.let { v -> WindowCompat.getInsetsController(v, v.decorView).show(WindowInsetsCompat.Type.systemBars()) }
        }
    }

    BackHandler {
        if (vistaCompleta != null) {
            cierraVistaCompleta?.onCustomViewHidden()
            vistaCompleta = null
        } else if (web.canGoBack()) {
            web.goBack()
        } else {
            alCerrar()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .fondoPanel(),
    ) {

        Box(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            },
        )
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
            BarraServicioVivo(
                titulo = titulo,
                vm = vm,
                alVolver = alCerrar,
                alRecargar = {
                    fallo = null
                    web.reload()
                },
                alNavegador = {
                    try {
                        contexto.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    } catch (e: Exception) {

                    }
                },
            )
            HorizontalDivider(color = Paleta.Borde)
            Box(Modifier.weight(1f).fillMaxWidth().navigationBarsPadding()) {
                AndroidView(factory = { web }, modifier = Modifier.fillMaxSize())
                if (cargando && fallo == null) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                        color = Paleta.Celeste,
                        trackColor = Color.Transparent,
                    )
                }
                fallo?.let { mensaje ->
                    Column(
                        Modifier.fillMaxSize().fondoPanel().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                    ) {
                        Text(mensaje, color = Paleta.Suave, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        BotonPrimario("Reintentar", Modifier.padding(top = 16.dp)) {
                            fallo = null
                            web.reload()
                        }
                    }
                }
            }
        }
        vistaCompleta?.let { vista ->
            AndroidView(
                factory = { vista.also { v -> (v.parent as? android.view.ViewGroup)?.removeView(v) } },
                modifier = Modifier.fillMaxSize().background(Color.Black),
            )
        }
    }
}

@Composable
private fun BarraServicioVivo(
    titulo: String,
    vm: AppState,
    alVolver: () -> Unit,
    alRecargar: () -> Unit,
    alNavegador: () -> Unit,
) {
    val metricas by vm.metricas.collectAsState()
    BarraServicio(titulo = titulo, metricas = metricas, alVolver = alVolver, alRecargar = alRecargar, alNavegador = alNavegador)
}

@Composable
fun BarraServicio(
    titulo: String,
    metricas: Metricas?,
    alVolver: () -> Unit,
    alRecargar: () -> Unit = {},
    alNavegador: () -> Unit = {},
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 2.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = alVolver) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = Paleta.Texto)
        }

        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f)) {
            val angosta = maxWidth < 380.dp
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    titulo,
                    color = Paleta.Texto,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                MiniMetricas(metricas, tamano = 12, separacion = 10, compacta = angosta)
            }
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = "Más opciones", tint = Paleta.Suave)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Recargar") }, onClick = { menu = false; alRecargar() })
                DropdownMenuItem(text = { Text("Abrir en el navegador") }, onClick = { menu = false; alNavegador() })
            }
        }
    }
}

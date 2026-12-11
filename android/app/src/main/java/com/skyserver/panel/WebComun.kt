package com.skyserver.panel

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

class SelectorArchivos {
    private var pendiente: ValueCallback<Array<Uri>>? = null
    var lanzador: ((Array<String>) -> Unit)? = null

    fun pedir(cb: ValueCallback<Array<Uri>>?): Boolean {
        val l = lanzador ?: return false
        pendiente?.onReceiveValue(null)
        pendiente = cb
        l(arrayOf("*/*"))
        return true
    }

    fun resultado(uris: List<Uri>) {
        pendiente?.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
        pendiente = null
    }
}

@Composable
fun rememberSelectorArchivos(): SelectorArchivos {
    val selector = remember { SelectorArchivos() }
    val lanzar = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        selector.resultado(uris)
    }
    selector.lanzador = { tipos -> lanzar.launch(tipos) }
    return selector
}

fun abrirEnNavegador(contexto: Context, url: String) {
    try {
        contexto.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {   }
}

fun versionInstaladaDe(contexto: Context): Long = try {
    val info = contexto.packageManager.getPackageInfo(contexto.packageName, 0)
    @Suppress("DEPRECATION")
    if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
} catch (e: Exception) {
    0L
}

class PuenteApp(
    private val contexto: Context,
    private val base: String,
    private val alAbrir: (String, String) -> Unit,
    private val alActualizar: () -> Unit = {},
    private val estadoActualizar: () -> String = { "" },
    private val alCaducar: () -> Unit = {},
    private val alFirmar: (String, String, String) -> Unit = { _, _, _ -> },
    private val alEmparejar: (String) -> Unit = {},
) {
    private val manejador = Handler(Looper.getMainLooper())

    @Volatile var paginaActual: String? = null

    private fun permitido() = mismoOrigen(paginaActual, base)

    @JavascriptInterface
    fun abrir(url: String, titulo: String) {
        if (!permitido()) return
        manejador.post { alAbrir(url, titulo) }
    }

    @JavascriptInterface
    fun navegador(url: String) {
        if (!permitido() || origenDe(url) == null) return
        manejador.post {
            try {
                contexto.startActivity(
                    android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (e: Exception) {   }
        }
    }

    @JavascriptInterface
    fun pegar(): String {
        if (!permitido()) return ""
        val m = contexto.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        return m.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(contexto)?.toString().orEmpty()
    }

    @JavascriptInterface
    fun notificar(titulo: String, texto: String) {
        if (!permitido()) return
        Notificaciones.mostrar(contexto, titulo, texto)
    }

    @JavascriptInterface
    fun versionApp(): Long = if (permitido()) versionInstaladaDe(contexto) else 0L

    @JavascriptInterface
    fun estadoActualizacion(): String = if (permitido()) estadoActualizar() else ""

    @JavascriptInterface
    fun actualizarApp() {
        if (!permitido()) return
        manejador.post { alActualizar() }
    }

    @JavascriptInterface
    fun sesionCaducada() {
        if (!permitido()) return
        manejador.post { alCaducar() }
    }

    @JavascriptInterface
    fun firmarAprobacion(id: String, canon: String, expira: String) {
        if (!permitido()) return
        manejador.post { alFirmar(id, canon, expira) }
    }

    @JavascriptInterface
    fun emparejarAprobador(codigo: String) {
        if (!permitido()) return
        manejador.post { alEmparejar(codigo) }
    }

    @JavascriptInterface
    fun copiar(texto: String) {
        if (!permitido()) return
        val m = contexto.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        m.setPrimaryClip(android.content.ClipData.newPlainText("svUBU", texto))
    }
}

@SuppressLint("SetJavaScriptEnabled")
fun crearWebView(
    contexto: Context,
    selector: SelectorArchivos,
    zoom: Boolean = false,
    pantallaCompleta: ((View?, WebChromeClient.CustomViewCallback?) -> Unit)? = null,
): WebView {
    val wv = WebView(contexto)
    CookieManager.getInstance().setAcceptCookie(true)
    CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)
    wv.setBackgroundColor(0xFF07080F.toInt())
    wv.settings.javaScriptEnabled = true
    wv.settings.domStorageEnabled = true
    wv.settings.mediaPlaybackRequiresUserGesture = false
    wv.settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
    wv.settings.useWideViewPort = true

    wv.settings.loadWithOverviewMode = zoom
    wv.settings.setSupportZoom(zoom)
    wv.settings.builtInZoomControls = zoom
    wv.settings.displayZoomControls = false
    wv.settings.allowFileAccess = false

    wv.isFocusable = true
    wv.isFocusableInTouchMode = true
    wv.overScrollMode = View.OVER_SCROLL_NEVER
    wv.settings.cacheMode = WebSettings.LOAD_DEFAULT

    wv.setDownloadListener { url, agente, disposicion, tipo, _ ->
        try {
            val nombre = URLUtil.guessFileName(url, disposicion, tipo)
            val pedido = DownloadManager.Request(Uri.parse(url))
                .addRequestHeader("Cookie", CookieManager.getInstance().getCookie(url) ?: "")
                .addRequestHeader("User-Agent", agente)
                .setTitle(nombre)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, nombre)
            (contexto.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(pedido)
            Toast.makeText(contexto, "Descargando $nombre", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(contexto, "No se pudo iniciar la descarga", Toast.LENGTH_SHORT).show()
        }
    }
    wv.webChromeClient = object : WebChromeClient() {
        override fun onShowFileChooser(
            webView: WebView?,
            filePathCallback: ValueCallback<Array<Uri>>?,
            fileChooserParams: FileChooserParams?,
        ): Boolean = selector.pedir(filePathCallback)

        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
            pantallaCompleta?.invoke(view, callback)
        }

        override fun onHideCustomView() {
            pantallaCompleta?.invoke(null, null)
        }
    }
    return wv
}

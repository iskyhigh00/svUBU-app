package com.skyserver.panel

import android.content.Context
import android.graphics.Bitmap
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject

private const val FORZAR_MODO_APP = """
(function () {
  if (document.documentElement.classList.contains('app') || document.getElementById('svubu-app')) return;
  var s = document.createElement('style'); s.id = 'svubu-app';
  s.textContent = '.topbar,.bottomnav,#home{display:none!important}body{padding:0 0 12px!important}main{padding:0 12px!important}.ops-title{display:none}.dock{bottom:10px!important}';
  document.head.appendChild(s); document.documentElement.classList.add('app');
})();
"""

class PanelWeb(
    contexto: Context,
    private val base: String,
    selector: SelectorArchivos,
    alActualizar: () -> Unit,
    estadoActualizar: () -> String = { "" },
    alCaducar: () -> Unit = {},
    alAbrir: (String, String) -> Unit,
) {
    var cargando by mutableStateOf(true)
    var fallo by mutableStateOf<String?>(null)
    private var listo = false
    private var pendiente: String? = null

    val webView: WebView = crearWebView(contexto, selector).also { wv ->
        val aprobador = (contexto as? androidx.fragment.app.FragmentActivity)?.let { Aprobador(it) }
        val alFirmar = { id: String, canon: String, expira: String ->
            val q = JSONObject.quote(id)
            if (aprobador == null) ejecutar("window.__aprobFirma && __aprobFirma($q, '', 'La huella no está disponible aquí.');")
            else aprobador.firmar(id, canon, expira,
                { firma -> ejecutar("window.__aprobFirma && __aprobFirma($q, ${JSONObject.quote(firma)}, null);") },
                { m -> ejecutar("window.__aprobFirma && __aprobFirma($q, '', ${JSONObject.quote(m ?: "Cancelado.")});") })
        }
        val alEmparejar = { codigo: String ->
            if (aprobador == null) ejecutar("window.__aprobEmpar && __aprobEmpar(false, 'La huella no está disponible aquí.');")
            else aprobador.emparejar(codigo,
                { ejecutar("window.__aprobEmpar && __aprobEmpar(true, null);") },
                { m -> ejecutar("window.__aprobEmpar && __aprobEmpar(false, ${JSONObject.quote(m ?: "Cancelado.")});") })
        }
        val puente = PuenteApp(contexto, base, alAbrir, alActualizar, estadoActualizar, alCaducar, alFirmar, alEmparejar)
        wv.addJavascriptInterface(puente, "AndroidApp")
        wv.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                puente.paginaActual = url
                cargando = true
                fallo = null
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString()
                if (request?.isForMainFrame != true || request.isRedirect || !abrirFuera(url, base)) return false
                abrirEnNavegador(contexto, url!!)
                return true
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                puente.paginaActual = url
                cargando = false
                listo = true

                view?.evaluateJavascript(FORZAR_MODO_APP, null)
                pendiente?.let { ejecutar(it) }
                pendiente = null
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) {
                    fallo = "No se pudo cargar el panel. Revisa la conexión con el servidor."
                    listo = false
                }
            }
        }
        wv.loadUrl("$base/?app=1")
    }

    fun irAGrupo(grupo: String) {
        val g = JSONObject.quote(grupo)

        ejecutar(
            "if (window.svubuIrAGrupo) { svubuIrAGrupo($g); } else { var b = document.querySelector('#tabs button[data-group=' + JSON.stringify($g) + ']'); if (b) b.click(); }",
        )
    }

    fun irATab(id: String) = ejecutar("window.svubuIrATab && svubuIrATab(${JSONObject.quote(id)});")

    fun atras(alTerminar: (Boolean) -> Unit) {
        webView.evaluateJavascript("(window.svubuAtras ? svubuAtras() : false)") { alTerminar(it == "true") }
    }

    fun recargar() {
        fallo = null
        webView.reload()
    }

    private fun ejecutar(codigo: String) {
        if (listo) webView.evaluateJavascript(codigo, null) else pendiente = codigo
    }

    fun destruir() {
        webView.stopLoading()
        webView.destroy()
    }
}

@Composable
fun PanelOps(panel: PanelWeb) {
    DisposableEffect(panel) {
        panel.webView.onResume()
        onDispose { panel.webView.onPause() }
    }
    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { panel.webView.also { v -> (v.parent as? android.view.ViewGroup)?.removeView(v) } },
            modifier = Modifier.fillMaxSize(),
        )
        if (panel.cargando && panel.fallo == null) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                color = Paleta.Celeste,
                trackColor = Color.Transparent,
            )
        }
        val f = panel.fallo
        if (f != null) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(f, color = Paleta.Suave, fontSize = 14.sp)
                BotonPrimario("Reintentar", Modifier.padding(top = 16.dp)) { panel.recargar() }
            }
        }
    }
}

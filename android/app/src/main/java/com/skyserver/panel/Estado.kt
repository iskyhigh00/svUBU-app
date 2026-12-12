package com.skyserver.panel

import android.app.Application
import android.content.Context
import android.webkit.CookieManager
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex

class AppState(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("skyserver", Context.MODE_PRIVATE)
    private var api: Api? = null
    private var sondeo: Job? = null
    private var sondeoRed: Job? = null
    private var sondeoUso: Job? = null
    private var vuelta = 0

    val sesion = mutableStateOf(false)

    val aviso = MutableStateFlow<String?>(null)
    private val candado = Mutex()
    val metricas = MutableStateFlow<Metricas?>(null)
    val procesos = MutableStateFlow<Procesos?>(null)
    val servicios = MutableStateFlow<List<ServicioEstado>>(emptyList())

    val descargas = MutableStateFlow<Descargas?>(null)

    val torrentPedido = MutableStateFlow<TorrentPedido?>(null)

    val mensajeTorrent = MutableStateFlow<String?>(null)
    val error = MutableStateFlow<String?>(null)

    val versionNueva = MutableStateFlow<String?>(null)

    val actualizando = MutableStateFlow<String?>(null)

    val claveParaHuella = MutableStateFlow<String?>(null)
    val orden = MutableStateFlow("cpu")
    val procesosAbiertos = MutableStateFlow(false)

    val procSeleccionado = MutableStateFlow<String?>(null)
    val procDetalle = MutableStateFlow<DetalleGrupo?>(null)

    val admin = MutableStateFlow<AdminEstado?>(null)
    val adminPensando = MutableStateFlow(false)

    val operador = MutableStateFlow<OperadorEstado?>(null)

    val red = MutableStateFlow<RedInternet?>(null)
    val antenaAbierta = MutableStateFlow<String?>(null)
    val usoAntena = MutableStateFlow<UsoAntena?>(null)
    val usoError = MutableStateFlow<String?>(null)

    fun alternarAntena(id: String) {
        sondeoUso?.cancel()
        usoAntena.value = null
        usoError.value = null
        if (antenaAbierta.value == id) { antenaAbierta.value = null; return }
        antenaAbierta.value = id
        sondeoUso = viewModelScope.launch {
            while (isActive && antenaAbierta.value == id) {
                val a = api ?: break
                if (enInicio) {
                    try {
                        val u = a.usoAntena(id)
                        if (antenaAbierta.value == id) { usoAntena.value = u; usoError.value = null }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        usoError.value = e.message ?: "No se pudo leer"
                    }
                }
                delay(4000)
            }
        }
    }

    @Volatile
    var enInicio = true

    val base: String get() = api?.base ?: ""

    fun hostDelServidor(): String = api?.host ?: ""

    init {

        CookieManager.getInstance().removeAllCookies(null)
    }

    fun direccionGuardada(): String = prefs.getString("base", "") ?: ""

    fun recientes(): List<String> = (prefs.getString("recientes", "") ?: "").split("\n").filter { it.isNotBlank() }

    private fun recordar(direccion: String) {
        val d = direccion.trim()
        val nuevas = (listOf(d) + recientes().filter { it != d }).take(6)
        prefs.edit().putString("recientes", nuevas.joinToString("\n")).apply()
    }

    suspend fun iniciar(direccion: String, clave: String): String? {
        val b = normalizarBase(direccion) ?: return "La dirección no es válida."
        val nueva = Api(b)
        return try {
            nueva.login(clave)
            api = nueva
            prefs.edit().putString("base", direccion.trim()).apply()
            recordar(direccion)

            viewModelScope.launch {
                comprobarVersion(nueva)
                refrescar(todo = true)
                activarAvisosFondo(nueva)
            }
            aviso.value = null
            claveParaHuella.value = clave
            sesion.value = true
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            e.message
        } catch (e: Exception) {
            "No se pudo conectar con $b. Revisa la dirección y que estés en la misma red que el servidor."
        }
    }

    private suspend fun activarAvisosFondo(a: Api) {
        val app: Application = getApplication()
        try {
            if (AvisosFondo.tienePermiso(app, a.base)) AvisosFondo.programar(app) else AvisosFondo.activar(app, a.base, a.permisoAvisos())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {   }
    }

    fun agregarTorrent(destino: String) {
        val p = torrentPedido.value ?: return
        val a = api ?: return
        torrentPedido.value = null
        viewModelScope.launch {
            mensajeTorrent.value = try {
                val msg = if (p.enlace != null) a.agregarEnlace(p.enlace, destino) else a.agregarArchivo(p.datos!!, p.nombre, destino)
                refrescar(todo = true)
                "«${p.nombre}»: $msg"
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                "No se pudo agregar «${p.nombre}»: ${e.message}"
            } catch (e: Exception) {
                "No se pudo agregar «${p.nombre}»: sin conexión con el servidor."
            }
        }
    }

    fun adminPreguntar(texto: String) {
        val a = api ?: return
        if (adminPensando.value) return
        viewModelScope.launch {
            adminPensando.value = true
            try {
                a.adminPreguntar(texto)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {   }
            adminPensando.value = false
            try { admin.value = a.adminEstado() } catch (e: CancellationException) { throw e } catch (e: Exception) { }
        }
    }

    fun adminRevisar() {
        val a = api ?: return
        if (adminPensando.value) return
        viewModelScope.launch {
            adminPensando.value = true
            try {
                a.adminRevisar()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mensajeTorrent.value = null
            }
            adminPensando.value = false
            try { admin.value = a.adminEstado() } catch (e: CancellationException) { throw e } catch (e: Exception) { }
        }
    }

    fun adminDecidir(id: String, que: String) {
        val a = api ?: return
        if (adminPensando.value) return
        viewModelScope.launch {
            adminPensando.value = true
            try { a.adminDecidir(id, que) } catch (e: CancellationException) { throw e } catch (e: Exception) {   }
            adminPensando.value = false
            try { admin.value = a.adminEstado() } catch (e: CancellationException) { throw e } catch (e: Exception) { }
        }
    }

    fun adminLimpiar() {
        val a = api ?: return
        if (adminPensando.value) return
        viewModelScope.launch { try { a.adminLimpiar(); admin.value = a.adminEstado() } catch (e: CancellationException) { throw e } catch (e: Exception) { } }
    }

    fun adminLeidos() {
        val a = api ?: return
        viewModelScope.launch { try { a.adminLeidos(); admin.value = a.adminEstado() } catch (e: CancellationException) { throw e } catch (e: Exception) { } }
    }

    fun accionTorrent(hash: String, accion: String) {
        val a = api ?: return
        viewModelScope.launch {
            try {
                a.accionTorrent(hash, accion)
                descargas.value = a.descargas()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mensajeTorrent.value = "No se pudo ${if (accion == "pausar") "pausar" else "reanudar"}: ${e.message ?: "sin conexión"}"
            }
        }
    }

    fun cerrarSesion() {
        val a = api
        val cookie = a?.cookieActual()

        CookieManager.getInstance().removeAllCookies(null)
        api = null
        metricas.value = null
        red.value = null
        antenaAbierta.value = null
        sondeoUso?.cancel()
        procesos.value = null
        servicios.value = emptyList()
        aviso.value = null
        claveParaHuella.value = null
        sesion.value = false

        viewModelScope.launch {
            try { AvisosFondo.desactivar(getApplication()) } catch (e: CancellationException) { throw e } catch (e: Exception) { }
            a?.logout(cookie)
        }
    }

    fun sesionCaducada() {
        if (!sesion.value) return
        aviso.value = "Tu sesión caducó. Vuelve a entrar."
        sesion.value = false
    }

    fun cambiarOrden(nuevo: String) {
        orden.value = nuevo
        viewModelScope.launch { refrescar(todo = true) }
    }

    fun elegirProceso(nombre: String) {
        val nuevo = if (procSeleccionado.value == nombre) null else nombre
        procSeleccionado.value = nuevo
        procDetalle.value = null
        if (nuevo != null) viewModelScope.launch { refrescar(todo = false) }
    }

    fun alternarProcesos() {
        procesosAbiertos.value = !procesosAbiertos.value
        viewModelScope.launch { refrescar(todo = true) }
    }

    fun refrescarYa() {
        viewModelScope.launch { refrescar(todo = true) }
    }

    fun iniciarSondeo() {
        if (sondeo?.isActive == true) return
        vuelta = 0
        sondeoRed?.cancel()
        sondeoRed = viewModelScope.launch {
            while (isActive) {
                val a = api
                if (a != null && enInicio) {
                    try { a.internet()?.let { red.value = it } } catch (e: CancellationException) { throw e } catch (e: Exception) {   }
                }
                delay(2000)
            }
        }
        sondeo = viewModelScope.launch {
            while (isActive) {
                refrescar(todo = vuelta % 2 == 0)

                if (vuelta % 120 == 0) api?.let { comprobarVersion(it) }
                vuelta++
                delay(5000)
            }
        }
    }

    @Volatile
    private var descargandoApk = false

    suspend fun sesionJellyfin(): org.json.JSONObject? = api?.sesionJellyfin()

    fun actualizarApp() {
        val a = api ?: return
        if (descargandoApk) return
        descargandoApk = true
        val app: Application = getApplication()
        actualizando.value = "Preparando la descarga…"
        viewModelScope.launch {
            try {
                if (android.os.Build.VERSION.SDK_INT >= 26 && !app.packageManager.canRequestPackageInstalls()) {
                    app.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:" + app.packageName)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    actualizando.value = "Permite instalar apps desconocidas y toca otra vez"
                    return@launch
                }
                val archivo = java.io.File(app.cacheDir, "apk/skyserver.apk")
                a.descargarApk(archivo) { actualizando.value = "Descargando $it %" }

                val info = app.packageManager.getPackageArchiveInfo(archivo.path, 0)
                @Suppress("DEPRECATION")
                val bajada = if (info == null) 0L else if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
                val instalada = versionInstaladaDe(app)
                if (bajada in 1..instalada) {
                    actualizando.value = "El servidor entregó la versión $bajada, la misma que ya tienes. Actualiza el panel (Mantenimiento) y toca otra vez"
                    return@launch
                }
                val uri = androidx.core.content.FileProvider.getUriForFile(app, app.packageName + ".apk", archivo)
                app.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                actualizando.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                actualizando.value = "No se pudo actualizar: " + (e.message ?: "error de red")
            } finally {
                descargandoApk = false
            }
        }
    }

    fun detenerSondeo() {
        sondeo?.cancel()
        sondeoRed?.cancel()
        sondeoUso?.cancel()
        antenaAbierta.value = null
    }

    private suspend fun comprobarVersion(a: Api) {
        try {
            val v = a.versionApp()
            versionNueva.value = versionNuevaDe(v, versionInstaladaDe(getApplication()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {   }
    }

    private suspend fun refrescar(todo: Boolean) = candado.withLock { refrescarInterno(todo) }

    private suspend fun refrescarInterno(todo: Boolean) {
        val a = api ?: return
        try {
            metricas.value = a.metricas()
            if (enInicio) {
                procesos.value = a.procesos(orden.value, if (procesosAbiertos.value) 15 else 5)
                procSeleccionado.value?.let { n ->
                    try { procDetalle.value = a.detalleProceso(n) } catch (e: CancellationException) { throw e } catch (e: Exception) {   }
                }
                if (todo) servicios.value = a.servicios()
                if (todo && !adminPensando.value) try { admin.value = a.adminEstado() } catch (e: CancellationException) { throw e } catch (e: Exception) {   }
                if (todo) try { operador.value = a.operadorEstado() } catch (e: CancellationException) { throw e } catch (e: Exception) {   }
                if (todo) try { descargas.value = a.descargas() } catch (e: CancellationException) { throw e } catch (e: Exception) {   }
            }
            error.value = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            if (e.codigo == 401) {
                sesionCaducada()
            } else error.value = e.message
        } catch (e: Exception) {
            error.value = "Sin conexión con el servidor"
        }
    }
}

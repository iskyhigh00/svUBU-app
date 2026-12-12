package com.skyserver.panel

import android.webkit.CookieManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class ApiException(val codigo: Int, mensaje: String) : Exception(mensaje)

class CookiesWebView : CookieJar {
    private val cm get() = CookieManager.getInstance()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        cookies.forEach { cm.setCookie(url.toString(), it.toString()) }
        cm.flush()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> =
        cm.getCookie(url.toString())?.split(";")?.mapNotNull { Cookie.parse(url, it.trim()) } ?: emptyList()
}

class Api(val base: String) {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val jsonTipo = "application/json".toMediaType()
    private val cliente = OkHttpClient.Builder()
        .cookieJar(CookiesWebView())
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    val host: String get() = base.toHttpUrl().host

    private fun ejecutar(req: Request, c: OkHttpClient = cliente): String {
        c.newCall(req).execute().use { r ->
            val cuerpo = r.body?.string().orEmpty()
            if (!r.isSuccessful) {
                val detalle = try { JSONObject(cuerpo).optString("detail") } catch (e: Exception) { "" }
                throw ApiException(r.code, detalle.ifBlank { "Error ${r.code} del servidor." })
            }
            return cuerpo
        }
    }

    suspend fun login(clave: String) = withContext(Dispatchers.IO) {
        val cuerpo = JSONObject().put("password", clave).toString().toRequestBody(jsonTipo)
        ejecutar(Request.Builder().url("$base/api/login").post(cuerpo).build())
        Unit
    }

    fun cookieActual(): String? = CookieManager.getInstance().getCookie(base)

    suspend fun logout(cookie: String? = null) = withContext(Dispatchers.IO) {
        try {
            val sinJar = cliente.newBuilder().cookieJar(CookieJar.NO_COOKIES).build()
            val b = Request.Builder().url("$base/api/logout").post("{}".toRequestBody(jsonTipo))
            if (!cookie.isNullOrBlank()) b.header("Cookie", cookie)
            ejecutar(b.build(), sinJar)
        } catch (e: Exception) {   }
        Unit
    }

    suspend fun permisoAvisos(): String = withContext(Dispatchers.IO) {
        JSONObject(ejecutar(Request.Builder().url("$base/api/app/avisos/permiso").post("{}".toRequestBody(jsonTipo)).build())).getString("permiso")
    }

    suspend fun agregarEnlace(url: String, destino: String): String = withContext(Dispatchers.IO) {
        val cuerpo = JSONObject().put("url", url).put("destino", destino).toString().toRequestBody(jsonTipo)
        val r = JSONObject(ejecutar(Request.Builder().url("$base/api/torrents/enlace").post(cuerpo).build()))
        if (!r.optBoolean("agregado")) throw ApiException(400, r.optString("mensaje", "qBittorrent no lo aceptó."))
        r.optString("mensaje", "Agregado a qBittorrent.")
    }

    suspend fun agregarArchivo(datos: ByteArray, nombre: String, destino: String): String = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("$base/api/torrents?destino=$destino")
            .header("X-Nombre", java.net.URLEncoder.encode(nombre, "UTF-8"))
            .post(datos.toRequestBody("application/x-bittorrent".toMediaType())).build()
        val r = JSONObject(ejecutar(req))
        if (!r.optBoolean("agregado")) throw ApiException(400, r.optString("mensaje", "qBittorrent no lo aceptó."))
        r.optString("mensaje", "Agregado a qBittorrent.")
    }

    suspend fun accionTorrent(hash: String, accion: String) = withContext(Dispatchers.IO) {
        val cuerpo = JSONObject().put("hash", hash).put("accion", accion).toString().toRequestBody(jsonTipo)
        val r = JSONObject(ejecutar(Request.Builder().url("$base/api/torrents/accion").post(cuerpo).build()))
        if (!r.optBoolean("ok")) throw ApiException(400, r.optString("mensaje", "No se pudo."))
        Unit
    }

    suspend fun descargas(): Descargas = withContext(Dispatchers.IO) {
        json.decodeFromString<Descargas>(ejecutar(Request.Builder().url("$base/api/app/descargas").build()))
    }

    suspend fun metricas(): Metricas = withContext(Dispatchers.IO) {
        json.decodeFromString<Metricas>(ejecutar(Request.Builder().url("$base/api/metrics").build()))
    }

    suspend fun internet(): RedInternet? = withContext(Dispatchers.IO) {
        json.decodeFromString<RespInternet>(ejecutar(Request.Builder().url("$base/api/red/internet").build())).red
    }

    suspend fun usoAntena(id: String): UsoAntena = withContext(Dispatchers.IO) {
        val n = java.net.URLEncoder.encode(id, "UTF-8")
        json.decodeFromString<UsoAntena>(ejecutar(Request.Builder().url("$base/api/red/uso?antena=$n").build()))
    }

    suspend fun versionApp(): VersionApp = withContext(Dispatchers.IO) {
        json.decodeFromString<VersionApp>(ejecutar(Request.Builder().url("$base/api/app/version").build()))
    }

    suspend fun descargarApk(destino: java.io.File, progreso: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val largo = cliente.newBuilder().readTimeout(240, TimeUnit.SECONDS).build()
        largo.newCall(Request.Builder().url("$base/api/app/apk").build()).execute().use { r ->
            if (!r.isSuccessful) {
                val detalle = try { JSONObject(r.body?.string().orEmpty()).optString("detail") } catch (e: Exception) { "" }
                throw ApiException(r.code, detalle.ifBlank { "Error ${r.code} del servidor." })
            }
            val cuerpo = r.body ?: throw ApiException(500, "Respuesta vacía.")
            val total = cuerpo.contentLength()
            destino.parentFile?.mkdirs()
            val tmp = java.io.File(destino.path + ".part")
            cuerpo.byteStream().use { entrada ->
                tmp.outputStream().use { salida ->
                    val buf = ByteArray(64 * 1024); var hecho = 0L
                    while (true) {
                        val n = entrada.read(buf); if (n < 0) break
                        salida.write(buf, 0, n); hecho += n
                        if (total > 0) progreso((hecho * 100 / total).toInt())
                    }
                }
            }
            if (!tmp.renameTo(destino)) throw ApiException(500, "No se pudo guardar la descarga.")
        }
    }

    suspend fun sesionJellyfin(): JSONObject? = withContext(Dispatchers.IO) {
        try {
            JSONObject(ejecutar(Request.Builder().url("$base/api/jellyfin/sesion").post("{}".toRequestBody(jsonTipo)).build()))
        } catch (e: Exception) { null }
    }

    suspend fun servicios(): List<ServicioEstado> = withContext(Dispatchers.IO) {
        json.decodeFromString<ServiciosResp>(ejecutar(Request.Builder().url("$base/api/servicios").build())).servicios
    }

    suspend fun procesos(orden: String, limite: Int): Procesos = withContext(Dispatchers.IO) {
        json.decodeFromString<Procesos>(ejecutar(Request.Builder().url("$base/api/procesos?orden=$orden&limite=$limite").build()))
    }

    suspend fun detalleProceso(nombre: String): DetalleGrupo = withContext(Dispatchers.IO) {
        val n = java.net.URLEncoder.encode(nombre, "UTF-8")
        json.decodeFromString<DetalleGrupo>(ejecutar(Request.Builder().url("$base/api/procesos/detalle?nombre=$n").build()))
    }

    suspend fun operadorEstado(): OperadorEstado = withContext(Dispatchers.IO) {
        json.decodeFromString<OperadorEstado>(ejecutar(Request.Builder().url("$base/api/operador").build()))
    }

    suspend fun adminEstado(): AdminEstado = withContext(Dispatchers.IO) {
        json.decodeFromString<AdminEstado>(ejecutar(Request.Builder().url("$base/api/admin/estado").build()))
    }

    private val clienteLargo by lazy { cliente.newBuilder().readTimeout(90, TimeUnit.SECONDS).build() }

    suspend fun adminPreguntar(texto: String) = withContext(Dispatchers.IO) {
        val cuerpo = JSONObject().put("texto", texto).toString().toRequestBody(jsonTipo)
        ejecutar(Request.Builder().url("$base/api/admin/chat").post(cuerpo).build(), clienteLargo)
        Unit
    }

    suspend fun adminRevisar() = withContext(Dispatchers.IO) {
        ejecutar(Request.Builder().url("$base/api/admin/revisar").post("{}".toRequestBody(jsonTipo)).build(), clienteLargo)
        Unit
    }

    suspend fun adminLeidos() = withContext(Dispatchers.IO) {
        ejecutar(Request.Builder().url("$base/api/admin/leidos").post("{}".toRequestBody(jsonTipo)).build())
        Unit
    }

    suspend fun adminLimpiar() = withContext(Dispatchers.IO) {
        ejecutar(Request.Builder().url("$base/api/admin/chat").delete().build())
        Unit
    }

    suspend fun adminDecidir(id: String, que: String) = withContext(Dispatchers.IO) {
        val seguro = java.net.URLEncoder.encode(id, "UTF-8")
        ejecutar(Request.Builder().url("$base/api/admin/propuesta/$seguro/$que").post("{}".toRequestBody(jsonTipo)).build(), clienteLargo)
        Unit
    }
}

package com.skyserver.panel

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.TimeUnit

data class Entorno(

    val etiqueta: String,

    val redes: List<String>,
    val hayVpn: Boolean,
)

object Conexion {
    private const val PUERTO = 8800

    private class Iface(val nombre: String, val ip: String)

    private fun interfaces(): List<Iface> = try {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { n -> n.inetAddresses.toList().filterIsInstance<Inet4Address>().map { Iface(n.name.lowercase(), it.hostAddress ?: "") } }
            .filter { it.ip.isNotEmpty() && !it.ip.startsWith("169.254.") }
    } catch (e: Exception) {
        emptyList()
    }

    internal fun esDatos(n: String) = n.startsWith("rmnet") || n.startsWith("ccmni") || n.startsWith("v4-rmnet") || n.startsWith("pdp") || n.startsWith("wwan")
    internal fun esVpn(n: String) = n.startsWith("tun") || n.startsWith("tailscale") || n.startsWith("wg") || n.startsWith("ppp")
    internal fun esComparte(n: String) = n.startsWith("swlan") || n.startsWith("ap") || n.startsWith("softap") || n.startsWith("rndis") || n.startsWith("bt-pan") || n.startsWith("usb")

    fun leer(contexto: Context): Entorno {
        val ifs = interfaces()
        val cm = contexto.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = try { cm?.getNetworkCapabilities(cm.activeNetwork) } catch (e: Exception) { null }
        val vpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true || ifs.any { esVpn(it.nombre) }
        val comparte = ifs.any { esComparte(it.nombre) }
        val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true || ifs.any { it.nombre.startsWith("wlan") || it.nombre.startsWith("eth") }
        val datos = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true || ifs.any { esDatos(it.nombre) }
        val base = when {
            comparte && wifi -> "Wi-Fi + compartiendo internet"
            comparte -> "Compartiendo internet"
            wifi -> "Wi-Fi"
            datos -> "Datos móviles"
            else -> "Sin conexión"
        }
        val redes = ifs.filter { !esDatos(it.nombre) && !esVpn(it.nombre) }.map { it.ip.substringBeforeLast(".") }.distinct()
        return Entorno(base + if (vpn) " + VPN" else "", redes, vpn)
    }

    internal fun candidatasFijas(recordadas: List<String>, hayVpn: Boolean): List<String> = buildList {
        addAll(recordadas)
        add("10.42.0.1")
        addAll(listOf("192.168.77.1", "10.77.0.1", "172.30.77.1"))
        add("skyserver.local")
        if (hayVpn) add("skyserver")
    }.distinct()

    fun firma(contexto: Context): String {
        val e = leer(contexto)
        return e.etiqueta + "|" + e.redes.joinToString(",")
    }

    private val cliente = OkHttpClient.Builder().connectTimeout(600, TimeUnit.MILLISECONDS).readTimeout(900, TimeUnit.MILLISECONDS).build()

    private fun responde(base: String): Boolean = try {
        cliente.newCall(Request.Builder().url("$base/api/session").build()).execute().use { r ->
            r.isSuccessful && r.body?.string()?.contains("\"auth\"") == true
        }
    } catch (e: Exception) {
        false
    }

    suspend fun buscar(contexto: Context, recordadas: List<String>): List<String> = coroutineScope {
        val e = leer(contexto)
        val fijas = candidatasFijas(recordadas, e.hayVpn)
        val hallados = LinkedHashSet<String>()
        fijas.map { d -> async(Dispatchers.IO) { val b = normalizarBase(d); if (b != null && responde(b)) d else null } }.awaitAll().filterNotNull().forEach { hallados.add(it) }
        val permiso = Semaphore(64)
        e.redes.flatMap { prefijo ->
            (1..254).map { i ->
                async(Dispatchers.IO) {
                    val host = "$prefijo.$i"
                    if (host in hallados) null else permiso.withPermit { if (responde("http://$host:$PUERTO")) host else null }
                }
            }
        }.awaitAll().filterNotNull().forEach { hallados.add(it) }

        hallados.toList()
    }
}

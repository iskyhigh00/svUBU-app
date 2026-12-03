package com.skyserver.panel

import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.Locale
import kotlin.math.roundToInt

internal fun fmtActivo(s: Long): String = when {
    s >= 86400 -> "${s / 86400} d ${s % 86400 / 3600} h"
    s >= 3600 -> "${s / 3600} h ${s % 3600 / 60} min"
    s >= 60 -> "${s / 60} min"
    else -> "$s s"
}

internal fun fmtVelDisco(b: Double?): String = when {
    b == null -> "–"
    b >= 1048576 -> String.format(Locale.US, "%.1f MB/s", b / 1048576)
    else -> "${(b / 1024).roundToInt()} KB/s"
}

internal fun versionNuevaDe(servidor: VersionApp, instalada: Long): String? =
    if (servidor.version > instalada && servidor.url.isNotBlank()) servidor.url else null

internal fun jsCredencialesJellyfin(serverId: String, serverName: String, userId: String, token: String): String {
    val cred = buildJsonObject {
        put("Servers", buildJsonArray {
            add(buildJsonObject {
                put("Id", serverId); put("Name", serverName); put("manualAddressOnly", true); put("LastConnectionMode", 2)
                put("UserId", userId); put("AccessToken", token)
            })
        })
    }
    return "(function(){var c=" + cred.toString() + ";c.Servers[0].ManualAddress=location.origin;c.Servers[0].DateLastAccessed=Date.now();" +
        "localStorage.setItem('jellyfin_credentials',JSON.stringify(c));})();"
}

internal fun origenDe(url: String?): String? = try {
    val u = java.net.URI(url ?: return null)
    val esquema = u.scheme?.lowercase()
    if ((esquema != "http" && esquema != "https") || u.host.isNullOrEmpty()) null
    else "$esquema://${u.host.lowercase()}:${if (u.port != -1) u.port else if (esquema == "https") 443 else 80}"
} catch (e: Exception) {
    null
}

internal fun mismoOrigen(url: String?, base: String): Boolean {
    val a = origenDe(url)
    return a != null && a == origenDe(base)
}

internal fun abrirFuera(url: String?, base: String): Boolean = origenDe(url) != null && !mismoOrigen(url, base)

internal fun textoIps(ips: List<String>): String = when {
    ips.isEmpty() -> "sin red"
    ips.size == 1 -> ips[0]
    else -> "${ips[0]} +${ips.size - 1}"
}

internal fun torrentDeTexto(texto: String?): String? {
    val t = texto?.trim() ?: return null
    Regex("""magnet:\?\S+""", RegexOption.IGNORE_CASE).find(t)?.let { return it.value }
    return Regex("""https?://\S+?\.torrent(\?\S*)?(?=\s|$)""", RegexOption.IGNORE_CASE).find(t)?.value
}

internal fun nombreDeMagnet(enlace: String): String {
    val dn = Regex("""[?&]dn=([^&]+)""").find(enlace)?.groupValues?.get(1) ?: return "Enlace magnet"
    return try { java.net.URLDecoder.decode(dn, "UTF-8") } catch (e: Exception) { dn }.ifBlank { "Enlace magnet" }
}

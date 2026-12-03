package com.skyserver.panel

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Locale

fun fmtMem(bytes: Long): String =
    if (bytes >= 1_099_511_627_776L) String.format(Locale.US, "%.2f TB", bytes / 1_099_511_627_776.0)
    else if (bytes >= 1_073_741_824L) String.format(Locale.US, "%.1f GB", bytes / 1_073_741_824.0)
    else "${bytes / 1_048_576L} MB"

fun fmtVel(bytesPorSeg: Double?): String {
    val b = bytesPorSeg ?: 0.0
    return when {
        b <= 0.0 -> "0 MB/s"
        b >= 10_485_760 -> "${(b / 1_048_576).toLong()} MB/s"
        b >= 1_048_576 -> String.format(Locale.US, "%.1f MB/s", b / 1_048_576)
        else -> "${maxOf(1L, (b / 1024).toLong())} KB/s"
    }
}

fun fmtVelCorta(bytesPorSeg: Long): String = when {
    bytesPorSeg >= 10_485_760 -> "${bytesPorSeg / 1_048_576}M"
    bytesPorSeg >= 1_048_576 -> String.format(Locale.US, "%.1fM", bytesPorSeg / 1_048_576.0)
    else -> "${bytesPorSeg / 1024}K"
}

fun estadoDisco(activo: Double): String = when {
    activo >= 80 -> "Al máximo"
    activo >= 40 -> "Trabajando"
    activo >= 3 -> "Poco uso"
    else -> "En reposo"
}

fun fmtFalta(segundos: Long?): String = when {
    segundos == null || segundos < 0 -> "—"
    segundos < 60 -> "menos de 1 min"
    segundos < 3600 -> "${segundos / 60} min"
    segundos < 86_400 -> "${segundos / 3600} h ${(segundos % 3600) / 60} min"
    else -> "${segundos / 86_400} d ${(segundos % 86_400) / 3600} h"
}

fun fmtUptimeCorto(segundos: Long): String =
    if (segundos >= 86_400) "${segundos / 86_400} d ${(segundos % 86_400) / 3600} h" else fmtUptime(segundos)

fun fmtUptime(segundos: Long): String {
    val d = segundos / 86400
    val h = segundos % 86400 / 3600
    val m = segundos % 3600 / 60
    return (if (d > 0) "$d d " else "") + "$h h $m min"
}

fun normalizarBase(entrada: String): String? {
    var s = entrada.trim().removeSuffix("/")
    if (s.isEmpty()) return null
    if (!s.contains("://")) s = "http://$s"
    val conPuerto = Regex("^https?://[^/]+:\\d+").containsMatchIn(s)

    if (!conPuerto && s.startsWith("http://")) s = s.replaceFirst(Regex("^(http://[^/]+)"), "\$1:8800")
    val url = s.toHttpUrlOrNull() ?: return null
    val puertoPorDefecto = (url.scheme == "https" && url.port == 443) || (url.scheme == "http" && url.port == 80)
    return if (puertoPorDefecto) "${url.scheme}://${url.host}" else "${url.scheme}://${url.host}:${url.port}"
}

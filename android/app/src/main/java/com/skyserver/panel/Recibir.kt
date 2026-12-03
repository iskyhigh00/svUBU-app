package com.skyserver.panel

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns

private const val MAX_TORRENT = 5 * 1024 * 1024

fun torrentDeIntent(contexto: Context, intent: Intent?): TorrentPedido? {
    intent ?: return null
    return try {
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: return null
                if (uri.scheme.equals("magnet", ignoreCase = true)) uri.toString().let { TorrentPedido(nombreDeMagnet(it), enlace = it) }
                else archivo(contexto, uri)
            }
            Intent.ACTION_SEND -> {
                val enlace = torrentDeTexto(intent.getStringExtra(Intent.EXTRA_TEXT))
                if (enlace != null) {
                    val nombre = if (enlace.startsWith("magnet:", ignoreCase = true)) nombreDeMagnet(enlace) else enlace.substringAfterLast('/').substringBefore('?')
                    TorrentPedido(nombre, enlace = enlace)
                } else {
                    @Suppress("DEPRECATION")
                    val uri: Uri? = intent.getParcelableExtra(Intent.EXTRA_STREAM)
                    uri?.let { archivo(contexto, it) }
                }
            }
            else -> null
        }
    } catch (e: Exception) {
        null
    }
}

private fun archivo(contexto: Context, uri: Uri): TorrentPedido? {
    val r = contexto.contentResolver
    val nombre = r.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    } ?: uri.lastPathSegment ?: "archivo.torrent"
    val datos = r.openInputStream(uri)?.use { s -> s.readNBytesCompat(MAX_TORRENT + 1) } ?: return null
    if (datos.isEmpty() || datos.size > MAX_TORRENT || datos[0] != 'd'.code.toByte()) return null
    return TorrentPedido(nombre.removeSuffix(".torrent"), datos = datos)
}

private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
    val salida = java.io.ByteArrayOutputStream()
    val buf = ByteArray(16 * 1024)
    while (salida.size() < max) {
        val n = read(buf, 0, minOf(buf.size, max - salida.size()))
        if (n < 0) break
        salida.write(buf, 0, n)
    }
    return salida.toByteArray()
}

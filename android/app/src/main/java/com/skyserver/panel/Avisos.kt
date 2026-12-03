package com.skyserver.panel

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object Notificaciones {
    private const val CANAL = "avisos"

    fun mostrar(contexto: Context, titulo: String, texto: String, id: Int = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()) {
        try {
            val gestor = contexto.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                gestor.createNotificationChannel(NotificationChannel(CANAL, "Avisos del servidor", NotificationManager.IMPORTANCE_DEFAULT))
            }
            val abrir = PendingIntent.getActivity(
                contexto, 0,
                Intent(contexto, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            @Suppress("DEPRECATION")
            val b = if (android.os.Build.VERSION.SDK_INT >= 26) Notification.Builder(contexto, CANAL) else Notification.Builder(contexto)
            val n = b.setSmallIcon(contexto.applicationInfo.icon).setContentTitle(titulo).setContentText(texto)
                .setStyle(Notification.BigTextStyle().bigText(texto)).setContentIntent(abrir).setAutoCancel(true).build()
            gestor.notify(id, n)
        } catch (e: Exception) {   }
    }
}

object AvisosFondo {
    private const val TRABAJO = "avisos-servidor"
    private const val PREFS = "avisos_fondo"

    @Volatile var aLaVista = false

    fun tienePermiso(contexto: Context, base: String) = prefs(contexto).let { it.getString("base", null) == base && !it.getString("permiso", null).isNullOrBlank() }

    fun activar(contexto: Context, base: String, permiso: String) {
        prefs(contexto).edit().putString("base", base).putString("permiso", permiso).putLong("ultimo", -1).apply()
        programar(contexto)
    }

    fun programar(contexto: Context) {
        val pedido = PeriodicWorkRequestBuilder<AvisosWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(contexto).enqueueUniquePeriodicWork(TRABAJO, ExistingPeriodicWorkPolicy.UPDATE, pedido)
    }

    suspend fun desactivar(contexto: Context) {
        val p = prefs(contexto)
        val base = p.getString("base", null)
        val permiso = p.getString("permiso", null)
        p.edit().clear().apply()
        WorkManager.getInstance(contexto).cancelUniqueWork(TRABAJO)
        if (base != null && !permiso.isNullOrBlank()) withContext(Dispatchers.IO) {
            try {
                cliente.newCall(Request.Builder().url("$base/api/app/avisos/revocar").header("X-Permiso-Avisos", permiso)
                    .post("{}".toRequestBody(null)).build()).execute().close()
            } catch (e: Exception) {   }
        }
    }

    internal fun prefs(contexto: Context) = contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    internal val cliente: OkHttpClient by lazy {
        OkHttpClient.Builder().connectTimeout(6, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
    }

    internal fun revisar(contexto: Context): List<Pair<String, String>>? {
        val p = prefs(contexto)
        val base = p.getString("base", null) ?: return emptyList()
        val permiso = p.getString("permiso", null) ?: return emptyList()
        val ultimo = p.getLong("ultimo", -1)
        val req = Request.Builder().url("$base/api/app/avisos?desde=${maxOf(ultimo, 0)}").header("X-Permiso-Avisos", permiso).build()
        cliente.newCall(req).execute().use { r ->
            if (r.code == 401) return null
            if (!r.isSuccessful) return emptyList()
            val d = JSONObject(r.body?.string().orEmpty())
            p.edit().putLong("ultimo", d.optLong("ultimo", maxOf(ultimo, 0))).apply()
            if (aLaVista) return emptyList()
            val extra = mutableListOf<Pair<String, String>>()
            val app = d.optLong("app", 0)
            if (app > versionInstaladaDe(contexto) && app > p.getLong("app_avisada", 0)) {
                p.edit().putLong("app_avisada", app).apply()
                extra += "Hay una versión nueva de la app" to "Ábrela y toca «Actualizar» (versión $app)."
            }
            if (ultimo < 0) return extra
            return avisosDe(d) + extra
        }
    }
}

internal fun avisosDe(d: JSONObject): List<Pair<String, String>> {
    val lista = d.optJSONArray("avisos") ?: return emptyList()
    return (0 until lista.length()).map { lista.getJSONObject(it) }.reversed()
        .map { it.optString("titulo") to it.optString("detalle").ifBlank { it.optString("titulo") } }
}

class AvisosWorker(contexto: Context, parametros: WorkerParameters) : CoroutineWorker(contexto, parametros) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val nuevos = AvisosFondo.revisar(applicationContext)
            if (nuevos == null) {
                AvisosFondo.prefs(applicationContext).edit().clear().apply()
                return@withContext Result.success()
            }
            if (nuevos.size > 4) {
                Notificaciones.mostrar(applicationContext, "${nuevos.size} avisos del servidor", nuevos.takeLast(4).joinToString("\n") { "• ${it.first}: ${it.second}" })
            } else {
                nuevos.forEach { Notificaciones.mostrar(applicationContext, it.first, it.second) }
            }
            Result.success()
        } catch (e: Exception) {
            Result.success()
        }
    }
}

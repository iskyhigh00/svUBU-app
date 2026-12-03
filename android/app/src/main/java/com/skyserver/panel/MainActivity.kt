package com.skyserver.panel

import android.graphics.Color as ColorAndroid
import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.ViewModelProvider
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(ColorAndroid.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(ColorAndroid.TRANSPARENT),
        )
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        setContent {
            Tema { Raiz() }
        }
        if (savedInstanceState == null) recibir(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        recibir(intent)
    }

    private fun recibir(intent: Intent?) {
        val pedido = torrentDeIntent(this, intent) ?: return
        ViewModelProvider(this)[AppState::class.java].torrentPedido.value = pedido
    }

    override fun onStart() {
        super.onStart()
        AvisosFondo.aLaVista = true
    }

    override fun onStop() {
        AvisosFondo.aLaVista = false
        super.onStop()
    }
}

@Composable
fun Raiz(vm: AppState = viewModel()) {
    val ciclo = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(ciclo) {
        val observador = LifecycleEventObserver { _, evento ->
            if (evento == Lifecycle.Event.ON_START) vm.iniciarSondeo()
            if (evento == Lifecycle.Event.ON_STOP) vm.detenerSondeo()
        }
        ciclo.addObserver(observador)
        onDispose { ciclo.removeObserver(observador) }
    }
    if (vm.sesion.value) Principal(vm) else LoginScreen(vm)
    OfertaHuella(vm)
    PreguntaTorrent(vm)
}

@Composable
private fun PreguntaTorrent(vm: AppState) {
    val pedido by vm.torrentPedido.collectAsState()
    val mensaje by vm.mensajeTorrent.collectAsState()
    val contexto = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(mensaje) {
        mensaje?.let {
            android.widget.Toast.makeText(contexto, it, android.widget.Toast.LENGTH_LONG).show()
            vm.mensajeTorrent.value = null
        }
    }
    val p = pedido ?: return
    if (!vm.sesion.value) return
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { vm.torrentPedido.value = null },
        title = { androidx.compose.material3.Text("Agregar a qBittorrent") },
        text = { androidx.compose.material3.Text("«${p.nombre}»\n\nSe descarga y prepara en el disco del sistema. ¿Dónde va cuando esté lista?") },
        confirmButton = {
            androidx.compose.foundation.layout.Row {
                androidx.compose.material3.TextButton(onClick = { vm.agregarTorrent("series") }) { androidx.compose.material3.Text("Serie") }
                androidx.compose.material3.TextButton(onClick = { vm.agregarTorrent("") }) { androidx.compose.material3.Text("Película") }
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = { vm.torrentPedido.value = null }) { androidx.compose.material3.Text("Cancelar") }
        },
    )
}

@Composable
private fun OfertaHuella(vm: AppState) {
    val clave by vm.claveParaHuella.collectAsState()
    val actividad = androidx.compose.ui.platform.LocalContext.current as? FragmentActivity ?: return
    val huella = androidx.compose.runtime.remember(actividad) { Huella(actividad) }
    val c = clave ?: return
    if (!vm.sesion.value) return
    if (!huella.disponible() || huella.guardada()) {
        androidx.compose.runtime.LaunchedEffect(c) { vm.claveParaHuella.value = null }
        return
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { vm.claveParaHuella.value = null },
        title = { androidx.compose.material3.Text("¿Entrar con tu huella?") },
        text = { androidx.compose.material3.Text("La contraseña se guarda cifrada y solo se abre con tu huella.") },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                vm.claveParaHuella.value = null
                huella.guardar(c, ok = {}, fallo = {})
            }) { androidx.compose.material3.Text("Activar") }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = { vm.claveParaHuella.value = null }) { androidx.compose.material3.Text("Ahora no") }
        },
    )
}

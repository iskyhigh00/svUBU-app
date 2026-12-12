package com.skyserver.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(vm: AppState) {
    val aviso by vm.aviso.collectAsState()
    val contexto = androidx.compose.ui.platform.LocalContext.current.applicationContext
    var etiquetaRed by remember { mutableStateOf(Conexion.leer(contexto).etiqueta) }
    var cambioRed by remember { mutableStateOf(0) }
    var ultimaFirma by remember { mutableStateOf(Conexion.firma(contexto)) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(3000)
            val f = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Conexion.firma(contexto) }
            if (f != ultimaFirma) { ultimaFirma = f; etiquetaRed = Conexion.leer(contexto).etiqueta; cambioRed++ }
        }
    }
    val huella = (androidx.compose.ui.platform.LocalContext.current as? androidx.fragment.app.FragmentActivity)?.let { remember(it) { Huella(it) } }
    var activada by remember { mutableStateOf(huella != null && huella.disponible() && huella.guardada()) }
    val pedirHuella: ((String) -> Unit, (String?) -> Unit) -> Unit = { alClave, alError -> huella?.abrir(alClave, alError) }
    LoginContenido(
        direccionInicial = vm.direccionGuardada(),
        mensajeInicial = aviso,
        alIniciar = { direccion, clave -> vm.iniciar(direccion, clave) },
        alBuscar = { Conexion.buscar(contexto, vm.recientes()) },
        etiquetaRed = etiquetaRed,
        cambioRed = cambioRed,
        alHuella = if (huella != null && activada) pedirHuella else null,
        alOlvidarHuella = { huella?.olvidar(); activada = false },
    )
}

@Composable
fun LoginContenido(
    direccionInicial: String,
    alIniciar: suspend (String, String) -> String?,
    alBuscar: suspend () -> List<String>,
    mensajeInicial: String? = null,
    hallazgosIniciales: List<String>? = null,

    etiquetaRed: String? = null,

    cambioRed: Int = 0,

    alHuella: ((alClave: (String) -> Unit, alError: (String?) -> Unit) -> Unit)? = null,
    alOlvidarHuella: () -> Unit = {},
) {
    var direccion by remember { mutableStateOf(direccionInicial) }
    var clave by remember { mutableStateOf("") }
    var verClave by remember { mutableStateOf(false) }
    var direccionEditada by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(mensajeInicial) }
    var entrando by remember { mutableStateOf(false) }
    var buscando by remember { mutableStateOf(false) }
    var hallados by remember { mutableStateOf(hallazgosIniciales) }
    var pendiente by remember { mutableStateOf<String?>(null) }
    var huellaPedida by remember { mutableStateOf(false) }
    var usarClave by remember { mutableStateOf(false) }
    val mostrarClave = alHuella == null || usarClave
    val scope = rememberCoroutineScope()
    val foco = LocalFocusManager.current

    fun entrar(claveUsada: String = clave, desdeHuella: Boolean = false) {
        if (entrando) return
        foco.clearFocus()
        scope.launch {
            entrando = true
            pendiente = null
            var intentos = 0
            while (true) {
                error = alIniciar(direccion, claveUsada)
                if (desdeHuella && error == "Contraseña incorrecta.") {
                    alOlvidarHuella()
                    error = "La contraseña del panel cambió: escríbela de nuevo. Se desactivó la huella."
                    break
                }
                if (error?.startsWith("No se pudo conectar") != true) break

                buscando = true
                val lista = alBuscar()
                buscando = false
                hallados = lista
                if (lista.isEmpty()) {
                    pendiente = claveUsada
                    error = "Sin conexión con el servidor. Se reintentará solo cuando lo encuentre."
                    break
                }
                if (lista.size > 1) {
                    pendiente = claveUsada
                    error = "Hay varios servidores: elige uno y se entrará solo."
                    break
                }
                direccion = lista.single()
                intentos++
                if (intentos >= 2) break
                kotlinx.coroutines.delay(800)
            }
            entrando = false
        }
    }

    fun usarHuella() {
        if (alHuella == null || entrando) return
        alHuella({ c -> entrar(c, desdeHuella = true) }, { m -> if (m != null) error = m })
    }

    LaunchedEffect(cambioRed) {
        if (hallazgosIniciales != null) return@LaunchedEffect
        buscando = true
        val lista = alBuscar()
        buscando = false
        hallados = lista
        if (!direccionEditada && lista.isNotEmpty()) {
            val actual = normalizarBase(direccion)
            if (lista.none { normalizarBase(it) == actual }) lista.firstOrNull()?.let { direccion = it }
        }
        if (lista.isNotEmpty()) {
            val p = pendiente
            if (p != null) entrar(p)
            else if (!huellaPedida && alHuella != null && direccion.isNotBlank()) { huellaPedida = true; usarHuella() }
        }
    }

    val colores = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Paleta.Acento,
        unfocusedBorderColor = Paleta.BordeFuerte,
        focusedLabelColor = Paleta.Acento,
        unfocusedLabelColor = Paleta.Suave,
        cursorColor = Paleta.Acento,
        focusedTextColor = Paleta.Texto,
        unfocusedTextColor = Paleta.Texto,
    )

    Box(
        Modifier
            .fillMaxSize()
            .fondoPanel()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center,
    ) {
        Tarjeta(Modifier.padding(20.dp).widthIn(max = 400.dp).fillMaxWidth(), relleno = 24.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Paleta.Degradado),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Iconos.Sistema, contentDescription = null, tint = Paleta.SobreAcento, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.height(14.dp))
                Text("skyserver", color = Paleta.Texto, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                if (etiquetaRed != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(etiquetaRed + if (buscando) " · buscando…" else "", color = Paleta.Suave, fontSize = 12.sp)
                }
                Spacer(Modifier.height(18.dp))

                OutlinedTextField(
                    value = direccion,
                    onValueChange = { direccion = it; direccionEditada = true; error = null },
                    label = { Text("Dirección del servidor") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = colores,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .clickable(enabled = !buscando) {
                                scope.launch {
                                    buscando = true
                                    hallados = alBuscar()
                                    buscando = false
                                    hallados?.singleOrNull()?.let { direccion = it }
                                }
                            }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            if (buscando) "Buscando en la red…" else "Buscar en la red",
                            color = Paleta.Celeste, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (buscando) {
                        Spacer(Modifier.size(6.dp))
                        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = Paleta.Celeste)
                    }
                }
                hallados?.let { lista ->
                    if (!buscando) {
                        if (lista.isEmpty()) {
                            Text(
                                "No se encontró el servidor. Revisa que estés en su misma red wifi.",
                                color = Paleta.Aviso, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                            )
                        } else if (lista.size > 1) {
                            Column(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Servidores encontrados:", color = Paleta.Suave, fontSize = 12.sp)
                                lista.forEach { ip ->
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .border(1.dp, Paleta.Borde, RoundedCornerShape(10.dp))
                                            .heightIn(min = 48.dp)
                                            .clickable { direccion = ip }
                                            .padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.CenterStart,
                                    ) { Text(ip, color = Paleta.Texto, fontSize = 14.sp) }
                                }
                            }
                        }
                    }
                }

                if (mostrarClave) {
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = clave,
                        onValueChange = { clave = it; error = null },
                        label = { Text("Contraseña") },
                        singleLine = true,
                        visualTransformation = if (verClave) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            Text(
                                if (verClave) "Ocultar" else "Ver",
                                color = Paleta.Celeste, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = if (verClave) "Ocultar la contraseña" else "Mostrar la contraseña") { verClave = !verClave }.heightIn(min = 48.dp).padding(horizontal = 12.dp).wrapContentHeight(),
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = colores,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { entrar() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                error?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, color = Paleta.Alto, fontSize = 13.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(16.dp))
                if (alHuella != null) {
                    BotonPrimario(if (entrando) "Entrando…" else "Entrar con la huella", habilitado = !entrando && direccion.isNotBlank()) { usarHuella() }
                    Spacer(Modifier.height(10.dp))
                }
                if (mostrarClave) BotonPrimario(if (entrando) "Entrando…" else "Entrar", habilitado = !entrando && clave.isNotEmpty() && direccion.isNotBlank()) { entrar() }
                if (alHuella != null && !entrando) {
                    Box(
                        Modifier.clip(RoundedCornerShape(99.dp)).clickable { usarClave = !usarClave }.heightIn(min = 48.dp).padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(if (usarClave) "Ocultar la contraseña" else "Usar la contraseña", color = Paleta.Celeste, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                }
                if (alHuella != null && !entrando) {
                    Box(
                        Modifier.clip(RoundedCornerShape(99.dp)).clickable { alOlvidarHuella() }.heightIn(min = 48.dp).padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("Desactivar la huella", color = Paleta.Suave, fontSize = 12.sp) }
                }
            }
        }
    }
}

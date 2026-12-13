package com.skyserver.panel

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CpuInfo(val percent: Double = 0.0, val load: Double = 0.0, val cores: Int = 0)

@Serializable
data class RamInfo(val total: Long = 0, val used: Long = 0, val percent: Double = 0.0)

@Serializable
data class DiscoInfo(val path: String = "", val total: Long = 0, val used: Long = 0, val percent: Double = 0.0)

@Serializable
data class DiscoEstado(
    val nombre: String = "",
    val rol: String = "",
    val modelo: String = "",
    val tipo: String = "",
    val activo: Double? = null,
    val lee: Double? = null,
    val escribe: Double? = null,
    val espacio: DiscoInfo? = null,

    val smart: Int? = null,
)

@Serializable
data class TorrentResumen(
    val hash: String = "",
    val nombre: String = "",
    val progreso: Double = 0.0,
    val estado: String = "",
    val grupo: String = "",
    val bajada: Long = 0,
    val subida: Long = 0,
    val eta: Long? = null,
    val tam: Long = 0,
    val hecho: Long = 0,
    val semillas: Int = 0,
)

@Serializable
data class EnProceso(val nombre: String = "", val estado: String = "", val detalle: String = "", val serie: Boolean = false)

@Serializable
data class Descargas(
    val torrents: List<TorrentResumen> = emptyList(),
    val bajada: Long = 0,
    val subida: Long = 0,
    val error: String = "",
    @SerialName("en_proceso") val enProceso: List<EnProceso> = emptyList(),
)

class TorrentPedido(val nombre: String, val enlace: String? = null, val datos: ByteArray? = null)

@Serializable
data class VersionApp(val version: Long = 0, val url: String = "")

@Serializable
data class Metricas(
    val hostname: String = "",
    val ips: List<String> = emptyList(),
    val temp: Double? = null,
    val cpu: CpuInfo? = null,
    val ram: RamInfo? = null,
    val uptime: Long? = null,
    val disk: DiscoInfo? = null,
    val movies: DiscoInfo? = null,
    val discos: List<DiscoEstado> = emptyList(),

    val red: RedInternet? = null,
)

@Serializable
data class RedInternet(val baja: Long = 0, val sube: Long = 0, val interfaces: List<AntenaRed> = emptyList())

@Serializable
data class AntenaRed(
    val id: String = "",
    val nombre: String = "",
    val ssid: String? = null,
    val banda: String? = null,
    val baja: Long = 0,
    val sube: Long = 0,
)

@Serializable
data class RespInternet(val red: RedInternet? = null)

@Serializable
data class ProcesoRed(val proceso: String = "", val pids: Int = 1, val baja: Long = 0, val sube: Long = 0)

@Serializable
data class UsoAntena(val antena: String = "", val procesos: List<ProcesoRed> = emptyList(), val nota: String = "")

@Serializable
data class Proceso(
    val nombre: String,
    val n: Int = 1,
    val cpu: Double = 0.0,
    val ram: Long = 0,
    @SerialName("ram_pct") val ramPct: Double = 0.0,
)

@Serializable
data class ProcDetalle(
    val pid: Int = 0,
    val cmd: String = "",
    val cpu: Double = 0.0,
    val ram: Long = 0,
    val hilos: Int = 0,
    @SerialName("activo_seg") val activoSeg: Long = 0,
    val lee: Double? = null,
    val escribe: Double? = null,
)

@Serializable
data class DetalleGrupo(
    val nombre: String = "",
    val procesos: List<ProcDetalle> = emptyList(),
    val activo: List<String> = emptyList(),
    val puede: List<String> = emptyList(),
)

@Serializable
data class Procesos(val total: Int = 0, val grupos: Int = 0, val items: List<Proceso> = emptyList())

@Serializable
data class ServicioEstado(
    val id: String,
    val nombre: String,
    val descripcion: String = "",
    val puerto: Int = 0,
    val icono: String = "server",
    val web: Boolean = true,
    val tab: String = "",
    val activo: Boolean = false,
    val ruta: String = "",

    val url: String = "",
)

@Serializable
data class ServiciosResp(val servicios: List<ServicioEstado> = emptyList())

@Serializable
data class AdminPropuesta(
    val id: String = "",
    val texto: String = "",
    val motivo: String = "",
    val estado: String = "",
    val resultado: String = "",
    val peligro: Boolean = false,
)

@Serializable
data class AdminTurno(
    val rol: String = "",
    val texto: String = "",
    val ts: Double = 0.0,
    val tipo: String = "",
    val modelo: String = "",
    val sugerencias: List<String> = emptyList(),
    val propuesta: AdminPropuesta? = null,
)

@Serializable
data class AdminCupo(
    val cinco: Double = 0.0,
    val siete: Double = 0.0,
    val pausado: Boolean = false,
    val reinicia: Double = 0.0,
)

@Serializable
data class AdminEstado(
    val cupo: AdminCupo? = null,
    val activo: Boolean = true,
    val ia: Boolean = false,
    val modelo: String = "",
    @SerialName("no_leidos") val noLeidos: Int = 0,
    @SerialName("ultimo_motor") val ultimoMotor: String = "",
    val mensajes: List<AdminTurno> = emptyList(),
    val chat: List<AdminTurno> = emptyList(),
)

@Serializable
data class Incidente(
    val ts: Long = 0,
    val objetivo: String = "",
    val problema: String = "",
    val acciones: List<String> = emptyList(),
    val resuelto: Long? = null,
)

@Serializable
data class InformeOperador(val ts: Long = 0, val texto: String = "")

@Serializable
data class OperadorEstado(
    val abiertos: Int = 0,
    val ultimos: List<Incidente> = emptyList(),
    val informe: InformeOperador? = null,
)

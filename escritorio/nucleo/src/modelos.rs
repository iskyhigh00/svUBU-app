//! Lo que responde el panel (mismos nombres que en la app Android). Tolerantes: un campo que falta o viene `null`
//! queda en su valor por defecto, y un campo desconocido se ignora, para que un panel más nuevo o más viejo no rompa la app.

use serde::{Deserialize, Deserializer, Serialize};

/// `null` se lee como el valor por defecto del campo (igual que `coerceInputValues` en la app Android).
fn nulo<'de, D, T>(d: D) -> Result<T, D::Error>
where
    D: Deserializer<'de>,
    T: Deserialize<'de> + Default,
{
    Ok(Option::<T>::deserialize(d)?.unwrap_or_default())
}

macro_rules! modelo {
    ($(#[$m:meta])* $v:vis struct $n:ident { $($(#[$fm:meta])* $fv:vis $f:ident : $t:ty),* $(,)? }) => {
        $(#[$m])*
        #[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
        #[serde(default)]
        $v struct $n { $($(#[$fm])* #[serde(deserialize_with = "nulo")] $fv $f : $t),* }
    };
}

modelo! { pub struct CpuInfo { pub percent: f64, pub load: f64, pub cores: i64 } }
modelo! { pub struct RamInfo { pub total: i64, pub used: i64, pub percent: f64 } }
modelo! { pub struct DiscoInfo { pub path: String, pub total: i64, pub used: i64, pub percent: f64 } }

modelo! {
    /// Un disco físico: para qué se usa, qué tan ocupado está ahora (% del tiempo trabajando) y su espacio.
    pub struct DiscoEstado {
        pub nombre: String,
        pub rol: String,
        pub modelo: String,
        pub tipo: String,
        pub activo: Option<f64>,
        pub lee: Option<f64>,
        pub escribe: Option<f64>,
        pub espacio: Option<DiscoInfo>,
        /// % que falta de una autoprueba SMART en curso, o `None`.
        pub smart: Option<i64>,
    }
}

modelo! {
    pub struct AntenaRed {
        pub id: String,
        pub nombre: String,
        pub ssid: Option<String>,
        pub banda: Option<String>,
        pub baja: i64,
        pub sube: i64,
    }
}

modelo! {
    /// Lo que baja y sube ahora el servidor por internet (bytes/s).
    pub struct RedInternet { pub baja: i64, pub sube: i64, pub interfaces: Vec<AntenaRed> }
}

modelo! { pub struct RespInternet { pub red: Option<RedInternet> } }

modelo! {
    /// Respuesta de `/api/metrics`.
    pub struct Metricas {
        pub hostname: String,
        pub ips: Vec<String>,
        pub temp: Option<f64>,
        pub cpu: Option<CpuInfo>,
        pub ram: Option<RamInfo>,
        pub uptime: Option<i64>,
        pub disk: Option<DiscoInfo>,
        pub movies: Option<DiscoInfo>,
        pub discos: Vec<DiscoEstado>,
        pub red: Option<RedInternet>,
    }
}

modelo! { pub struct ProcesoRed { pub proceso: String, pub pids: i64, pub baja: i64, pub sube: i64 } }
modelo! { pub struct UsoAntena { pub antena: String, pub procesos: Vec<ProcesoRed>, pub nota: String } }

modelo! { pub struct Proceso { pub nombre: String, pub n: i64, pub cpu: f64, pub ram: i64, pub ram_pct: f64 } }
modelo! { pub struct Procesos { pub total: i64, pub grupos: i64, pub items: Vec<Proceso> } }

modelo! {
    pub struct ProcDetalle {
        pub pid: i64,
        pub cmd: String,
        pub cpu: f64,
        pub ram: i64,
        pub hilos: i64,
        pub activo_seg: i64,
        pub lee: Option<f64>,
        pub escribe: Option<f64>,
    }
}

modelo! {
    /// Qué hace un servicio ahora y qué puede estar haciendo (respuesta de `/api/procesos/detalle`).
    pub struct DetalleGrupo { pub nombre: String, pub procesos: Vec<ProcDetalle>, pub activo: Vec<String>, pub puede: Vec<String> }
}

modelo! {
    /// Un servicio del servidor (Jellyfin, qBittorrent…) con su estado actual (respuesta de `/api/servicios`).
    pub struct ServicioEstado {
        pub id: String,
        pub nombre: String,
        pub descripcion: String,
        pub puerto: i64,
        pub icono: String,
        #[serde(default = "verdadero")]
        pub web: bool,
        pub tab: String,
        pub activo: bool,
        pub ruta: String,
        /// Dirección https del servicio cuando se entró por el dominio propio (vacía si no).
        pub url: String,
    }
}

fn verdadero() -> bool {
    true
}

modelo! { pub struct ServiciosResp { pub servicios: Vec<ServicioEstado> } }

modelo! {
    /// Un torrent, para la sección Descargas del Inicio (respuesta de `/api/app/descargas`).
    pub struct TorrentResumen {
        pub hash: String,
        pub nombre: String,
        pub progreso: f64,
        pub estado: String,
        pub grupo: String,
        pub bajada: i64,
        pub subida: i64,
        pub eta: Option<i64>,
        pub tam: i64,
        pub hecho: i64,
        pub semillas: i64,
    }
}

modelo! {
    /// Algo que se está preparando en el disco del sistema antes de pasar al disco de películas.
    pub struct EnProceso { pub nombre: String, pub estado: String, pub detalle: String, pub serie: bool }
}

modelo! {
    pub struct Descargas {
        pub torrents: Vec<TorrentResumen>,
        pub bajada: i64,
        pub subida: i64,
        pub error: String,
        pub en_proceso: Vec<EnProceso>,
    }
}

modelo! { pub struct VersionApp { pub version: i64, pub url: String } }

modelo! {
    /// Una acción que el admin (IA) propone y el dueño confirma o cancela.
    pub struct AdminPropuesta {
        pub id: String,
        pub texto: String,
        pub motivo: String,
        pub estado: String,
        pub resultado: String,
        pub peligro: bool,
    }
}

modelo! {
    /// Un mensaje del admin del servidor (IA) o una frase de la conversación.
    pub struct AdminTurno {
        pub rol: String,
        pub texto: String,
        pub ts: f64,
        pub tipo: String,
        pub modelo: String,
        pub sugerencias: Vec<String>,
        pub propuesta: Option<AdminPropuesta>,
    }
}

modelo! {
    pub struct AdminEstado {
        #[serde(default = "verdadero")]
        pub activo: bool,
        pub ia: bool,
        pub modelo: String,
        pub no_leidos: i64,
        pub ultimo_motor: String,
        pub mensajes: Vec<AdminTurno>,
        pub chat: Vec<AdminTurno>,
    }
}

/// Respuesta de `/api/app/avisos` (avisos nuevos para quien no tiene sesión abierta).
#[derive(Debug, Clone, Default, PartialEq, Deserialize)]
#[serde(default)]
pub struct RespAvisos {
    #[serde(deserialize_with = "nulo")]
    pub ultimo: i64,
    /// Versión de la app Android publicada (la app de escritorio no la usa).
    #[serde(deserialize_with = "nulo")]
    pub app: i64,
    #[serde(deserialize_with = "nulo")]
    pub avisos: Vec<Aviso>,
}

modelo! { pub struct Aviso { pub id: i64, pub tipo: String, pub titulo: String, pub detalle: String } }

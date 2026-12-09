//! Estado compartido de la app: la sesión con el servidor, las preferencias y lo que está pendiente.

use serde::{Deserialize, Serialize};
use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, AtomicU32};
use std::sync::Mutex;
use svubu_nucleo::avisos::EstadoAvisos;
use svubu_nucleo::modelos::Metricas;
use svubu_nucleo::torrent::TorrentPedido;
use svubu_nucleo::Api;

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(default)]
pub struct Preferencias {
    /// Última dirección con la que se entró.
    pub direccion: String,
    /// Direcciones usadas antes (la más reciente primero): se prueban primero al buscar el servidor.
    pub recientes: Vec<String>,
    /// Hay una contraseña guardada en el llavero, protegida por Touch ID.
    pub huella: bool,
    /// Permiso para leer avisos con la ventana cerrada.
    pub avisos: EstadoAvisos,
}

pub struct Estado {
    pub api: Mutex<Option<Api>>,
    pub prefs: Mutex<Preferencias>,
    pub ruta_prefs: PathBuf,
    /// Torrent que llegó antes de iniciar sesión: se pregunta apenas haya sesión.
    pub torrent: Mutex<Option<TorrentPedido>>,
    /// La ventana está a la vista y con el foco (entonces el panel avisa por su cuenta).
    pub a_la_vista: AtomicBool,
    pub ultima: Mutex<Option<Metricas>>,
    /// El panel del servidor terminó de cargar (hasta entonces las órdenes quedan en cola).
    pub panel_listo: AtomicBool,
    pub panel_pendiente: Mutex<Vec<String>>,
    pub contador: AtomicU32,
    /// Etiqueta de la vista del servicio abierto (Jellyfin, qBittorrent…), si hay una.
    pub servicio: Mutex<Option<ServicioAbierto>>,
    /// Último rectángulo que la interfaz pidió para cada vista (x, y, ancho, alto, en píxeles lógicos).
    pub rects: Mutex<std::collections::HashMap<String, (f64, f64, f64, f64)>>,
    /// Avisos ya notificados (texto y cuándo): el panel y la revisión de fondo pueden ver el mismo aviso, y solo debe sonar una vez.
    pub notificados: Mutex<Vec<(String, std::time::Instant)>>,
}

#[derive(Debug, Clone)]
pub struct ServicioAbierto {
    pub etiqueta: String,
    pub url: String,
}

impl Estado {
    pub fn nuevo(ruta_prefs: PathBuf) -> Estado {
        let prefs = std::fs::read_to_string(&ruta_prefs).ok().and_then(|t| serde_json::from_str(&t).ok()).unwrap_or_default();
        Estado {
            api: Mutex::new(None),
            prefs: Mutex::new(prefs),
            ruta_prefs,
            torrent: Mutex::new(None),
            a_la_vista: AtomicBool::new(true),
            ultima: Mutex::new(None),
            panel_listo: AtomicBool::new(false),
            panel_pendiente: Mutex::new(Vec::new()),
            contador: AtomicU32::new(0),
            servicio: Mutex::new(None),
            rects: Mutex::new(std::collections::HashMap::new()),
            notificados: Mutex::new(Vec::new()),
        }
    }

    pub fn api(&self) -> Option<Api> {
        self.api.lock().ok()?.clone()
    }

    /// true si es la primera vez que se ve este aviso en los últimos 10 minutos.
    pub fn primera_vez(&self, clave: &str) -> bool {
        let Ok(mut v) = self.notificados.lock() else { return true };
        let ahora = std::time::Instant::now();
        v.retain(|(_, t)| ahora.duration_since(*t) < std::time::Duration::from_secs(600));
        if v.iter().any(|(c, _)| c == clave) {
            return false;
        }
        v.push((clave.to_string(), ahora));
        true
    }

    /// Guarda las preferencias en disco (permisos 600: llevan el permiso de avisos).
    pub fn guardar(&self) {
        let Ok(p) = self.prefs.lock() else { return };
        if let Some(dir) = self.ruta_prefs.parent() {
            let _ = std::fs::create_dir_all(dir);
        }
        if let Ok(t) = serde_json::to_string_pretty(&*p) {
            if std::fs::write(&self.ruta_prefs, t).is_ok() {
                #[cfg(unix)]
                {
                    use std::os::unix::fs::PermissionsExt;
                    let _ = std::fs::set_permissions(&self.ruta_prefs, std::fs::Permissions::from_mode(0o600));
                }
            }
        }
    }

    /// Anota una dirección usada con éxito (la más reciente primero, máximo 6).
    pub fn recordar(&self, direccion: &str) {
        let d = direccion.trim().to_string();
        if let Ok(mut p) = self.prefs.lock() {
            p.direccion = d.clone();
            p.recientes.retain(|x| *x != d);
            p.recientes.insert(0, d);
            p.recientes.truncate(6);
        }
        self.guardar();
    }
}

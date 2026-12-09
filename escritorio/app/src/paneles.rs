//! Las vistas web de la ventana: la interfaz propia (`ui`), el panel del servidor (`panel`) y el servicio abierto
//! (Jellyfin, qBittorrent…). Cada una es un visor aparte dentro de la misma ventana; la interfaz les dice dónde ponerse.

use crate::estado::{Estado, ServicioAbierto};
use std::sync::atomic::Ordering;
use std::sync::Arc;
use std::time::Duration;
use svubu_nucleo::direccion::abrir_fuera;
use tauri::webview::{DownloadEvent, NewWindowResponse, PageLoadEvent, WebviewBuilder};
use tauri::{AppHandle, LogicalPosition, LogicalSize, Manager, Runtime, Webview, WebviewUrl};
use tauri_plugin_notification::NotificationExt;
use tauri_plugin_opener::OpenerExt;

pub const VENTANA: &str = "main";
pub const UI: &str = "ui";
pub const PANEL: &str = "panel";

/// Lo que se agrega al panel de un servidor antiguo (sin «modo app»): oculta su cabecera y su barra, que la app ya trae.
const FORZAR_MODO_APP: &str = r#"(function () {
  if (document.documentElement.classList.contains('app') || document.getElementById('svubu-app')) return;
  var s = document.createElement('style'); s.id = 'svubu-app';
  s.textContent = '.topbar,.bottomnav,#home{display:none!important}body{padding:0 0 12px!important}main{padding:0 12px!important}.ops-title{display:none}.dock{bottom:10px!important}';
  document.head.appendChild(s); document.documentElement.classList.add('app');
})();"#;

pub fn abrir_en_navegador<R: Runtime>(app: &AppHandle<R>, url: &str) {
    if svubu_nucleo::direccion::origen_de(url).is_some() {
        let _ = app.opener().open_url(url, None::<&str>);
    }
}

/// Dónde guardar una descarga del panel: la carpeta Descargas, sin pisar un archivo que ya esté.
fn destino_descarga<R: Runtime>(app: &AppHandle<R>, sugerido: &std::path::Path) -> std::path::PathBuf {
    let nombre = sugerido.file_name().map(|n| n.to_string_lossy().to_string()).filter(|n| !n.is_empty()).unwrap_or_else(|| "descarga".into());
    let dir = app.path().download_dir().unwrap_or_else(|_| std::env::temp_dir());
    let mut ruta = dir.join(&nombre);
    let (base, ext) = match nombre.rsplit_once('.') {
        Some((b, e)) if !b.is_empty() => (b.to_string(), format!(".{e}")),
        _ => (nombre.clone(), String::new()),
    };
    let mut i = 1;
    while ruta.exists() {
        ruta = dir.join(format!("{base} ({i}){ext}"));
        i += 1;
    }
    ruta
}

fn manejar_descarga<R: Runtime>(app: AppHandle<R>) -> impl Fn(Webview<R>, DownloadEvent<'_>) -> bool + Send + Sync + 'static {
    move |_wv, evento| {
        match evento {
            DownloadEvent::Requested { destination, .. } => {
                *destination = destino_descarga(&app, destination);
                let nombre = destination.file_name().map(|n| n.to_string_lossy().to_string()).unwrap_or_default();
                let _ = app.notification().builder().title("Descargando").body(nombre).show();
            }
            DownloadEvent::Finished { path, success, .. } => {
                let nombre = path.as_ref().and_then(|p| p.file_name()).map(|n| n.to_string_lossy().to_string()).unwrap_or_default();
                let (t, c) = if success { ("Descarga lista", format!("{nombre} está en Descargas.")) } else { ("No se pudo descargar", nombre) };
                let _ = app.notification().builder().title(t).body(c).show();
            }
            _ => {}
        }
        true
    }
}

fn ventana<R: Runtime>(app: &AppHandle<R>) -> Result<tauri::Window<R>, String> {
    app.get_window(VENTANA).ok_or_else(|| "No hay ventana.".to_string())
}

/// Rectángulo guardado para una vista (o uno mínimo si la interfaz aún no lo ha dicho).
fn rect_de(estado: &Estado, quien: &str) -> (f64, f64, f64, f64) {
    estado.rects.lock().ok().and_then(|r| r.get(quien).copied()).unwrap_or((240.0, 64.0, 600.0, 400.0))
}

pub fn colocar<R: Runtime>(app: &AppHandle<R>, quien: &str, x: f64, y: f64, w: f64, h: f64) {
    let estado = app.state::<Estado>();
    if let Ok(mut r) = estado.rects.lock() {
        r.insert(quien.to_string(), (x, y, w.max(1.0), h.max(1.0)));
    }
    let etiqueta = match quien {
        "panel" => Some(PANEL.to_string()),
        "servicio" => estado.servicio.lock().ok().and_then(|s| s.as_ref().map(|s| s.etiqueta.clone())),
        _ => None,
    };
    if let Some(wv) = etiqueta.and_then(|e| app.get_webview(&e)) {
        let _ = wv.set_position(LogicalPosition::new(x, y));
        let _ = wv.set_size(LogicalSize::new(w.max(1.0), h.max(1.0)));
    }
}

// ---------------------------------------------------------------- el panel

/// Crea el visor del panel (oculto) y le da la sesión. `cookie`: («svubu_session», valor).
pub fn crear_panel<R: Runtime>(app: &AppHandle<R>, base: &str, cookie: Option<(String, String)>) -> Result<(), String> {
    cerrar_panel(app);
    let estado = app.state::<Estado>();
    estado.panel_listo.store(false, Ordering::SeqCst);
    if let Ok(mut p) = estado.panel_pendiente.lock() {
        p.clear();
    }
    let url: url::Url = format!("{base}/?app=1").parse().map_err(|_| "Dirección no válida.".to_string())?;
    let (x, y, w, h) = rect_de(&estado, "panel");
    let base_nav = base.to_string();
    let app_nav = app.clone();
    let app_carga = app.clone();
    let app_nueva = app.clone();
    let script = include_str!("puente.js").replace("__BASE__", base).replace("__VERSION__", env!("CARGO_PKG_VERSION"));
    let constructor = WebviewBuilder::new(PANEL, WebviewUrl::External(url.clone()))
        .initialization_script(script)
        .on_navigation(move |u| {
            if u.scheme() == "about" || u.scheme() == "blob" || u.scheme() == "data" {
                return true;
            }
            if abrir_fuera(u.as_str(), &base_nav) {
                abrir_en_navegador(&app_nav, u.as_str());
                return false;
            }
            true
        })
        .on_new_window(move |u, _| {
            abrir_en_navegador(&app_nueva, u.as_str());
            NewWindowResponse::Deny
        })
        .on_download(manejar_descarga(app.clone()))
        .on_page_load(move |wv, carga| {
            let estado = app_carga.state::<Estado>();
            match carga.event() {
                PageLoadEvent::Started => estado.panel_listo.store(false, Ordering::SeqCst),
                PageLoadEvent::Finished => {
                    let _ = wv.eval(FORZAR_MODO_APP);
                    estado.panel_listo.store(true, Ordering::SeqCst);
                    let pendientes: Vec<String> = estado.panel_pendiente.lock().map(|mut p| std::mem::take(&mut *p)).unwrap_or_default();
                    for js in pendientes {
                        let _ = wv.eval(js);
                    }
                }
            }
        });
    let wv = ventana(app)?.add_child(constructor, LogicalPosition::new(x, y), LogicalSize::new(w, h)).map_err(|e| format!("No se pudo abrir el panel: {e}"))?;
    if let Some((nombre, valor)) = cookie {
        // La sesión se la damos al visor para que el panel no pida la contraseña otra vez.
        let host = url.host_str().unwrap_or_default().to_string();
        let c = tauri::webview::cookie::Cookie::build((nombre, valor)).domain(host).path("/").http_only(true).build();
        if let Err(e) = wv.set_cookie(c) {
            eprintln!("no se pudo pasar la sesión al panel: {e}");
        }
        // Con la cookie ya puesta, se carga el panel (si se cargó antes, se recarga).
        let _ = wv.navigate(url);
    }
    let _ = wv.hide();
    Ok(())
}

pub fn cerrar_panel<R: Runtime>(app: &AppHandle<R>) {
    if let Some(wv) = app.get_webview(PANEL) {
        let _ = wv.close();
    }
    cerrar_servicio(app);
}

/// Ejecuta JavaScript en el panel; si aún está cargando, queda en cola.
pub fn eval_panel<R: Runtime>(app: &AppHandle<R>, js: String) {
    let estado = app.state::<Estado>();
    match app.get_webview(PANEL) {
        Some(wv) if estado.panel_listo.load(Ordering::SeqCst) => {
            let _ = wv.eval(js);
        }
        Some(_) => {
            if let Ok(mut p) = estado.panel_pendiente.lock() {
                p.push(js);
            }
        }
        None => {}
    }
}

pub fn mostrar_panel<R: Runtime>(app: &AppHandle<R>, ver: bool) {
    if let Some(wv) = app.get_webview(PANEL) {
        let (x, y, w, h) = rect_de(&app.state::<Estado>(), "panel");
        if ver {
            let _ = wv.set_position(LogicalPosition::new(x, y));
            let _ = wv.set_size(LogicalSize::new(w, h));
            let _ = wv.show();
        } else {
            let _ = wv.hide();
        }
    }
}

// ---------------------------------------------------------------- un servicio

pub fn cerrar_servicio<R: Runtime>(app: &AppHandle<R>) {
    let estado = app.state::<Estado>();
    let actual = estado.servicio.lock().ok().and_then(|mut s| s.take());
    if let Some(s) = actual {
        if let Some(wv) = app.get_webview(&s.etiqueta) {
            let _ = wv.close();
        }
    }
}

/// Abre un servicio del servidor dentro de la ventana. Jellyfin entra solo (sin pedir usuario y clave).
pub async fn abrir_servicio<R: Runtime>(app: &AppHandle<R>, titulo: &str, url: &str) -> Result<(), String> {
    let estado = app.state::<Estado>();
    let api = estado.api().ok_or("No hay sesión.")?;
    let destino: url::Url = url.parse().map_err(|_| "Dirección no válida.".to_string())?;
    // Antes de abrir nada, se mira que el servicio responda: así el mensaje es claro y no queda una pantalla en blanco.
    let sondeo = reqwest::Client::builder().connect_timeout(Duration::from_secs(4)).timeout(Duration::from_secs(8)).build().map_err(|e| e.to_string())?;
    if sondeo.get(url).send().await.is_err() {
        return Err(format!("No se pudo abrir {titulo}. ¿Está iniciado el servicio?"));
    }
    cerrar_servicio(app);
    let n = estado.contador.fetch_add(1, Ordering::SeqCst);
    let etiqueta = format!("servicio-{n}");
    let es_jellyfin = titulo.to_lowercase().contains("jellyfin");
    let (x, y, w, h) = rect_de(&estado, "servicio");

    let lista = Arc::new(tokio::sync::Notify::new());
    let lista2 = lista.clone();
    let url_base = url.to_string();
    let app_nav = app.clone();
    let app_nueva = app.clone();
    let primera: url::Url = if es_jellyfin {
        let mut u = destino.clone();
        u.set_path("/System/Info/Public");
        u.set_query(None);
        u.set_fragment(None);
        u
    } else {
        destino.clone()
    };
    let constructor = WebviewBuilder::new(&etiqueta, WebviewUrl::External(primera))
        .on_navigation(move |u| {
            if u.scheme() == "about" || u.scheme() == "blob" || u.scheme() == "data" {
                return true;
            }
            if abrir_fuera(u.as_str(), &url_base) {
                abrir_en_navegador(&app_nav, u.as_str());
                return false;
            }
            true
        })
        .on_new_window(move |u, _| {
            abrir_en_navegador(&app_nueva, u.as_str());
            NewWindowResponse::Deny
        })
        .on_download(manejar_descarga(app.clone()))
        .on_page_load(move |_, carga| {
            if matches!(carga.event(), PageLoadEvent::Finished) {
                lista2.notify_one();
            }
        });
    let ventana = ventana(app)?;
    let wv = ventana.add_child(constructor, LogicalPosition::new(x, y), LogicalSize::new(w, h)).map_err(|e| format!("No se pudo abrir {titulo}: {e}"))?;
    if let Ok(mut s) = estado.servicio.lock() {
        *s = Some(ServicioAbierto { etiqueta: etiqueta.clone(), url: url.to_string() });
    }
    mostrar_panel(app, false);

    if es_jellyfin {
        // 1) pedir la sesión (si falla o tarda, Jellyfin se abre igual con su pantalla de acceso);
        // 2) con la página mínima cargada, dejar la sesión guardada en su almacenamiento;
        // 3) abrir Jellyfin de verdad, una sola vez.
        let sesion = tokio::time::timeout(Duration::from_secs(12), api.sesion_jellyfin()).await.ok().flatten();
        if let Some(s) = sesion {
            if tokio::time::timeout(Duration::from_secs(8), lista.notified()).await.is_ok() {
                let g = |k: &str| s.get(k).and_then(|v| v.as_str()).unwrap_or("").to_string();
                let js = svubu_nucleo::jellyfin::js_credenciales(&g("ServerId"), &g("ServerName"), &g("UserId"), &g("AccessToken"));
                let _ = wv.eval(js);
                tokio::time::sleep(Duration::from_millis(400)).await;
            }
        }
        let _ = wv.navigate(destino);
    }
    Ok(())
}

pub fn servicio_actual<R: Runtime>(app: &AppHandle<R>) -> Option<(Webview<R>, String)> {
    let s = app.state::<Estado>().servicio.lock().ok()?.clone()?;
    Some((app.get_webview(&s.etiqueta)?, s.url))
}

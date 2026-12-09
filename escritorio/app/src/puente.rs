//! Órdenes que el panel del servidor puede llamar a través del puente (`window.AndroidApp`, ver `puente.js`).
//! Solo valen desde el visor `panel` y solo si la página es del propio servidor (lo exige el permiso de la sesión).

use crate::estado::Estado;
use crate::paneles;
use svubu_nucleo::direccion::es_del_servidor;
use tauri::{AppHandle, Emitter, Manager, State, Webview};
use tauri_plugin_clipboard_manager::ClipboardExt;
use tauri_plugin_notification::NotificationExt;

fn del_panel(wv: &Webview) -> bool {
    wv.label() == paneles::PANEL
}

/// El panel pide abrir un servicio (Jellyfin, qBittorrent…) en la ventana. Lo ajeno al servidor va al navegador.
#[tauri::command]
pub fn puente_abrir(app: AppHandle, wv: Webview, estado: State<'_, Estado>, url: String, titulo: String) {
    if !del_panel(&wv) {
        return;
    }
    let host = estado.api().map(|a| a.host()).unwrap_or_default();
    if es_del_servidor(&url, &host) {
        let _ = app.emit_to(paneles::UI, "abrir-servicio", serde_json::json!({ "titulo": titulo, "url": url }));
    } else {
        paneles::abrir_en_navegador(&app, &url);
    }
}

#[tauri::command]
pub fn puente_navegador(app: AppHandle, wv: Webview, url: String) {
    if del_panel(&wv) {
        paneles::abrir_en_navegador(&app, &url);
    }
}

#[tauri::command]
pub fn puente_pegar(app: AppHandle, wv: Webview) -> String {
    if !del_panel(&wv) {
        return String::new();
    }
    app.clipboard().read_text().unwrap_or_default()
}

#[tauri::command]
pub fn puente_copiar(app: AppHandle, wv: Webview, texto: String) {
    if del_panel(&wv) {
        let _ = app.clipboard().write_text(texto);
    }
}

/// Aviso del servidor. Con la ventana a la vista el panel ya lo muestra en pantalla; fuera de ella se notifica aquí
/// (y la revisión de fondo no lo repite: en cada momento avisa una sola parte).
#[tauri::command]
pub fn puente_notificar(app: AppHandle, wv: Webview, estado: State<'_, Estado>, titulo: String, texto: String) {
    if !del_panel(&wv) {
        return;
    }
    if estado.primera_vez(&format!("{titulo}\n{texto}")) {
        let _ = app.notification().builder().title(titulo).body(texto).show();
    }
}

#[tauri::command]
pub fn puente_sesion_caducada(app: AppHandle, wv: Webview) {
    if del_panel(&wv) {
        let _ = app.emit_to(paneles::UI, "sesion-caducada", ());
    }
}

#[tauri::command]
pub fn puente_version(wv: Webview) -> String {
    if del_panel(&wv) {
        env!("CARGO_PKG_VERSION").to_string()
    } else {
        String::new()
    }
}

/// Da permiso, solo al panel del servidor, de llamar a las órdenes del puente. Se agrega al iniciar sesión porque la dirección
/// del servidor no se conoce antes.
pub fn permitir_puente(app: &AppHandle, base: &str) -> Result<(), String> {
    use tauri::ipc::CapabilityBuilder;
    let n = app.state::<Estado>().contador.fetch_add(1, std::sync::atomic::Ordering::SeqCst);
    let mut c = CapabilityBuilder::new(format!("puente-{n}")).window(paneles::VENTANA).webview(paneles::PANEL).remote(format!("{base}/*"));
    for orden in ["abrir", "navegador", "pegar", "copiar", "notificar", "sesion-caducada", "version"] {
        c = c.permission(format!("allow-puente-{orden}"));
    }
    app.add_capability(c).map_err(|e| format!("No se pudo preparar el puente con el panel: {e}"))
}

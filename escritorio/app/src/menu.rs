//! Menú de la app. En macOS es la barra de menús (sin «Edición», copiar y pegar no funcionan dentro de las vistas web);
//! en Windows es una barra dentro de la ventana, sin lo propio del Mac.

use crate::{paneles, torrents};
use tauri::menu::{Menu, MenuItemBuilder, SubmenuBuilder};
use tauri::{AppHandle, Emitter, Manager};

const SECCIONES: [(&str, &str, &str); 6] = [
    ("ir-Inicio", "Inicio", "CmdOrCtrl+1"),
    ("ir-Sistema", "Sistema", "CmdOrCtrl+2"),
    ("ir-Medios", "Medios", "CmdOrCtrl+3"),
    ("ir-IA", "IA", "CmdOrCtrl+4"),
    ("ir-Trades", "Trades", "CmdOrCtrl+5"),
    ("ir-Ajustes", "Ajustes", "CmdOrCtrl+6"),
];

pub fn crear(app: &AppHandle) -> tauri::Result<Menu<tauri::Wry>> {
    let mut archivo = SubmenuBuilder::new(app, "Archivo")
        .item(&MenuItemBuilder::with_id("magnet", "Agregar enlace magnet del portapapeles").accelerator("CmdOrCtrl+Shift+M").build(app)?)
        .item(&MenuItemBuilder::with_id("torrent", "Agregar archivo .torrent…").accelerator("CmdOrCtrl+O").build(app)?);
    #[cfg(target_os = "macos")]
    {
        archivo = archivo.separator().close_window();
    }
    // En macOS «Cerrar sesión» y «Salir» viven en el menú de la app.
    #[cfg(not(target_os = "macos"))]
    {
        archivo = archivo
            .separator()
            .item(&MenuItemBuilder::with_id("actualizaciones", "Buscar actualizaciones…").build(app)?)
            .item(&MenuItemBuilder::with_id("salir-sesion", "Cerrar sesión").build(app)?)
            .item(&MenuItemBuilder::with_id("salir", "Salir").accelerator("CmdOrCtrl+Q").build(app)?);
    }
    let archivo = archivo.build()?;
    let mut ver = SubmenuBuilder::new(app, "Ver");
    for (id, titulo, atajo) in SECCIONES {
        ver = ver.item(&MenuItemBuilder::with_id(id, titulo).accelerator(atajo).build(app)?);
    }
    let ver = ver
        .separator()
        .item(&MenuItemBuilder::with_id("recargar", "Recargar").accelerator("CmdOrCtrl+R").build(app)?)
        .item(&MenuItemBuilder::with_id("atras", "Atrás").accelerator("CmdOrCtrl+[").build(app)?);
    #[cfg(target_os = "macos")]
    let ver = ver.separator().fullscreen();
    let ver = ver.build()?;
    let ventana = SubmenuBuilder::new(app, "Ventana").minimize().maximize().build()?;

    #[cfg(target_os = "macos")]
    {
        let app_menu = SubmenuBuilder::new(app, "skyserver")
            .item(&tauri::menu::PredefinedMenuItem::about(app, Some("Acerca de skyserver"), None)?)
            .separator()
            .item(&MenuItemBuilder::with_id("actualizaciones", "Buscar actualizaciones…").build(app)?)
            .item(&MenuItemBuilder::with_id("salir-sesion", "Cerrar sesión").build(app)?)
            .separator()
            .services()
            .separator()
            .hide()
            .hide_others()
            .show_all()
            .separator()
            .quit()
            .build()?;
        let edicion = SubmenuBuilder::new(app, "Edición").undo().redo().separator().cut().copy().paste().select_all().build()?;
        return Menu::with_items(app, &[&app_menu, &archivo, &edicion, &ver, &ventana]);
    }
    #[cfg(not(target_os = "macos"))]
    Menu::with_items(app, &[&archivo, &ver, &ventana])
}

/// Atiende un elemento del menú. Lo que toca la interfaz se le avisa por un evento.
pub fn atender(app: &AppHandle, id: &str) {
    match id {
        "salir" => app.exit(0),
        "actualizaciones" => {
            let app = app.clone();
            tauri::async_runtime::spawn(async move { crate::actualizar::buscar(&app, true).await });
        }
        "magnet" => torrents::pegar(app),
        "torrent" => torrents::elegir_archivo(app),
        "salir-sesion" | "recargar" | "atras" => {
            let _ = app.emit_to(paneles::UI, "menu", id);
        }
        otro if otro.starts_with("ir-") => {
            if let Some(v) = app.get_window(paneles::VENTANA) {
                let _ = v.show();
            }
            let _ = app.emit_to(paneles::UI, "ir", otro.trim_start_matches("ir-"));
        }
        _ => {}
    }
}

//! Icono de la barra de menús (con la temperatura y el uso del servidor al lado), y el trabajo de fondo:
//! datos del servidor para ese icono y avisos con la ventana cerrada.

use crate::estado::Estado;
use crate::{paneles, torrents};
use std::sync::atomic::Ordering;
use std::time::Duration;
use svubu_nucleo::avisos::{self, Vuelta};
use svubu_nucleo::modelos::Metricas;
use tauri::menu::{MenuBuilder, MenuItemBuilder};
use tauri::tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent};
use tauri::{AppHandle, Emitter, Manager};
use tauri_plugin_notification::NotificationExt;

pub const ID: &str = "bandeja";

pub fn crear(app: &AppHandle) -> tauri::Result<()> {
    let menu = MenuBuilder::new(app)
        .item(&MenuItemBuilder::with_id("abrir", "Abrir skyserver").build(app)?)
        .item(&MenuItemBuilder::with_id("magnet", "Agregar enlace magnet del portapapeles").build(app)?)
        .separator()
        .item(&MenuItemBuilder::with_id("salir", "Salir").build(app)?)
        .build()?;
    // macOS: icono monocromo que el sistema tiñe; Windows: icono de color (la bandeja no tiñe nada).
    let bandeja = TrayIconBuilder::with_id(ID);
    #[cfg(target_os = "macos")]
    let bandeja = bandeja.icon_templated(tauri::image::Image::from_bytes(include_bytes!("../icons/bandeja.png"))?.to_owned());
    #[cfg(not(target_os = "macos"))]
    let bandeja = bandeja.icon(tauri::image::Image::from_bytes(include_bytes!("../icons/32x32.png"))?.to_owned());
    bandeja
        .tooltip("skyserver")
        .menu(&menu)
        .show_menu_on_left_click(false)
        .on_menu_event(|app, ev| match ev.id().as_ref() {
            "abrir" => torrents::mostrar_ventana(app),
            "magnet" => torrents::pegar(app),
            "salir" => app.exit(0),
            _ => {}
        })
        .on_tray_icon_event(|icono, ev| {
            if let TrayIconEvent::Click { button: MouseButton::Left, button_state: MouseButtonState::Up, .. } = ev {
                torrents::mostrar_ventana(icono.app_handle());
            }
        })
        .build(app)?;
    Ok(())
}

fn redondo(x: f64) -> i64 {
    x.round() as i64
}

/// Texto corto para la barra de menús: «45° 12%».
pub fn titulo(m: &Metricas) -> String {
    let mut partes = Vec::new();
    if let Some(t) = m.temp {
        partes.push(format!("{}°", redondo(t)));
    }
    if let Some(c) = &m.cpu {
        partes.push(format!("{}%", redondo(c.percent)));
    }
    partes.join(" ")
}

fn detalle(m: &Metricas) -> String {
    let mut v = vec![if m.hostname.is_empty() { "skyserver".to_string() } else { m.hostname.clone() }];
    if let Some(t) = m.temp {
        v.push(format!("Temperatura {}°", redondo(t)));
    }
    if let Some(c) = &m.cpu {
        v.push(format!("CPU {}%", redondo(c.percent)));
    }
    if let Some(r) = &m.ram {
        v.push(format!("Memoria {}%", redondo(r.percent)));
    }
    if let Some(r) = &m.red {
        v.push(format!("Internet ↓ {} ↑ {}", svubu_nucleo::formatos::fmt_vel(Some(r.baja as f64)), svubu_nucleo::formatos::fmt_vel(Some(r.sube as f64))));
    }
    v.join("\n")
}

pub fn poner_titulo(app: &AppHandle, m: Option<&Metricas>) {
    if let Some(t) = app.tray_by_id(ID) {
        match m {
            Some(m) => {
                let _ = t.set_title(Some(titulo(m)));
                // Windows corta el texto emergente a 127 caracteres; en macOS el dato va junto al icono.
                let mut d = detalle(m);
                if d.chars().count() > 120 {
                    d = d.chars().take(119).collect::<String>() + "…";
                }
                let _ = t.set_tooltip(Some(d));
            }
            None => {
                let _ = t.set_title(None::<String>);
                let _ = t.set_tooltip(Some("skyserver"));
            }
        }
    }
}

/// Datos del servidor para la interfaz y la barra de menús: cada 5 s con la ventana a la vista, cada 20 s si no.
pub fn iniciar_sondeo(app: AppHandle) {
    tauri::async_runtime::spawn(async move {
        loop {
            let estado = app.state::<Estado>();
            let espera = if estado.a_la_vista.load(Ordering::SeqCst) { 5 } else { 20 };
            if let Some(api) = estado.api() {
                match api.metricas().await {
                    Ok(m) => {
                        poner_titulo(&app, Some(&m));
                        let _ = app.emit_to(paneles::UI, "metricas", &m);
                        let _ = app.emit_to(paneles::UI, "conexion", serde_json::json!({ "ok": true }));
                        if let Ok(mut u) = estado.ultima.lock() {
                            *u = Some(m);
                        }
                    }
                    Err(e) if e.es_sesion_caducada() => {
                        let _ = app.emit_to(paneles::UI, "sesion-caducada", ());
                    }
                    Err(e) => {
                        let _ = app.emit_to(paneles::UI, "conexion", serde_json::json!({ "ok": false, "mensaje": e.to_string() }));
                    }
                }
            }
            tokio::time::sleep(Duration::from_secs(espera)).await;
        }
    });
}

/// Avisos con la ventana cerrada: cada minuto pregunta al servidor (con el permiso que solo sirve para leer avisos)
/// y notifica. Con la ventana a la vista solo avanza hasta el último aviso: de mostrarlos se encarga el panel.
pub fn iniciar_avisos(app: AppHandle) {
    tauri::async_runtime::spawn(async move {
        loop {
            tokio::time::sleep(Duration::from_secs(60)).await;
            let estado = app.state::<Estado>();
            let actual = estado.prefs.lock().map(|p| p.avisos.clone()).unwrap_or_default();
            if actual.base.is_empty() || actual.permiso.is_empty() || estado.api().is_none() {
                continue;
            }
            match avisos::revisar(&actual, estado.a_la_vista.load(Ordering::SeqCst)).await {
                Vuelta::Nada => {}
                Vuelta::PermisoAnulado => {
                    if let Ok(mut p) = estado.prefs.lock() {
                        p.avisos = Default::default();
                    }
                    estado.guardar();
                }
                Vuelta::Avisos { nuevos, ultimo } => {
                    if let Ok(mut p) = estado.prefs.lock() {
                        p.avisos.ultimo = ultimo;
                    }
                    estado.guardar();
                    for (t, c) in avisos::agrupar(nuevos) {
                        if estado.primera_vez(&format!("{t}\n{c}")) {
                            let _ = app.notification().builder().title(t).body(c).show();
                        }
                    }
                }
            }
        }
    });
}

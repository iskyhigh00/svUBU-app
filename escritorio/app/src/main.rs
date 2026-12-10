// En Windows no abre una ventana de consola.
#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod actualizar;
mod bandeja;
mod estado;
mod huella;
mod menu;
mod ordenes;
mod paneles;
mod puente;
mod torrents;

use estado::Estado;
use std::sync::atomic::Ordering;
use tauri::webview::WebviewBuilder;
use tauri::window::WindowBuilder;
use tauri::{LogicalPosition, LogicalSize, Manager, RunEvent, WebviewUrl, WindowEvent};
use tauri_plugin_notification::NotificationExt;

fn main() {
    let constructor = tauri::Builder::default();
    // Windows: registra el esquema magnet: al instalar (lo declara tauri.windows.conf.json); los enlaces llegan por argumentos.
    #[cfg(windows)]
    let constructor = constructor.plugin(tauri_plugin_deep_link::init());
    let app = constructor
        .plugin(tauri_plugin_single_instance::init(|app, args, _cwd| {
            // Segunda copia (por ejemplo, al tocar un enlace magnet con la app ya abierta): se usa la que ya está.
            torrents::mostrar_ventana(app);
            torrents::de_argumentos(app, &args);
        }))
        .plugin(tauri_plugin_notification::init())
        .plugin(tauri_plugin_dialog::init())
        .plugin(tauri_plugin_opener::init())
        .plugin(tauri_plugin_updater::Builder::new().build())
        .plugin(tauri_plugin_clipboard_manager::init())
        .setup(|app| {
            let dir = app.path().app_config_dir()?;
            app.manage(Estado::nuevo(dir.join("preferencias.json")));

            let ventana = WindowBuilder::new(app, paneles::VENTANA)
                .title("skyserver")
                .inner_size(1180.0, 800.0)
                .min_inner_size(820.0, 580.0)
                .build()?;
            let tamano = ventana.inner_size()?.to_logical::<f64>(ventana.scale_factor()?);
            ventana.add_child(
                WebviewBuilder::new(paneles::UI, WebviewUrl::App("index.html".into())).auto_resize(),
                LogicalPosition::new(0.0, 0.0),
                LogicalSize::new(tamano.width, tamano.height),
            )?;

            app.set_menu(menu::crear(app.handle())?)?;
            app.on_menu_event(|app, ev| menu::atender(app, ev.id().as_ref()));
            bandeja::crear(app.handle())?;
            bandeja::iniciar_sondeo(app.handle().clone());
            bandeja::iniciar_avisos(app.handle().clone());
            actualizar::iniciar(app.handle().clone());
            // Permiso de notificaciones (el sistema pregunta una sola vez).
            let _ = app.notification().request_permission();
            // Un magnet o .torrent que abrió la app por primera vez (Windows y Linux lo reciben por la línea de comandos).
            let args: Vec<String> = std::env::args().skip(1).collect();
            torrents::de_argumentos(app.handle(), &args);
            Ok(())
        })
        .on_window_event(|ventana, evento| {
            if ventana.label() != paneles::VENTANA {
                return;
            }
            match evento {
                // Cerrar la ventana no cierra la app: sigue en la barra de menús (con sus avisos). Salir es Cmd+Q (Ctrl+Q en Windows).
                WindowEvent::CloseRequested { api, .. } => {
                    api.prevent_close();
                    let _ = ventana.hide();
                    ventana.app_handle().state::<Estado>().a_la_vista.store(false, Ordering::SeqCst);
                }
                WindowEvent::Focused(foco) => {
                    ventana.app_handle().state::<Estado>().a_la_vista.store(*foco, Ordering::SeqCst);
                }
                _ => {}
            }
        })
        .on_webview_event(|wv, evento| {
            // Arrastrar un .torrent a la ventana.
            if let tauri::WebviewEvent::DragDrop(tauri::DragDropEvent::Drop { paths, .. }) = evento {
                let args: Vec<String> = paths.iter().map(|p| p.to_string_lossy().to_string()).collect();
                torrents::de_argumentos(wv.app_handle(), &args);
            }
        })
        .invoke_handler(tauri::generate_handler![
            ordenes::entorno,
            ordenes::buscar_servidor,
            ordenes::preferencias,
            ordenes::iniciar_sesion,
            ordenes::cerrar_sesion,
            ordenes::refrescar,
            ordenes::metricas_ahora,
            ordenes::red_internet,
            ordenes::uso_antena,
            ordenes::accion_torrent,
            ordenes::admin_preguntar,
            ordenes::admin_revisar,
            ordenes::admin_decidir,
            ordenes::admin_limpiar,
            ordenes::admin_leidos,
            ordenes::colocar,
            ordenes::mostrar_panel,
            ordenes::panel_ir_grupo,
            ordenes::panel_ir_tab,
            ordenes::panel_atras,
            ordenes::panel_recargar,
            ordenes::abrir_servicio,
            ordenes::cerrar_servicio,
            ordenes::servicio_recargar,
            ordenes::servicio_navegador,
            ordenes::huella_estado,
            ordenes::huella_activar,
            ordenes::huella_entrar,
            ordenes::huella_olvidar,
            ordenes::torrent_pegar,
            ordenes::info_app,
            puente::puente_abrir,
            puente::puente_navegador,
            puente::puente_pegar,
            puente::puente_copiar,
            puente::puente_notificar,
            puente::puente_sesion_caducada,
            puente::puente_version,
        ])
        .build(tauri::generate_context!())
        .expect("no se pudo iniciar la app");

    app.run(|app, evento| match evento {
        // macOS: enlaces magnet y archivos .torrent que abren la app.
        #[cfg(any(target_os = "macos", target_os = "ios"))]
        RunEvent::Opened { urls } => {
            let args: Vec<String> = urls.iter().map(|u| u.to_string()).collect();
            torrents::de_argumentos(app, &args);
        }
        // Al tocar el icono del Dock con la ventana oculta, vuelve a aparecer.
        #[cfg(target_os = "macos")]
        RunEvent::Reopen { .. } => torrents::mostrar_ventana(app),
        // La app sigue viva en la barra de menús aunque no haya ventana; solo sale con «Salir».
        RunEvent::ExitRequested { api, code, .. } if code.is_none() => api.prevent_exit(),
        _ => {
            let _ = app;
        }
    });
}

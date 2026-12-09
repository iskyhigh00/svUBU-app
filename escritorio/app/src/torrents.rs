//! Torrents que llegan a la app: un enlace magnet (al tocarlo en el navegador), un archivo .torrent (abrir con la app o
//! arrastrarlo a la ventana) o un enlace copiado. Se pregunta si es película o serie y se agrega a qBittorrent.

use crate::estado::Estado;
use crate::paneles;
use svubu_nucleo::torrent::{pedido_de_argumento, pedido_de_texto, TorrentPedido};
use tauri::{AppHandle, Emitter, Manager};
use tauri_plugin_clipboard_manager::ClipboardExt;
use tauri_plugin_dialog::{DialogExt, MessageDialogButtons, MessageDialogKind, MessageDialogResult};

pub fn mostrar_ventana(app: &AppHandle) {
    if let Some(v) = app.get_window(paneles::VENTANA) {
        let _ = v.show();
        let _ = v.unminimize();
        let _ = v.set_focus();
    }
}

fn aviso(app: &AppHandle, texto: String, tipo: &str) {
    let _ = app.emit_to(paneles::UI, "aviso", serde_json::json!({ "texto": texto, "tipo": tipo }));
}

/// Llegó un torrent. Sin sesión queda esperando; con sesión se pregunta de inmediato.
pub fn recibir(app: &AppHandle, pedido: TorrentPedido) {
    let estado = app.state::<Estado>();
    if estado.api().is_none() {
        if let Ok(mut t) = estado.torrent.lock() {
            *t = Some(pedido);
        }
        mostrar_ventana(app);
        aviso(app, "Entra al servidor para agregar el torrent.".into(), "info");
        return;
    }
    preguntar(app, pedido);
}

/// Tras iniciar sesión: si había un torrent esperando, se pregunta ahora.
pub fn retomar_pendiente(app: &AppHandle) {
    let pedido = app.state::<Estado>().torrent.lock().ok().and_then(|mut t| t.take());
    if let Some(p) = pedido {
        preguntar(app, p);
    }
}

fn preguntar(app: &AppHandle, pedido: TorrentPedido) {
    mostrar_ventana(app);
    let app2 = app.clone();
    app.dialog()
        .message(format!("«{}»\n\nSe descarga y prepara en el disco del sistema. ¿Dónde va cuando esté lista?", pedido.nombre))
        .title("Agregar a qBittorrent")
        .kind(MessageDialogKind::Info)
        .buttons(MessageDialogButtons::YesNoCancelCustom("Película".into(), "Serie".into(), "Cancelar".into()))
        .show_with_result(move |r| {
            let destino = match r {
                MessageDialogResult::Custom(t) if t == "Película" => "",
                MessageDialogResult::Custom(t) if t == "Serie" => "series",
                MessageDialogResult::Yes => "",
                MessageDialogResult::No => "series",
                _ => return,
            };
            let app3 = app2.clone();
            tauri::async_runtime::spawn(async move { agregar(&app3, pedido, destino).await });
        });
}

async fn agregar(app: &AppHandle, pedido: TorrentPedido, destino: &str) {
    let Some(api) = app.state::<Estado>().api() else {
        aviso(app, "No hay sesión con el servidor.".into(), "error");
        return;
    };
    let r = match (&pedido.enlace, &pedido.datos) {
        (Some(e), _) => api.agregar_enlace(e, destino).await,
        (None, Some(d)) => api.agregar_archivo(d.clone(), &pedido.nombre, destino).await,
        _ => return,
    };
    match r {
        Ok(m) => aviso(app, format!("«{}»: {m}", pedido.nombre), "ok"),
        Err(e) => aviso(app, format!("No se pudo agregar «{}»: {e}", pedido.nombre), "error"),
    }
}

/// Lo que llega por «abrir con…» o por la línea de comandos.
pub fn de_argumentos(app: &AppHandle, args: &[String]) {
    for a in args {
        if let Some(p) = pedido_de_argumento(a) {
            recibir(app, p);
            return;
        }
    }
}

/// Toma un enlace magnet (o la dirección de un .torrent) del portapapeles.
pub fn pegar(app: &AppHandle) {
    let texto = app.clipboard().read_text().unwrap_or_default();
    match pedido_de_texto(&texto) {
        Some(p) => recibir(app, p),
        None => {
            mostrar_ventana(app);
            aviso(app, "En el portapapeles no hay un enlace magnet ni la dirección de un .torrent.".into(), "info");
        }
    }
}

/// Elegir un .torrent del disco.
pub fn elegir_archivo(app: &AppHandle) {
    let app2 = app.clone();
    app.dialog().file().add_filter("Archivos torrent", &["torrent"]).pick_file(move |ruta| {
        if let Some(r) = ruta.and_then(|r| r.into_path().ok()) {
            match pedido_de_argumento(&r.to_string_lossy()) {
                Some(p) => recibir(&app2, p),
                None => aviso(&app2, "Ese archivo no parece un .torrent.".into(), "error"),
            }
        }
    });
}

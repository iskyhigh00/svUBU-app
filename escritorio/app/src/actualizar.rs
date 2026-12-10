//! Actualización automática de la app: revisa una publicación firmada y, si hay una versión nueva, se lo pregunta
//! a la persona. El panel web no pasa por aquí: se carga en vivo desde el servidor y siempre está al día.

use crate::paneles;
use std::sync::Mutex;
use std::time::Duration;
use tauri::{AppHandle, Emitter};
use tauri_plugin_dialog::{DialogExt, MessageDialogButtons};
use tauri_plugin_updater::UpdaterExt;

/// Última versión de la que ya se preguntó (para no insistir en cada revisión).
static PREGUNTADA: Mutex<String> = Mutex::new(String::new());

fn aviso(app: &AppHandle, texto: &str, tipo: &str) {
    let _ = app.emit_to(paneles::UI, "aviso", serde_json::json!({ "texto": texto, "tipo": tipo }));
}

/// Revisa si hay una versión nueva. `manual`: la pidió la persona (se responde siempre y se pregunta de nuevo).
pub async fn buscar(app: &AppHandle, manual: bool) {
    let revisor = match app.updater() {
        Ok(r) => r,
        Err(e) => {
            if manual {
                aviso(app, &format!("No se pudo revisar las actualizaciones: {e}"), "error");
            }
            return;
        }
    };
    match revisor.check().await {
        Ok(Some(nueva)) => {
            if !manual {
                let mut ya = PREGUNTADA.lock().unwrap_or_else(|p| p.into_inner());
                if *ya == nueva.version {
                    return;
                }
                *ya = nueva.version.clone();
            }
            // Cuadro nativo: la interfaz puede estar tapada por el panel web.
            let notas = nueva.body.clone().filter(|n| !n.trim().is_empty()).map(|n| format!("\n\n{n}")).unwrap_or_default();
            let texto = format!("Hay una versión nueva de skyserver ({}). Se descarga, se instala y la app se reinicia.{notas}", nueva.version);
            let app2 = app.clone();
            app.dialog()
                .message(texto)
                .title("Actualización disponible")
                .buttons(MessageDialogButtons::OkCancelCustom("Actualizar ahora".into(), "Después".into()))
                .show(move |acepto| {
                    if acepto {
                        aviso(&app2, "Descargando la actualización…", "info");
                        tauri::async_runtime::spawn(async move {
                            if let Err(e) = instalar(&app2).await {
                                aviso(&app2, &e, "error");
                            }
                        });
                    }
                });
        }
        Ok(None) => {
            if manual {
                aviso(app, "Ya tienes la última versión.", "ok");
            }
        }
        Err(e) => {
            if manual {
                aviso(app, &format!("No se pudo revisar las actualizaciones: {e}"), "error");
            }
        }
    }
}

/// Revisión al abrir la app y después cada 6 horas.
pub fn iniciar(app: AppHandle) {
    tauri::async_runtime::spawn(async move {
        tokio::time::sleep(Duration::from_secs(20)).await;
        loop {
            buscar(&app, false).await;
            tokio::time::sleep(Duration::from_secs(6 * 3600)).await;
        }
    });
}

/// Descarga e instala la versión nueva, y reinicia la app.
async fn instalar(app: &AppHandle) -> Result<(), String> {
    let revisor = app.updater().map_err(|e| e.to_string())?;
    let nueva = revisor
        .check()
        .await
        .map_err(|e| e.to_string())?
        .ok_or_else(|| "Ya tienes la última versión.".to_string())?;
    nueva
        .download_and_install(|_trozo, _total| {}, || {})
        .await
        .map_err(|e| format!("No se pudo actualizar: {e}"))?;
    app.restart()
}

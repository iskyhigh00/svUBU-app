//! Órdenes que llama la interfaz propia de la app (pantalla de acceso, Inicio, barras).

use crate::estado::Estado;
use crate::{bandeja, huella, paneles, puente, torrents};
use serde::{Deserialize, Serialize};
use svubu_nucleo::descubrir;
use svubu_nucleo::direccion::normalizar_base;
use svubu_nucleo::modelos::*;
use svubu_nucleo::{Api, ApiError};
use tauri::{AppHandle, Manager, State};

type Res<T> = Result<T, String>;

fn api_de(estado: &Estado) -> Res<Api> {
    estado.api().ok_or_else(|| "No hay sesión con el servidor.".to_string())
}

fn msg(e: ApiError) -> String {
    e.to_string()
}

// ---------------------------------------------------------------- acceso

#[derive(Serialize)]
pub struct PrefsUi {
    pub direccion: String,
    pub recientes: Vec<String>,
    pub huella: bool,
}

#[tauri::command]
pub fn preferencias(estado: State<'_, Estado>) -> PrefsUi {
    let p = estado.prefs.lock().map(|p| p.clone()).unwrap_or_default();
    PrefsUi { direccion: p.direccion, recientes: p.recientes, huella: p.huella && huella::guardada() }
}

#[tauri::command]
pub fn entorno() -> descubrir::Entorno {
    descubrir::leer_entorno()
}

/// Busca el servidor en la red (primero las direcciones usadas antes). Puede tardar unos segundos.
#[tauri::command]
pub async fn buscar_servidor(estado: State<'_, Estado>) -> Res<Vec<String>> {
    let recientes = estado.prefs.lock().map(|p| p.recientes.clone()).unwrap_or_default();
    Ok(descubrir::buscar(recientes).await)
}

#[derive(Serialize)]
pub struct SesionIniciada {
    pub base: String,
    pub host: String,
    /// La contraseña recién usada ofrece activar Touch ID (solo si el sistema lo permite y aún no está activado).
    pub ofrecer_huella: bool,
}

#[tauri::command]
pub async fn iniciar_sesion(app: AppHandle, estado: State<'_, Estado>, direccion: String, clave: String) -> Res<SesionIniciada> {
    let base = normalizar_base(&direccion).ok_or("La dirección no es válida.")?;
    let api = Api::nueva(&base);
    api.login(&clave).await.map_err(|e| match e {
        ApiError::SinConexion => format!("No se pudo conectar con {base}. Revisa la dirección y que estés en la misma red que el servidor."),
        otro => otro.to_string(),
    })?;
    estado.recordar(&direccion);
    // El panel recibe la sesión y el puente; la interfaz lo muestra cuando se elige una sección.
    puente::permitir_puente(&app, &base)?;
    let cookie = api.cookie_sesion().and_then(|c| c.split_once('=').map(|(n, v)| (n.to_string(), v.to_string())));
    paneles::crear_panel(&app, &base, cookie)?;
    if let Ok(mut a) = estado.api.lock() {
        *a = Some(api.clone());
    }
    let host = api.host();
    // Permiso de avisos con la ventana cerrada (una vez por servidor). Un servidor antiguo sin esta función se ignora.
    let guardado = estado.prefs.lock().map(|p| p.avisos.base == base && !p.avisos.permiso.is_empty()).unwrap_or(false);
    if !guardado {
        if let Ok(permiso) = api.permiso_avisos().await {
            if let Ok(mut p) = estado.prefs.lock() {
                p.avisos = svubu_nucleo::avisos::EstadoAvisos { base: base.clone(), permiso, ultimo: -1 };
            }
            estado.guardar();
        }
    }
    let ofrecer = huella::disponible() && !huella::guardada();
    let app2 = app.clone();
    tauri::async_runtime::spawn(async move { torrents::retomar_pendiente(&app2) });
    Ok(SesionIniciada { base, host, ofrecer_huella: ofrecer })
}

/// Cierra la sesión al instante (sin esperar al servidor, que se entera aparte, anulando justo esa sesión).
#[tauri::command]
pub async fn cerrar_sesion(app: AppHandle, estado: State<'_, Estado>) -> Res<()> {
    let api = estado.api.lock().ok().and_then(|mut a| a.take());
    paneles::cerrar_panel(&app);
    if let Some(v) = app.get_webview(paneles::UI) {
        let _ = v.clear_all_browsing_data();
    }
    bandeja::poner_titulo(&app, None);
    if let Ok(mut u) = estado.ultima.lock() {
        *u = None;
    }
    let avisos_prev = estado.prefs.lock().map(|p| p.avisos.clone()).unwrap_or_default();
    if let Ok(mut p) = estado.prefs.lock() {
        p.avisos = Default::default();
    }
    estado.guardar();
    if let Some(api) = api {
        let cookie = api.cookie_sesion();
        tauri::async_runtime::spawn(async move {
            svubu_nucleo::avisos::revocar(&avisos_prev).await;
            api.logout(cookie).await;
        });
    }
    Ok(())
}

// ---------------------------------------------------------------- Touch ID

#[derive(Serialize)]
pub struct EstadoHuella {
    pub disponible: bool,
    pub activada: bool,
}

#[tauri::command]
pub fn huella_estado() -> EstadoHuella {
    EstadoHuella { disponible: huella::disponible(), activada: huella::guardada() }
}

#[tauri::command]
pub async fn huella_activar(estado: State<'_, Estado>, clave: String) -> Res<()> {
    let r = tauri::async_runtime::spawn_blocking(move || huella::guardar(&clave)).await.map_err(|e| e.to_string())?;
    r?;
    if let Ok(mut p) = estado.prefs.lock() {
        p.huella = true;
    }
    estado.guardar();
    Ok(())
}

/// Pide Touch ID y entrega la contraseña guardada (la interfaz la usa para iniciar sesión). None: canceló.
#[tauri::command]
pub async fn huella_entrar(estado: State<'_, Estado>) -> Res<Option<String>> {
    let r = tauri::async_runtime::spawn_blocking(huella::abrir).await.map_err(|e| e.to_string())?;
    if r.is_err() {
        // Si el llavero ya no tiene la contraseña, se deja de ofrecer.
        if !huella::guardada() {
            if let Ok(mut p) = estado.prefs.lock() {
                p.huella = false;
            }
            estado.guardar();
        }
    }
    r
}

#[tauri::command]
pub fn huella_olvidar(estado: State<'_, Estado>) {
    huella::olvidar();
    if let Ok(mut p) = estado.prefs.lock() {
        p.huella = false;
    }
    estado.guardar();
}

// ---------------------------------------------------------------- datos del Inicio

#[derive(Deserialize)]
pub struct ArgsRefresco {
    /// Una vuelta «completa» también pide servicios, admin y descargas (cada dos vueltas, como en la app Android).
    pub todo: bool,
    pub orden: String,
    pub abiertos: bool,
    /// Servicio de la lista de procesos cuyo detalle está abierto.
    pub proceso: Option<String>,
}

#[derive(Serialize, Default)]
pub struct Refresco {
    pub procesos: Option<Procesos>,
    pub detalle: Option<DetalleGrupo>,
    pub servicios: Option<Vec<ServicioEstado>>,
    pub admin: Option<AdminEstado>,
    pub descargas: Option<Descargas>,
    pub error: Option<String>,
    pub caducada: bool,
}

#[tauri::command]
pub async fn refrescar(estado: State<'_, Estado>, args: ArgsRefresco) -> Res<Refresco> {
    let api = api_de(&estado)?;
    let mut r = Refresco::default();
    let limite = if args.abiertos { 15 } else { 5 };
    match api.procesos(if args.orden == "ram" { "ram" } else { "cpu" }, limite).await {
        Ok(p) => r.procesos = Some(p),
        Err(e) if e.es_sesion_caducada() => {
            r.caducada = true;
            return Ok(r);
        }
        Err(e) => {
            r.error = Some(msg(e));
            return Ok(r);
        }
    }
    if let Some(n) = args.proceso {
        r.detalle = api.detalle_proceso(&n).await.ok(); // el detalle es opcional
    }
    if args.todo {
        match api.servicios().await {
            Ok(s) => r.servicios = Some(s),
            Err(e) if e.es_sesion_caducada() => r.caducada = true,
            Err(e) => r.error = Some(msg(e)),
        }
        r.admin = api.admin_estado().await.ok(); // panel antiguo sin admin
        r.descargas = api.descargas().await.ok(); // panel antiguo
    }
    Ok(r)
}

/// Métricas ahora mismo (apenas se inicia sesión no se espera al siguiente ciclo del sondeo).
#[tauri::command]
pub async fn metricas_ahora(app: AppHandle, estado: State<'_, Estado>) -> Res<Metricas> {
    let m = api_de(&estado)?.metricas().await.map_err(msg)?;
    bandeja::poner_titulo(&app, Some(&m));
    if let Ok(mut u) = estado.ultima.lock() {
        *u = Some(m.clone());
    }
    Ok(m)
}

#[tauri::command]
pub async fn red_internet(estado: State<'_, Estado>) -> Res<Option<RedInternet>> {
    api_de(&estado)?.internet().await.map_err(msg)
}

#[tauri::command]
pub async fn uso_antena(estado: State<'_, Estado>, id: String) -> Res<UsoAntena> {
    api_de(&estado)?.uso_antena(&id).await.map_err(msg)
}

#[tauri::command]
pub async fn accion_torrent(estado: State<'_, Estado>, hash: String, accion: String) -> Res<Descargas> {
    let api = api_de(&estado)?;
    api.accion_torrent(&hash, &accion).await.map_err(|e| format!("No se pudo {}: {e}", if accion == "pausar" { "pausar" } else { "reanudar" }))?;
    api.descargas().await.map_err(msg)
}

// ---------------------------------------------------------------- admin del servidor (IA)

/// Cada acción devuelve la conversación al día (la IA puede tardar: hasta 90 s).
#[tauri::command]
pub async fn admin_preguntar(estado: State<'_, Estado>, texto: String) -> Res<AdminEstado> {
    let api = api_de(&estado)?;
    let _ = api.admin_preguntar(&texto).await; // si falla, el panel deja la respuesta de error en la conversación
    api.admin_estado().await.map_err(msg)
}

#[tauri::command]
pub async fn admin_revisar(estado: State<'_, Estado>) -> Res<AdminEstado> {
    let api = api_de(&estado)?;
    let _ = api.admin_revisar().await;
    api.admin_estado().await.map_err(msg)
}

/// «confirmar» o «cancelar» una acción que propuso el admin.
#[tauri::command]
pub async fn admin_decidir(estado: State<'_, Estado>, id: String, que: String) -> Res<AdminEstado> {
    if que != "confirmar" && que != "cancelar" {
        return Err("Decisión no válida.".into());
    }
    let api = api_de(&estado)?;
    let _ = api.admin_decidir(&id, &que).await; // el panel deja el resultado en la conversación
    api.admin_estado().await.map_err(msg)
}

#[tauri::command]
pub async fn admin_limpiar(estado: State<'_, Estado>) -> Res<AdminEstado> {
    let api = api_de(&estado)?;
    api.admin_limpiar().await.map_err(msg)?;
    api.admin_estado().await.map_err(msg)
}

#[tauri::command]
pub async fn admin_leidos(estado: State<'_, Estado>) -> Res<AdminEstado> {
    let api = api_de(&estado)?;
    api.admin_leidos().await.map_err(msg)?;
    api.admin_estado().await.map_err(msg)
}

// ---------------------------------------------------------------- vistas web

/// La interfaz dice dónde va cada vista (`panel` o `servicio`), en píxeles lógicos de la ventana.
#[tauri::command]
pub fn colocar(app: AppHandle, destino: String, x: f64, y: f64, w: f64, h: f64) {
    paneles::colocar(&app, &destino, x, y, w, h);
}

#[tauri::command]
pub fn mostrar_panel(app: AppHandle, ver: bool) {
    paneles::mostrar_panel(&app, ver);
}

#[tauri::command]
pub fn panel_ir_grupo(app: AppHandle, grupo: String) {
    let g = serde_json::to_string(&grupo).unwrap_or_default();
    paneles::eval_panel(
        &app,
        format!(
            "if (window.svubuIrAGrupo) {{ svubuIrAGrupo({g}); }} else {{ var b = document.querySelector('#tabs button[data-group=' + JSON.stringify({g}) + ']'); if (b) b.click(); }}"
        ),
    );
}

#[tauri::command]
pub fn panel_ir_tab(app: AppHandle, id: String) {
    let i = serde_json::to_string(&id).unwrap_or_default();
    paneles::eval_panel(&app, format!("window.svubuIrATab && svubuIrATab({i});"));
}

/// «Atrás» dentro del panel: cierra la ventana o carpeta abierta o vuelve a la pestaña anterior. true si el panel lo atendió.
#[tauri::command]
pub async fn panel_atras(app: AppHandle) -> bool {
    let Some(wv) = app.get_webview(paneles::PANEL) else { return false };
    let (tx, rx) = tokio::sync::oneshot::channel::<String>();
    let tx = std::sync::Mutex::new(Some(tx));
    let enviado = wv.eval_with_callback("(window.svubuAtras ? svubuAtras() : false)", move |r| {
        if let Some(t) = tx.lock().ok().and_then(|mut t| t.take()) {
            let _ = t.send(r);
        }
    });
    if enviado.is_err() {
        return false;
    }
    tokio::time::timeout(std::time::Duration::from_secs(2), rx).await.ok().and_then(|r| r.ok()).is_some_and(|r| r.trim() == "true")
}

#[tauri::command]
pub fn panel_recargar(app: AppHandle) {
    if let Some(wv) = app.get_webview(paneles::PANEL) {
        let _ = wv.reload();
    }
}

#[tauri::command]
pub async fn abrir_servicio(app: AppHandle, titulo: String, url: String) -> Res<()> {
    paneles::abrir_servicio(&app, &titulo, &url).await
}

#[tauri::command]
pub fn cerrar_servicio(app: AppHandle) {
    paneles::cerrar_servicio(&app);
}

#[tauri::command]
pub fn servicio_recargar(app: AppHandle) {
    if let Some((wv, _)) = paneles::servicio_actual(&app) {
        let _ = wv.reload();
    }
}

#[tauri::command]
pub fn servicio_navegador(app: AppHandle) {
    if let Some((_, url)) = paneles::servicio_actual(&app) {
        paneles::abrir_en_navegador(&app, &url);
    }
}

// ---------------------------------------------------------------- varios

#[tauri::command]
pub fn torrent_pegar(app: AppHandle) {
    torrents::pegar(&app);
}

#[derive(Serialize)]
pub struct InfoApp {
    pub version: String,
    pub sistema: &'static str,
}

#[tauri::command]
pub fn info_app(app: AppHandle) -> InfoApp {
    InfoApp { version: app.package_info().version.to_string(), sistema: std::env::consts::OS }
}

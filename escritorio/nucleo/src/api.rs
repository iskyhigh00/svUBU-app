//! Cliente del panel: los mismos pedidos que hace la app Android (`Api.kt`), con las mismas esperas.

use crate::error::ApiError;
use crate::modelos::*;
use reqwest::cookie::{CookieStore, Jar};
use reqwest::{Client, RequestBuilder, Response};
use serde::de::DeserializeOwned;
use serde_json::{json, Value};
use std::sync::Arc;
use std::time::Duration;
use url::Url;

/// Nombre de la cookie de sesión del panel (`nucleo.py: COOKIE`).
pub const COOKIE_SESION: &str = "svubu_session";

#[derive(Clone)]
pub struct Api {
    base: String,
    jar: Arc<Jar>,
    cliente: Client,
    cliente_largo: Client,
}

fn construir(jar: &Arc<Jar>, lectura: u64) -> Client {
    Client::builder()
        .cookie_provider(jar.clone())
        .connect_timeout(Duration::from_secs(4))
        .timeout(Duration::from_secs(lectura))
        .redirect(reqwest::redirect::Policy::none())
        .user_agent(concat!("svubu-escritorio/", env!("CARGO_PKG_VERSION")))
        .build()
        .expect("cliente HTTP")
}

impl Api {
    /// `base` ya normalizada («http://host:8800», ver `direccion::normalizar_base`).
    pub fn nueva(base: &str) -> Api {
        let jar = Arc::new(Jar::default());
        Api { base: base.trim_end_matches('/').to_string(), cliente: construir(&jar, 15), cliente_largo: construir(&jar, 90), jar }
    }

    pub fn base(&self) -> &str {
        &self.base
    }

    pub fn host(&self) -> String {
        crate::direccion::host_de(&self.base).unwrap_or_default()
    }

    /// Valor de la cookie de sesión («svubu_session=…») tal como la tiene ahora el cliente; sirve para dársela al visor web
    /// (así el panel queda con la sesión sin pedir la contraseña dos veces) y para anular justo esa sesión al salir.
    pub fn cookie_sesion(&self) -> Option<String> {
        let url = Url::parse(&self.base).ok()?;
        let h = self.jar.cookies(&url)?;
        h.to_str().ok()?.split(';').map(str::trim).find(|c| c.starts_with(&format!("{COOKIE_SESION}="))).map(str::to_string)
    }

    fn url(&self, ruta: &str) -> String {
        format!("{}{}", self.base, ruta)
    }

    async fn enviar(&self, req: RequestBuilder) -> Result<Response, ApiError> {
        let r = req.send().await?;
        if r.status().is_success() {
            return Ok(r);
        }
        let codigo = r.status().as_u16();
        let cuerpo = r.text().await.unwrap_or_default();
        Err(ApiError::Servidor { codigo, mensaje: detalle_de(&cuerpo).unwrap_or_else(|| format!("Error {codigo} del servidor.")) })
    }

    async fn json<T: DeserializeOwned>(&self, req: RequestBuilder) -> Result<T, ApiError> {
        let cuerpo = self.enviar(req).await?.text().await?;
        serde_json::from_str(&cuerpo).map_err(|e| ApiError::Inesperado(e.to_string()))
    }

    async fn valor(&self, req: RequestBuilder) -> Result<Value, ApiError> {
        self.json(req).await
    }

    fn get(&self, ruta: &str) -> RequestBuilder {
        self.cliente.get(self.url(ruta))
    }

    fn post(&self, ruta: &str, cuerpo: Value) -> RequestBuilder {
        self.cliente.post(self.url(ruta)).json(&cuerpo)
    }

    // ----- sesión -----

    pub async fn login(&self, clave: &str) -> Result<(), ApiError> {
        self.enviar(self.post("/api/login", json!({ "password": clave }))).await.map(|_| ())
    }

    /// Avisa al servidor que esa sesión terminó. Va con la cookie dada (no con la del momento), así una sesión nueva no se ve afectada.
    pub async fn logout(&self, cookie: Option<String>) {
        let sin_jar = Client::builder().connect_timeout(Duration::from_secs(4)).timeout(Duration::from_secs(8)).build();
        let Ok(c) = sin_jar else { return };
        let mut req = c.post(self.url("/api/logout")).json(&json!({}));
        if let Some(ck) = cookie {
            req = req.header("Cookie", ck);
        }
        let _ = req.send().await; // sin conexión: igual se cierra la sesión local
    }

    /// ¿Hay sesión abierta en este servidor? (`/api/session`, no falla si el servidor no responde: devuelve el error)
    pub async fn sesion_abierta(&self) -> Result<bool, ApiError> {
        let v = self.valor(self.get("/api/session")).await?;
        Ok(v["auth"].as_bool().unwrap_or(false))
    }

    /// Permiso que solo sirve para leer avisos (se usa con la ventana cerrada, sin sesión).
    pub async fn permiso_avisos(&self) -> Result<String, ApiError> {
        let v = self.valor(self.post("/api/app/avisos/permiso", json!({}))).await?;
        v["permiso"].as_str().map(str::to_string).ok_or_else(|| ApiError::Inesperado("sin permiso".into()))
    }

    // ----- datos -----

    pub async fn metricas(&self) -> Result<Metricas, ApiError> {
        self.json(self.get("/api/metrics")).await
    }

    pub async fn internet(&self) -> Result<Option<RedInternet>, ApiError> {
        Ok(self.json::<RespInternet>(self.get("/api/red/internet")).await?.red)
    }

    pub async fn uso_antena(&self, id: &str) -> Result<UsoAntena, ApiError> {
        self.json(self.get("/api/red/uso").query(&[("antena", id)])).await
    }

    pub async fn servicios(&self) -> Result<Vec<ServicioEstado>, ApiError> {
        Ok(self.json::<ServiciosResp>(self.get("/api/servicios")).await?.servicios)
    }

    pub async fn procesos(&self, orden: &str, limite: u32) -> Result<Procesos, ApiError> {
        self.json(self.get("/api/procesos").query(&[("orden", orden), ("limite", &limite.to_string())])).await
    }

    pub async fn detalle_proceso(&self, nombre: &str) -> Result<DetalleGrupo, ApiError> {
        self.json(self.get("/api/procesos/detalle").query(&[("nombre", nombre)])).await
    }

    pub async fn descargas(&self) -> Result<Descargas, ApiError> {
        self.json(self.get("/api/app/descargas")).await
    }

    pub async fn version_app(&self) -> Result<VersionApp, ApiError> {
        self.json(self.get("/api/app/version")).await
    }

    /// Sesión nueva de Jellyfin (con el acceso guardado en el panel), o None si no hay uno o no se pudo.
    pub async fn sesion_jellyfin(&self) -> Option<Value> {
        self.valor(self.post("/api/jellyfin/sesion", json!({}))).await.ok()
    }

    // ----- torrents -----

    /// Agrega un enlace magnet (o la dirección de un .torrent) a qBittorrent. `destino`: "" (películas) o "series".
    pub async fn agregar_enlace(&self, url: &str, destino: &str) -> Result<String, ApiError> {
        let r = self.valor(self.post("/api/torrents/enlace", json!({ "url": url, "destino": destino }))).await?;
        resultado_torrent(&r)
    }

    /// Sube un archivo .torrent y lo agrega a qBittorrent.
    pub async fn agregar_archivo(&self, datos: Vec<u8>, nombre: &str, destino: &str) -> Result<String, ApiError> {
        let req = self
            .cliente
            .post(self.url("/api/torrents"))
            .query(&[("destino", destino)])
            .header("X-Nombre", percent_encoding::utf8_percent_encode(nombre, percent_encoding::NON_ALPHANUMERIC).to_string())
            .header("Content-Type", "application/x-bittorrent")
            .body(datos);
        resultado_torrent(&self.valor(req).await?)
    }

    /// Pausar o reanudar un torrent.
    pub async fn accion_torrent(&self, hash: &str, accion: &str) -> Result<(), ApiError> {
        let r = self.valor(self.post("/api/torrents/accion", json!({ "hash": hash, "accion": accion }))).await?;
        if r["ok"].as_bool().unwrap_or(false) {
            Ok(())
        } else {
            Err(ApiError::Servidor { codigo: 400, mensaje: r["mensaje"].as_str().unwrap_or("No se pudo.").to_string() })
        }
    }

    // ----- admin del servidor (IA) -----

    pub async fn admin_estado(&self) -> Result<AdminEstado, ApiError> {
        self.json(self.get("/api/admin/estado")).await
    }

    /// La IA puede tardar (consulta datos y piensa): espera hasta 90 s.
    pub async fn admin_preguntar(&self, texto: &str) -> Result<(), ApiError> {
        self.enviar(self.cliente_largo.post(self.url("/api/admin/chat")).json(&json!({ "texto": texto }))).await.map(|_| ())
    }

    pub async fn admin_revisar(&self) -> Result<(), ApiError> {
        self.enviar(self.cliente_largo.post(self.url("/api/admin/revisar")).json(&json!({}))).await.map(|_| ())
    }

    pub async fn admin_leidos(&self) -> Result<(), ApiError> {
        self.enviar(self.post("/api/admin/leidos", json!({}))).await.map(|_| ())
    }

    pub async fn admin_limpiar(&self) -> Result<(), ApiError> {
        self.enviar(self.cliente.delete(self.url("/api/admin/chat"))).await.map(|_| ())
    }

    /// El dueño confirma o cancela una acción propuesta por el admin (`que`: «confirmar» | «cancelar»).
    pub async fn admin_decidir(&self, id: &str, que: &str) -> Result<(), ApiError> {
        let seguro = percent_encoding::utf8_percent_encode(id, percent_encoding::NON_ALPHANUMERIC);
        self.enviar(self.cliente_largo.post(self.url(&format!("/api/admin/propuesta/{seguro}/{que}"))).json(&json!({}))).await.map(|_| ())
    }

    /// Descarga una ruta del servidor (con la sesión) a un archivo: para «Descargar» del explorador de archivos.
    pub async fn descargar_a(&self, ruta_o_url: &str, destino: &std::path::Path, progreso: impl Fn(u64, Option<u64>)) -> Result<(), ApiError> {
        use futures_util::StreamExt;
        use tokio::io::AsyncWriteExt;
        let url = if ruta_o_url.starts_with("http") { ruta_o_url.to_string() } else { self.url(ruta_o_url) };
        let largo = construir(&self.jar, 3600);
        let r = self.enviar(largo.get(url)).await?;
        let total = r.content_length();
        let tmp = destino.with_extension("part");
        let mut f = tokio::fs::File::create(&tmp).await.map_err(|e| ApiError::Inesperado(e.to_string()))?;
        let mut hecho = 0u64;
        let mut flujo = r.bytes_stream();
        while let Some(trozo) = flujo.next().await {
            let t = trozo?;
            f.write_all(&t).await.map_err(|e| ApiError::Inesperado(e.to_string()))?;
            hecho += t.len() as u64;
            progreso(hecho, total);
        }
        f.flush().await.map_err(|e| ApiError::Inesperado(e.to_string()))?;
        tokio::fs::rename(&tmp, destino).await.map_err(|e| ApiError::Inesperado(e.to_string()))
    }
}

/// «detail» de un error de FastAPI (puede venir como texto o, en errores de validación, como lista).
fn detalle_de(cuerpo: &str) -> Option<String> {
    let v: Value = serde_json::from_str(cuerpo).ok()?;
    match &v["detail"] {
        Value::String(s) if !s.trim().is_empty() => Some(s.clone()),
        _ => None,
    }
}

fn resultado_torrent(r: &Value) -> Result<String, ApiError> {
    if r["agregado"].as_bool().unwrap_or(false) {
        Ok(r["mensaje"].as_str().unwrap_or("Agregado a qBittorrent.").to_string())
    } else {
        Err(ApiError::Servidor { codigo: 400, mensaje: r["mensaje"].as_str().unwrap_or("qBittorrent no lo aceptó.").to_string() })
    }
}

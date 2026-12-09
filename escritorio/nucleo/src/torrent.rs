//! Torrents que llegan desde fuera de la app: un enlace magnet, un texto con un enlace o un archivo .torrent.

use regex::Regex;
use std::sync::OnceLock;

/// Un .torrent no debería pesar más que esto (el servidor también lo limita).
pub const MAX_TORRENT: usize = 5 * 1024 * 1024;

/// Un torrent pendiente de agregar a qBittorrent (queda esperando hasta que la persona elija película o serie).
#[derive(Debug, Clone, PartialEq, Eq, serde::Serialize)]
pub struct TorrentPedido {
    pub nombre: String,
    /// Enlace magnet o dirección de un .torrent.
    pub enlace: Option<String>,
    /// Contenido del archivo .torrent.
    #[serde(skip)]
    pub datos: Option<Vec<u8>>,
}

fn re_magnet() -> &'static Regex {
    static R: OnceLock<Regex> = OnceLock::new();
    R.get_or_init(|| Regex::new(r"(?i)magnet:\?\S+").unwrap())
}

fn re_torrent_url() -> &'static Regex {
    static R: OnceLock<Regex> = OnceLock::new();
    R.get_or_init(|| Regex::new(r"(?i)https?://\S+?\.torrent(\?\S*)?(\s|$)").unwrap())
}

/// Un enlace magnet o la dirección de un .torrent dentro de un texto (o None si no hay ninguno).
pub fn torrent_de_texto(texto: &str) -> Option<String> {
    let t = texto.trim();
    if let Some(m) = re_magnet().find(t) {
        return Some(m.as_str().to_string());
    }
    re_torrent_url().find(t).map(|m| m.as_str().trim_end().to_string())
}

/// Nombre legible de un enlace magnet (su «dn=»), o un texto genérico si no lo trae.
pub fn nombre_de_magnet(enlace: &str) -> String {
    let dn = enlace.split_once('?').map(|(_, q)| q).unwrap_or("").split('&').find_map(|p| p.strip_prefix("dn="));
    match dn {
        Some(v) if !v.is_empty() => {
            let limpio = v.replace('+', " ");
            let dec = percent_encoding::percent_decode_str(&limpio).decode_utf8_lossy().trim().to_string();
            if dec.is_empty() {
                "Enlace magnet".into()
            } else {
                dec
            }
        }
        _ => "Enlace magnet".into(),
    }
}

/// Convierte un texto (portapapeles, enlace que abrió la app) en un pedido, si es un magnet o un enlace a un .torrent.
pub fn pedido_de_texto(texto: &str) -> Option<TorrentPedido> {
    let enlace = torrent_de_texto(texto)?;
    let nombre = if enlace.to_lowercase().starts_with("magnet:") {
        nombre_de_magnet(&enlace)
    } else {
        enlace.rsplit('/').next().unwrap_or("").split('?').next().unwrap_or("").to_string()
    };
    Some(TorrentPedido { nombre, enlace: Some(enlace), datos: None })
}

/// Un archivo .torrent leído del disco. None si no lo parece (vacío, muy grande o no empieza con «d», como todo bencode).
pub fn pedido_de_archivo(nombre: &str, datos: Vec<u8>) -> Option<TorrentPedido> {
    if datos.is_empty() || datos.len() > MAX_TORRENT || datos[0] != b'd' {
        return None;
    }
    let base = nombre.rsplit(['/', '\\']).next().unwrap_or(nombre);
    let sin_ext = base.strip_suffix(".torrent").or_else(|| base.strip_suffix(".TORRENT")).unwrap_or(base);
    Some(TorrentPedido { nombre: sin_ext.to_string(), enlace: None, datos: Some(datos) })
}

/// Lo que llega por la línea de comandos o por «abrir con»: un magnet, o la ruta de un .torrent.
pub fn pedido_de_argumento(arg: &str) -> Option<TorrentPedido> {
    if arg.to_lowercase().starts_with("magnet:") {
        return pedido_de_texto(arg);
    }
    let ruta = arg.strip_prefix("file://").unwrap_or(arg);
    if !ruta.to_lowercase().ends_with(".torrent") {
        return None;
    }
    let datos = std::fs::read(ruta).ok()?;
    pedido_de_archivo(ruta, datos)
}

#[cfg(test)]
mod pruebas {
    use super::*;

    const M: &str = "magnet:?xt=urn:btih:ABCDEF0123456789ABCDEF0123456789ABCDEF01&dn=The+Stranger+%282022%29+%5B1080p%5D&tr=udp%3A%2F%2Ftracker";

    #[test]
    fn torrents_que_llegan_desde_otra_app() {
        assert_eq!(torrent_de_texto(&format!("Mira esto: {M}")).as_deref(), Some(M));
        assert_eq!(nombre_de_magnet(M), "The Stranger (2022) [1080p]");
        assert_eq!(nombre_de_magnet("magnet:?xt=urn:btih:abc"), "Enlace magnet");
        assert_eq!(
            torrent_de_texto("https://yts.mx/torrent/download/ABC.torrent").as_deref(),
            Some("https://yts.mx/torrent/download/ABC.torrent")
        );
        assert_eq!(torrent_de_texto("una película buenísima, mírala"), None);
    }

    #[test]
    fn pedido_desde_texto_y_archivo() {
        let p = pedido_de_texto(M).unwrap();
        assert_eq!(p.nombre, "The Stranger (2022) [1080p]");
        assert!(p.enlace.is_some() && p.datos.is_none());
        let u = pedido_de_texto("https://yts.mx/x/ABC.torrent?z=1").unwrap();
        assert_eq!(u.nombre, "ABC.torrent");

        assert!(pedido_de_archivo("x.torrent", b"d8:announce".to_vec()).is_some());
        assert_eq!(pedido_de_archivo("/tmp/Peli (2020).torrent", b"d4:infoe".to_vec()).unwrap().nombre, "Peli (2020)");
        assert!(pedido_de_archivo("x.torrent", b"<html>".to_vec()).is_none()); // no es bencode
        assert!(pedido_de_archivo("x.torrent", vec![]).is_none());
        assert!(pedido_de_archivo("x.torrent", vec![b'd'; MAX_TORRENT + 1]).is_none());
    }

    #[test]
    fn pedido_desde_argumento() {
        assert!(pedido_de_argumento(M).is_some());
        assert!(pedido_de_argumento("--algo").is_none());
        let d = tempfile::tempdir().unwrap();
        let ruta = d.path().join("Peli.torrent");
        std::fs::write(&ruta, b"d8:announce3:abce").unwrap();
        assert_eq!(pedido_de_argumento(ruta.to_str().unwrap()).unwrap().nombre, "Peli");
        assert!(pedido_de_argumento("/no/existe.torrent").is_none());
    }
}

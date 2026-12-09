//! Direcciones del servidor y decisión de qué se abre dentro de la app y qué en el navegador.

use url::Url;

/// Puerto del panel.
pub const PUERTO_PANEL: u16 = 8800;

/// Acepta «192.168.1.90», «skyserver.local:8800» o «http://…» y devuelve «http://host:puerto».
/// Solo «http» recibe el puerto 8800 por defecto; «https» (por ejemplo, Tailscale) usa el 443.
pub fn normalizar_base(entrada: &str) -> Option<String> {
    let mut s = entrada.trim().trim_end_matches('/').to_string();
    if s.is_empty() {
        return None;
    }
    if !s.contains("://") {
        s = format!("http://{s}");
    }
    let (esquema, resto) = s.split_once("://")?;
    let autoridad = resto.split(['/', '?', '#']).next().unwrap_or("");
    let con_puerto = autoridad.rsplit_once(':').is_some_and(|(_, p)| !p.is_empty() && p.bytes().all(|b| b.is_ascii_digit()));
    if !con_puerto && esquema.eq_ignore_ascii_case("http") {
        s = format!("{esquema}://{autoridad}:{PUERTO_PANEL}");
    }
    let url = Url::parse(&s).ok()?;
    if !matches!(url.scheme(), "http" | "https") {
        return None;
    }
    let host = url.host_str().filter(|h| !h.is_empty())?;
    let por_defecto = url.port().is_none();
    Some(if por_defecto {
        format!("{}://{}", url.scheme(), host)
    } else {
        format!("{}://{}:{}", url.scheme(), host, url.port_or_known_default()?)
    })
}

/// Origen «esquema://host:puerto» de una dirección (puerto por defecto según el esquema). None si no es http/https.
pub fn origen_de(url: &str) -> Option<String> {
    let u = Url::parse(url).ok()?;
    if !matches!(u.scheme(), "http" | "https") {
        return None;
    }
    let host = u.host_str().filter(|h| !h.is_empty())?.to_lowercase();
    Some(format!("{}://{}:{}", u.scheme(), host, u.port_or_known_default()?))
}

/// true si `url` es del mismo servidor que `base` (mismo esquema, host y puerto). Lo demás no usa el puente de la app.
pub fn mismo_origen(url: Option<&str>, base: &str) -> bool {
    match (url.and_then(origen_de), origen_de(base)) {
        (Some(a), Some(b)) => a == b,
        _ => false,
    }
}

/// true si la dirección se debe abrir en el navegador y no dentro de la app (otro sitio web, mismo protocolo web).
pub fn abrir_fuera(url: &str, base: &str) -> bool {
    origen_de(url).is_some() && !mismo_origen(Some(url), base)
}

/// Host (sin puerto) de una base normalizada.
pub fn host_de(base: &str) -> Option<String> {
    Url::parse(base).ok()?.host_str().map(str::to_string)
}

/// ¿Esta dirección es un servicio del propio servidor (mismo host, o un subdominio hermano si se entró por dominio propio)?
/// Los servicios se abren dentro de la app; lo demás va al navegador.
pub fn es_del_servidor(url: &str, host_servidor: &str) -> bool {
    let Some(destino) = Url::parse(url).ok().and_then(|u| u.host_str().map(str::to_lowercase)) else {
        return false;
    };
    let servidor = host_servidor.to_lowercase();
    if destino == servidor {
        return true;
    }
    // Por dominio propio: «panel.casa.app» y «jellyfin.casa.app» son del mismo servidor.
    let es_dominio = servidor.chars().any(char::is_alphabetic) && servidor.matches('.').count() >= 2;
    es_dominio && servidor.split_once('.').is_some_and(|(_, resto)| destino.ends_with(&format!(".{resto}")))
}

/// IP del servidor para el chip del inicio: la primera y, si tiene más, cuántas más.
pub fn texto_ips(ips: &[String]) -> String {
    match ips {
        [] => "sin red".into(),
        [una] => una.clone(),
        [primera, resto @ ..] => format!("{primera} +{}", resto.len()),
    }
}

#[cfg(test)]
mod pruebas {
    use super::*;

    #[test]
    fn normaliza_direcciones() {
        assert_eq!(normalizar_base("192.168.1.90").as_deref(), Some("http://192.168.1.90:8800"));
        assert_eq!(normalizar_base(" skyserver.local ").as_deref(), Some("http://skyserver.local:8800"));
        assert_eq!(normalizar_base("http://10.0.0.5:9000/").as_deref(), Some("http://10.0.0.5:9000"));
        assert_eq!(normalizar_base("https://panel.casa.app").as_deref(), Some("https://panel.casa.app"));
        assert_eq!(normalizar_base("https://sky.ts.net:8443/x").as_deref(), Some("https://sky.ts.net:8443"));
        assert_eq!(normalizar_base("http://host:80").as_deref(), Some("http://host"));
        assert_eq!(normalizar_base("   "), None);
        assert_eq!(normalizar_base("ftp://x"), None);
    }

    #[test]
    fn origenes() {
        assert_eq!(origen_de("http://192.168.1.90:8800/?app=1#x").as_deref(), Some("http://192.168.1.90:8800"));
        assert_eq!(origen_de("https://PANEL.casa.app/api").as_deref(), Some("https://panel.casa.app:443"));
        assert_eq!(origen_de("http://skyserver.local/").as_deref(), Some("http://skyserver.local:80"));
        assert_eq!(origen_de("javascript:alert(1)"), None);
        assert_eq!(origen_de("file:///tmp/x"), None);
        assert_eq!(origen_de("intent://x#Intent;end"), None);
        assert_eq!(origen_de("no es una url"), None);
    }

    #[test]
    fn solo_el_propio_panel_usa_el_puente() {
        let panel = "http://192.168.1.90:8800";
        assert!(mismo_origen(Some("http://192.168.1.90:8800/?app=1"), panel));
        assert!(!mismo_origen(Some("http://192.168.1.90:8096/web/"), panel)); // otro puerto (Jellyfin)
        assert!(!mismo_origen(Some("https://192.168.1.90:8800/"), panel)); // otro esquema
        assert!(!mismo_origen(Some("http://192.168.1.90.evil.com:8800/"), panel));
        assert!(!mismo_origen(None, panel));
    }

    #[test]
    fn lo_externo_se_abre_fuera_y_lo_raro_no_se_abre() {
        let panel = "http://192.168.1.90:8800";
        assert!(abrir_fuera("https://www.imdb.com/title/tt1", panel));
        assert!(!abrir_fuera("http://192.168.1.90:8800/static/x", panel));
        assert!(!abrir_fuera("javascript:alert(1)", panel));
    }

    #[test]
    fn servicios_del_servidor() {
        assert!(es_del_servidor("http://192.168.1.90:8096/web", "192.168.1.90"));
        assert!(!es_del_servidor("https://www.imdb.com/", "192.168.1.90"));
        // Entrando por dominio propio, los subdominios hermanos también son del servidor.
        assert!(es_del_servidor("https://jellyfin.casa.app/", "panel.casa.app"));
        assert!(!es_del_servidor("https://jellyfin.otra.app/", "panel.casa.app"));
        // Un nombre de dos partes («skyserver.local») no cuenta como dominio propio.
        assert!(!es_del_servidor("http://otra.local/", "skyserver.local"));
    }

    #[test]
    fn ips_del_chip() {
        assert_eq!(texto_ips(&[]), "sin red");
        assert_eq!(texto_ips(&["192.168.1.90".into()]), "192.168.1.90");
        assert_eq!(texto_ips(&["192.168.1.90".into(), "10.0.0.5".into(), "192.168.77.1".into()]), "192.168.1.90 +2");
    }
}

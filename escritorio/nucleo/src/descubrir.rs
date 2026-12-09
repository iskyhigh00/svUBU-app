//! Buscar el servidor en la red (cambia de IP y de red con frecuencia): igual que la app Android, primero las direcciones
//! conocidas y después cada red local donde está este equipo.

use crate::direccion::{normalizar_base, PUERTO_PANEL};
use std::sync::Arc;
use std::time::Duration;
use tokio::sync::Semaphore;

/// Cómo está conectado este equipo ahora: sirve para saber dónde buscar y para mostrarlo en el acceso.
#[derive(Debug, Clone, PartialEq, Eq, serde::Serialize)]
pub struct Entorno {
    /// «Wi-Fi», «Compartiendo internet», «Sin conexión»… (puede ir con « + VPN»).
    pub etiqueta: String,
    /// Redes locales donde buscar (primeros tres números de la IP: «192.168.1»), sin VPN.
    pub redes: Vec<String>,
    pub hay_vpn: bool,
}

#[derive(Debug, Clone)]
pub struct Interfaz {
    pub nombre: String,
    pub ip: String,
}

pub fn es_vpn(n: &str) -> bool {
    let n = n.to_lowercase();
    // macOS: utunN (VPN, Tailscale…); Linux/Windows: tun, tailscale, wg, ppp.
    n.starts_with("utun") || n.starts_with("tun") || n.starts_with("tailscale") || n.starts_with("wg") || n.starts_with("ppp")
}

/// Puentes y redes virtuales (Docker, máquinas virtuales): no son la red donde está el servidor.
pub fn es_virtual(n: &str) -> bool {
    let n = n.to_lowercase();
    ["bridge", "vmnet", "vboxnet", "docker", "veth", "br-", "vethernet", "awdl", "llw", "lo", "gif", "stf", "anpi"].iter().any(|p| n.starts_with(p))
}

/// Comparte internet (el equipo hace de punto de acceso: macOS usa «bridge100» para eso).
pub fn es_comparte(n: &str) -> bool {
    n.to_lowercase().starts_with("bridge10")
}

pub fn interfaces() -> Vec<Interfaz> {
    if_addrs::get_if_addrs()
        .unwrap_or_default()
        .into_iter()
        .filter(|i| !i.is_loopback())
        .filter_map(|i| match i.ip() {
            std::net::IpAddr::V4(v4) if !v4.is_link_local() => Some(Interfaz { nombre: i.name.clone(), ip: v4.to_string() }),
            _ => None,
        })
        .collect()
}

pub fn leer_entorno_de(ifs: &[Interfaz]) -> Entorno {
    let vpn = ifs.iter().any(|i| es_vpn(&i.nombre));
    let comparte = ifs.iter().any(|i| es_comparte(&i.nombre));
    let reales: Vec<&Interfaz> = ifs.iter().filter(|i| !es_vpn(&i.nombre) && !es_virtual(&i.nombre) || es_comparte(&i.nombre)).collect();
    let base = match (reales.is_empty(), comparte) {
        (true, _) => "Sin conexión",
        (false, true) if reales.iter().any(|i| !es_comparte(&i.nombre)) => "Red local + compartiendo internet",
        (false, true) => "Compartiendo internet",
        _ => "Red local",
    };
    let mut redes: Vec<String> = reales.iter().filter_map(|i| i.ip.rsplit_once('.').map(|(p, _)| p.to_string())).collect();
    redes.sort();
    redes.dedup();
    Entorno { etiqueta: format!("{base}{}", if vpn { " + VPN" } else { "" }), redes, hay_vpn: vpn }
}

pub fn leer_entorno() -> Entorno {
    leer_entorno_de(&interfaces())
}

/// Huella del estado de la red: cambia al conectarse a otra red.
pub fn firma() -> String {
    let e = leer_entorno();
    format!("{}|{}", e.etiqueta, e.redes.join(","))
}

/// Direcciones donde probar primero: las usadas antes, el punto de acceso de respaldo del servidor (10.42.0.1), las posibles
/// direcciones del servidor en la «red de la casa», «skyserver.local» y, con VPN, «skyserver».
pub fn candidatas_fijas(recordadas: &[String], hay_vpn: bool) -> Vec<String> {
    let mut v: Vec<String> = recordadas.to_vec();
    v.push("10.42.0.1".into());
    v.extend(["192.168.77.1", "10.77.0.1", "172.30.77.1"].map(String::from));
    v.push("skyserver.local".into());
    if hay_vpn {
        v.push("skyserver".into());
    }
    let mut vistas = std::collections::HashSet::new();
    v.retain(|d| vistas.insert(d.clone()));
    v
}

fn cliente_sondeo() -> reqwest::Client {
    reqwest::Client::builder()
        .connect_timeout(Duration::from_millis(600))
        .timeout(Duration::from_millis(900))
        .redirect(reqwest::redirect::Policy::none())
        .build()
        .expect("cliente de sondeo")
}

/// ¿Responde un panel svUBU en `base`? (`/api/session` contesta algo con «auth», sin pedir sesión).
pub async fn responde(c: &reqwest::Client, base: &str) -> bool {
    match c.get(format!("{base}/api/session")).send().await {
        Ok(r) if r.status().is_success() => r.text().await.map(|t| t.contains("\"auth\"")).unwrap_or(false),
        _ => false,
    }
}

/// Servidores del panel que responden ahora, en este orden: las direcciones usadas antes, las fijas del servidor y después
/// cada red local donde está este equipo (254 direcciones por red, 64 a la vez).
pub async fn buscar(recordadas: Vec<String>) -> Vec<String> {
    buscar_en(recordadas, leer_entorno(), PUERTO_PANEL).await
}

pub async fn buscar_en(recordadas: Vec<String>, e: Entorno, puerto: u16) -> Vec<String> {
    let c = cliente_sondeo();
    let mut hallados: Vec<String> = Vec::new();
    let fijas = candidatas_fijas(&recordadas, e.hay_vpn);
    let pruebas = fijas.iter().map(|d| {
        let c = c.clone();
        let d = d.clone();
        async move {
            let b = normalizar_base(&d)?;
            responde(&c, &b).await.then_some(d)
        }
    });
    for d in futures_util::future::join_all(pruebas).await.into_iter().flatten() {
        hallados.push(d);
    }
    let permiso = Arc::new(Semaphore::new(64));
    let mut tareas = Vec::new();
    for prefijo in &e.redes {
        for i in 1..=254u32 {
            let host = format!("{prefijo}.{i}");
            if hallados.contains(&host) {
                continue;
            }
            let (c, permiso) = (c.clone(), permiso.clone());
            tareas.push(tokio::spawn(async move {
                let _p = permiso.acquire().await.ok()?;
                responde(&c, &format!("http://{host}:{puerto}")).await.then_some(host)
            }));
        }
    }
    for t in tareas {
        if let Ok(Some(h)) = t.await {
            if !hallados.contains(&h) {
                hallados.push(h);
            }
        }
    }
    hallados
}

#[cfg(test)]
mod pruebas {
    use super::*;

    fn i(n: &str, ip: &str) -> Interfaz {
        Interfaz { nombre: n.into(), ip: ip.into() }
    }

    #[test]
    fn tipos_de_interfaz() {
        assert!(es_vpn("utun3") && es_vpn("tailscale0") && es_vpn("wg0") && es_vpn("tun0"));
        assert!(!es_vpn("en0"));
        assert!(es_virtual("bridge0") && es_virtual("vmnet8") && es_virtual("docker0"));
        assert!(!es_virtual("en0") && !es_virtual("Ethernet"));
        assert!(es_comparte("bridge100"));
    }

    #[test]
    fn entorno_wifi_vpn_y_sin_red() {
        let e = leer_entorno_de(&[i("en0", "192.168.1.20"), i("utun4", "100.64.0.2")]);
        assert_eq!(e.etiqueta, "Red local + VPN");
        assert_eq!(e.redes, vec!["192.168.1"]);
        assert!(e.hay_vpn);
        let s = leer_entorno_de(&[]);
        assert_eq!(s.etiqueta, "Sin conexión");
        assert!(s.redes.is_empty());
        let c = leer_entorno_de(&[i("en0", "192.168.1.20"), i("bridge100", "192.168.2.1")]);
        assert_eq!(c.etiqueta, "Red local + compartiendo internet");
        assert_eq!(c.redes, vec!["192.168.1", "192.168.2"]);
    }

    #[test]
    fn primero_las_recordadas_luego_las_del_servidor_y_sin_repetir() {
        let c = candidatas_fijas(&["192.168.1.90".into(), "10.42.0.1".into()], false);
        assert_eq!(c[0], "192.168.1.90");
        let unicas: std::collections::HashSet<_> = c.iter().collect();
        assert_eq!(unicas.len(), c.len());
        for esperada in ["192.168.77.1", "10.77.0.1", "skyserver.local"] {
            assert!(c.iter().any(|x| x == esperada));
        }
        assert!(!c.iter().any(|x| x == "skyserver"));
        assert!(candidatas_fijas(&[], true).iter().any(|x| x == "skyserver"));
    }
}

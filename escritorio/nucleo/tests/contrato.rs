//! Los JSON de contrato son los de la app Android (`android/app/src/test/resources/contrato`): salen de un servidor real.
//! Si el servidor cambia una respuesta, estas pruebas fallan igual que las de Android.

use svubu_nucleo::modelos::*;

fn leer(nombre: &str) -> String {
    let ruta = format!("{}/../../android/app/src/test/resources/contrato/{nombre}.json", env!("CARGO_MANIFEST_DIR"));
    std::fs::read_to_string(&ruta).unwrap_or_else(|e| panic!("no se pudo leer {ruta}: {e}"))
}

#[test]
fn metricas() {
    let m: Metricas = serde_json::from_str(&leer("metricas")).unwrap();
    assert_eq!(m.hostname, "vm");
    assert_eq!(m.ips, vec!["192.0.2.2"]);
    assert_eq!(m.temp, None); // «temp»: null
    assert_eq!(m.cpu.as_ref().unwrap().cores, 4);
    assert_eq!(m.ram.as_ref().unwrap().total, 16_868_675_584);
    assert_eq!(m.uptime, Some(2316));
    assert_eq!(m.disk.as_ref().unwrap().path, "/");
    assert!(m.movies.is_none());
    assert!(m.discos.len() >= 2);
    assert_eq!(m.discos[0].rol, "Disco del sistema");
    assert_eq!(m.discos[0].espacio.as_ref().unwrap().total, 270_553_174_016);
}

#[test]
fn procesos() {
    let p: Procesos = serde_json::from_str(&leer("procesos")).unwrap();
    assert_eq!((p.total, p.grupos), (10, 1));
    assert_eq!(p.items[0].nombre, "Sistema");
    assert_eq!(p.items[0].ram, 571_916_288);
    assert!((p.items[0].ram_pct - 3.4).abs() < 1e-9);
}

#[test]
fn servicios() {
    let s: ServiciosResp = serde_json::from_str(&leer("servicios")).unwrap();
    assert!(s.servicios.len() >= 4);
    let jf = s.servicios.iter().find(|x| x.id == "jellyfin").unwrap();
    assert_eq!((jf.puerto, jf.web, jf.tab.as_str()), (8096, true, "jellyfin"));
    let kodi = s.servicios.iter().find(|x| x.id == "kodi").unwrap();
    assert!(!kodi.web && kodi.puerto == 0); // sin puerto: se controla desde su pestaña
}

#[test]
fn descargas() {
    let d: Descargas = serde_json::from_str(&leer("descargas")).unwrap();
    assert!(d.torrents.is_empty() && d.en_proceso.is_empty());
    assert!(d.error.contains("qBittorrent"));
}

#[test]
fn detalle_de_servicio() {
    let d: DetalleGrupo = serde_json::from_str(&leer("detalle")).unwrap();
    assert_eq!(d.nombre, "Panel svUBU");
    assert_eq!(d.activo, vec!["Sin conversiones en curso."]);
    assert_eq!(d.puede.len(), 3);
}

#[test]
fn version() {
    let v: VersionApp = serde_json::from_str(&leer("version")).unwrap();
    assert!(v.version > 0 && v.url.starts_with("https://"));
}

#[test]
fn campos_nuevos_y_nulos_no_rompen() {
    // Un panel más nuevo agrega campos; uno con datos a medias manda null: la app sigue funcionando.
    let m: Metricas = serde_json::from_str(r#"{"hostname": null, "ips": null, "campo_nuevo": {"a": 1}, "discos": [{"nombre": "sda", "activo": null}]}"#).unwrap();
    assert_eq!(m.hostname, "");
    assert!(m.ips.is_empty());
    assert_eq!(m.discos[0].activo, None);
    let s: ServicioEstado = serde_json::from_str(r#"{"id": "x", "nombre": "X"}"#).unwrap();
    assert!(s.web && !s.activo); // «web» sin dato cuenta como verdadero, igual que en Android
    let a: AdminEstado = serde_json::from_str("{}").unwrap();
    assert!(a.activo && a.mensajes.is_empty());
}

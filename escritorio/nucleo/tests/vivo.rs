//! Prueba contra un servidor real. No corre sola: hace falta un panel arriba.
//!
//!     SVUBU_URL=http://127.0.0.1:8800 SVUBU_CLAVE=… cargo test -p svubu-nucleo --test vivo -- --ignored --nocapture
//!
//! Comprueba que el cliente de escritorio entiende de verdad lo que responde el panel (rutas, cookie de sesión, formas del JSON).

use svubu_nucleo::{descubrir, direccion, Api};

fn datos() -> (String, String) {
    (std::env::var("SVUBU_URL").expect("falta SVUBU_URL"), std::env::var("SVUBU_CLAVE").expect("falta SVUBU_CLAVE"))
}

#[tokio::test]
#[ignore]
async fn recorrido_completo_contra_el_panel_real() {
    let (url, clave) = datos();
    let base = direccion::normalizar_base(&url).unwrap();
    let api = Api::nueva(&base);

    // Sin sesión: el panel dice que no hay sesión y las rutas protegidas devuelven 401.
    assert!(!api.sesion_abierta().await.unwrap());
    assert!(api.metricas().await.unwrap_err().es_sesion_caducada());

    // Contraseña mala: mensaje del servidor; buena: queda la cookie.
    let e = api.login("no-es-la-clave").await.unwrap_err();
    assert_eq!(e.codigo(), Some(401), "{e}");
    api.login(&clave).await.unwrap();
    let cookie = api.cookie_sesion().expect("el servidor debió dar cookie de sesión");
    assert!(cookie.starts_with("svubu_session="));
    assert!(api.sesion_abierta().await.unwrap());

    // Lo que usa el Inicio.
    let m = api.metricas().await.unwrap();
    println!("hostname={} ips={:?} cpu={:?} ram={:?}", m.hostname, m.ips, m.cpu, m.ram);
    assert!(!m.hostname.is_empty());
    assert!(m.ram.as_ref().is_some_and(|r| r.total > 0));
    let s = api.servicios().await.unwrap();
    println!("servicios: {:?}", s.iter().map(|x| (&x.nombre, x.activo)).collect::<Vec<_>>());
    assert!(!s.is_empty());
    let p = api.procesos("cpu", 5).await.unwrap();
    assert!(p.total > 0 && !p.items.is_empty());
    api.detalle_proceso(&p.items[0].nombre).await.unwrap();
    api.descargas().await.unwrap(); // sin qBittorrent responde con «error», pero responde
    let _ = api.internet().await.unwrap();
    println!("admin: {:?}", api.admin_estado().await.map(|a| (a.activo, a.ia)));
    let v = api.version_app().await.unwrap();
    println!("versión de la app publicada: {v:?}");

    // Permiso de avisos y consulta sin sesión (como con la ventana cerrada).
    let permiso = api.permiso_avisos().await.unwrap();
    let est = svubu_nucleo::avisos::EstadoAvisos { base: base.clone(), permiso: permiso.clone(), ultimo: -1 };
    match svubu_nucleo::avisos::revisar(&est, false).await {
        svubu_nucleo::avisos::Vuelta::Avisos { ultimo, .. } => println!("avisos: último={ultimo}"),
        otro => panic!("{otro:?}"),
    }
    svubu_nucleo::avisos::revocar(&est).await;
    assert_eq!(svubu_nucleo::avisos::revisar(&est, false).await, svubu_nucleo::avisos::Vuelta::PermisoAnulado);

    // Búsqueda del servidor en las direcciones conocidas.
    let host = direccion::host_de(&base).unwrap();
    let e = descubrir::Entorno { etiqueta: "prueba".into(), redes: vec![], hay_vpn: false };
    let puerto = url::Url::parse(&base).unwrap().port().unwrap_or(8800);
    let hallados = descubrir::buscar_en(vec![host.clone()], e, puerto).await;
    println!("hallados: {hallados:?}");

    // Cerrar sesión: la cookie anterior deja de valer.
    api.logout(Some(cookie.clone())).await;
    let otra = Api::nueva(&base);
    let c = reqwest::Client::new();
    let r = c.get(format!("{base}/api/metrics")).header("Cookie", cookie).send().await.unwrap();
    assert_eq!(r.status().as_u16(), 401, "la sesión debía quedar anulada");
    drop(otra);
}

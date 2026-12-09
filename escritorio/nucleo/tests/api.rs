//! El cliente contra un servidor simulado: rutas, cuerpos, cookie de sesión y mensajes de error.

use serde_json::json;
use svubu_nucleo::{Api, ApiError};
use wiremock::matchers::{body_json, header, method, path, query_param};
use wiremock::{Mock, MockServer, ResponseTemplate};

async fn servidor() -> (MockServer, Api) {
    let s = MockServer::start().await;
    let api = Api::nueva(&s.uri());
    (s, api)
}

#[tokio::test]
async fn login_guarda_la_cookie_y_las_siguientes_peticiones_la_llevan() {
    let (s, api) = servidor().await;
    Mock::given(method("POST")).and(path("/api/login")).and(body_json(json!({"password": "clave"})))
        .respond_with(ResponseTemplate::new(200).set_body_json(json!({"ok": true})).insert_header("set-cookie", "svubu_session=abc123; HttpOnly; Path=/; SameSite=strict"))
        .mount(&s).await;
    Mock::given(method("GET")).and(path("/api/metrics")).and(header("cookie", "svubu_session=abc123"))
        .respond_with(ResponseTemplate::new(200).set_body_json(json!({"hostname": "sky", "ips": ["10.0.0.2"]})))
        .mount(&s).await;

    assert_eq!(api.cookie_sesion(), None);
    api.login("clave").await.unwrap();
    assert_eq!(api.cookie_sesion().as_deref(), Some("svubu_session=abc123"));
    let m = api.metricas().await.unwrap();
    assert_eq!(m.hostname, "sky");
}

#[tokio::test]
async fn contrasena_incorrecta_trae_el_mensaje_del_servidor() {
    let (s, api) = servidor().await;
    Mock::given(method("POST")).and(path("/api/login"))
        .respond_with(ResponseTemplate::new(401).set_body_json(json!({"detail": "Contraseña incorrecta."})))
        .mount(&s).await;
    let e = api.login("mala").await.unwrap_err();
    assert_eq!(e, ApiError::Servidor { codigo: 401, mensaje: "Contraseña incorrecta.".into() });
    assert!(e.es_sesion_caducada());
    assert_eq!(e.to_string(), "Contraseña incorrecta.");
}

#[tokio::test]
async fn error_sin_detalle_usa_un_mensaje_generico_y_sin_servidor_avisa() {
    let (s, api) = servidor().await;
    Mock::given(method("GET")).and(path("/api/servicios")).respond_with(ResponseTemplate::new(502).set_body_string("<html>")).mount(&s).await;
    assert_eq!(api.servicios().await.unwrap_err().to_string(), "Error 502 del servidor.");
    let caido = Api::nueva("http://127.0.0.1:1"); // nadie escucha ahí
    let e = caido.metricas().await.unwrap_err();
    assert_eq!(e, ApiError::SinConexion);
    assert_eq!(e.to_string(), "Sin conexión con el servidor");
}

#[tokio::test]
async fn pedidos_de_datos_llevan_sus_parametros() {
    let (s, api) = servidor().await;
    Mock::given(method("GET")).and(path("/api/procesos")).and(query_param("orden", "ram")).and(query_param("limite", "15"))
        .respond_with(ResponseTemplate::new(200).set_body_json(json!({"total": 3, "grupos": 1, "items": []}))).mount(&s).await;
    Mock::given(method("GET")).and(path("/api/procesos/detalle")).and(query_param("nombre", "Panel svUBU"))
        .respond_with(ResponseTemplate::new(200).set_body_json(json!({"nombre": "Panel svUBU"}))).mount(&s).await;
    Mock::given(method("GET")).and(path("/api/red/uso")).and(query_param("antena", "wlp3"))
        .respond_with(ResponseTemplate::new(200).set_body_json(json!({"antena": "wlp3", "procesos": [{"proceso": "qbittorrent", "baja": 5}]}))).mount(&s).await;
    Mock::given(method("GET")).and(path("/api/red/internet"))
        .respond_with(ResponseTemplate::new(200).set_body_json(json!({"red": {"baja": 100, "sube": 5, "interfaces": []}}))).mount(&s).await;
    assert_eq!(api.procesos("ram", 15).await.unwrap().total, 3);
    assert_eq!(api.detalle_proceso("Panel svUBU").await.unwrap().nombre, "Panel svUBU");
    assert_eq!(api.uso_antena("wlp3").await.unwrap().procesos[0].proceso, "qbittorrent");
    assert_eq!(api.internet().await.unwrap().unwrap().baja, 100);
}

#[tokio::test]
async fn torrents_enlace_archivo_y_accion() {
    let (s, api) = servidor().await;
    Mock::given(method("POST")).and(path("/api/torrents/enlace")).and(body_json(json!({"url": "magnet:?xt=1", "destino": "series"})))
        .respond_with(ResponseTemplate::new(200).set_body_json(json!({"agregado": true, "mensaje": "Agregado como serie."}))).mount(&s).await;
    Mock::given(method("POST")).and(path("/api/torrents")).and(query_param("destino", "")).and(header("x-nombre", "Peli%20%282020%29"))
        .and(header("content-type", "application/x-bittorrent"))
        .respond_with(ResponseTemplate::new(200).set_body_json(json!({"agregado": false, "mensaje": "Ya estaba en la lista."}))).mount(&s).await;
    Mock::given(method("POST")).and(path("/api/torrents/accion")).and(body_json(json!({"hash": "h1", "accion": "pausar"})))
        .respond_with(ResponseTemplate::new(200).set_body_json(json!({"ok": true}))).mount(&s).await;

    assert_eq!(api.agregar_enlace("magnet:?xt=1", "series").await.unwrap(), "Agregado como serie.");
    let e = api.agregar_archivo(b"d4:infoe".to_vec(), "Peli (2020)", "").await.unwrap_err();
    assert_eq!(e.to_string(), "Ya estaba en la lista.");
    api.accion_torrent("h1", "pausar").await.unwrap();
}

#[tokio::test]
async fn admin_preguntar_decidir_y_limpiar() {
    let (s, api) = servidor().await;
    Mock::given(method("POST")).and(path("/api/admin/chat")).and(body_json(json!({"texto": "¿cómo estás?"})))
        .respond_with(ResponseTemplate::new(200).set_body_json(json!({"ok": true}))).mount(&s).await;
    Mock::given(method("POST")).and(path("/api/admin/propuesta/p%201/confirmar"))
        .respond_with(ResponseTemplate::new(200).set_body_json(json!({"ok": true}))).mount(&s).await;
    Mock::given(method("DELETE")).and(path("/api/admin/chat")).respond_with(ResponseTemplate::new(200).set_body_json(json!({"ok": true}))).mount(&s).await;
    Mock::given(method("GET")).and(path("/api/admin/estado"))
        .respond_with(ResponseTemplate::new(200).set_body_json(json!({"activo": true, "ia": true, "no_leidos": 2, "mensajes": [
            {"rol": "admin", "texto": "Todo bien", "propuesta": {"id": "p 1", "texto": "Reiniciar", "peligro": true}}]}))).mount(&s).await;
    api.admin_preguntar("¿cómo estás?").await.unwrap();
    api.admin_decidir("p 1", "confirmar").await.unwrap();
    api.admin_limpiar().await.unwrap();
    let e = api.admin_estado().await.unwrap();
    assert_eq!(e.no_leidos, 2);
    assert!(e.mensajes[0].propuesta.as_ref().unwrap().peligro);
}

#[tokio::test]
async fn sesion_y_permiso_de_avisos() {
    let (s, api) = servidor().await;
    Mock::given(method("GET")).and(path("/api/session")).respond_with(ResponseTemplate::new(200).set_body_json(json!({"auth": false}))).mount(&s).await;
    Mock::given(method("POST")).and(path("/api/app/avisos/permiso")).respond_with(ResponseTemplate::new(200).set_body_json(json!({"permiso": "tok"}))).mount(&s).await;
    Mock::given(method("POST")).and(path("/api/jellyfin/sesion")).respond_with(ResponseTemplate::new(404).set_body_json(json!({"detail": "No hay acceso guardado"}))).mount(&s).await;
    assert!(!api.sesion_abierta().await.unwrap());
    assert_eq!(api.permiso_avisos().await.unwrap(), "tok");
    assert!(api.sesion_jellyfin().await.is_none());
}

#[tokio::test]
async fn avisos_con_permiso_y_sin_sesion() {
    use svubu_nucleo::avisos::{revisar, revocar, EstadoAvisos, Vuelta};
    let s = MockServer::start().await;
    Mock::given(method("GET")).and(path("/api/app/avisos")).and(header("x-permiso-avisos", "tok")).and(query_param("desde", "5"))
        .respond_with(ResponseTemplate::new(200).set_body_json(json!({"ultimo": 7, "app": 120, "avisos": [{"id": 7, "titulo": "Peli lista", "detalle": ""}]})))
        .mount(&s).await;
    Mock::given(method("GET")).and(path("/api/app/avisos")).and(header("x-permiso-avisos", "vencido"))
        .respond_with(ResponseTemplate::new(401).set_body_json(json!({"detail": "Permiso de avisos no válido."}))).mount(&s).await;
    Mock::given(method("POST")).and(path("/api/app/avisos/revocar")).and(header("x-permiso-avisos", "tok"))
        .respond_with(ResponseTemplate::new(200).set_body_json(json!({"ok": true}))).expect(1).mount(&s).await;

    let bueno = EstadoAvisos { base: s.uri(), permiso: "tok".into(), ultimo: 5 };
    assert_eq!(revisar(&bueno, false).await, Vuelta::Avisos { nuevos: vec![("Peli lista".into(), "Peli lista".into())], ultimo: 7 });
    assert_eq!(revisar(&EstadoAvisos { permiso: "vencido".into(), ..bueno.clone() }, false).await, Vuelta::PermisoAnulado);
    assert_eq!(revisar(&EstadoAvisos::default(), false).await, Vuelta::Nada);
    revocar(&bueno).await;
}

#[tokio::test]
async fn buscar_encuentra_el_panel_en_las_direcciones_conocidas() {
    use svubu_nucleo::descubrir::{buscar_en, Entorno};
    let s = MockServer::start().await;
    Mock::given(method("GET")).and(path("/api/session")).respond_with(ResponseTemplate::new(200).set_body_json(json!({"auth": false}))).mount(&s).await;
    let otro = MockServer::start().await; // algo que responde pero no es el panel
    Mock::given(method("GET")).and(path("/api/session")).respond_with(ResponseTemplate::new(200).set_body_string("hola")).mount(&otro).await;
    let e = Entorno { etiqueta: "Red local".into(), redes: vec![], hay_vpn: false };
    let hallados = buscar_en(vec![s.uri().trim_start_matches("http://").to_string(), otro.uri().trim_start_matches("http://").to_string()], e, 8800).await;
    assert_eq!(hallados, vec![s.uri().trim_start_matches("http://").to_string()]);
}

#[tokio::test]
async fn descargar_guarda_el_archivo_con_progreso() {
    let (s, api) = servidor().await;
    Mock::given(method("GET")).and(path("/api/archivos/descargar")).and(query_param("ruta", "x.mkv"))
        .respond_with(ResponseTemplate::new(200).set_body_bytes(vec![7u8; 100_000])).mount(&s).await;
    let d = tempfile::tempdir().unwrap();
    let destino = d.path().join("x.mkv");
    let ultimo = std::sync::atomic::AtomicU64::new(0);
    api.descargar_a("/api/archivos/descargar?ruta=x.mkv", &destino, |h, _| ultimo.store(h, std::sync::atomic::Ordering::Relaxed)).await.unwrap();
    assert_eq!(std::fs::metadata(&destino).unwrap().len(), 100_000);
    assert_eq!(ultimo.load(std::sync::atomic::Ordering::Relaxed), 100_000);
    assert!(!d.path().join("x.part").exists());
}

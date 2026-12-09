//! Avisos del servidor (película lista, antena caída…) para mostrarlos como notificaciones del sistema.
//!
//! Con la ventana cerrada no hay sesión abierta: se usa un permiso que el servidor entrega al iniciar sesión y que
//! SOLO sirve para leer avisos (no abre el panel). Si ese permiso deja de valer, el sondeo se apaga solo.

use crate::modelos::RespAvisos;
use serde::{Deserialize, Serialize};

/// Lo que se recuerda entre una consulta y la siguiente.
#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
pub struct EstadoAvisos {
    pub base: String,
    pub permiso: String,
    /// Último aviso visto (-1: aún no se ha mirado nunca; la primera vuelta solo avanza, no notifica lo anterior).
    pub ultimo: i64,
}

/// Una notificación para mostrar: (título, texto).
pub type Notificacion = (String, String);

/// Avisos de la respuesta del servidor, de los más viejos a los más nuevos: (título, texto).
pub fn avisos_de(r: &RespAvisos) -> Vec<Notificacion> {
    r.avisos
        .iter()
        .rev()
        .map(|a| (a.titulo.clone(), if a.detalle.trim().is_empty() { a.titulo.clone() } else { a.detalle.clone() }))
        .collect()
}

/// Resultado de una vuelta de consulta.
#[derive(Debug, Clone, PartialEq)]
pub enum Vuelta {
    /// Nada que hacer (sin permiso, sin conexión o error del servidor): se vuelve a intentar luego.
    Nada,
    /// El permiso ya no vale (se cerró la sesión en otro lado, cambió la contraseña…): hay que dejar de preguntar.
    PermisoAnulado,
    /// Avisos a mostrar (puede estar vacío) y el nuevo «último visto».
    Avisos { nuevos: Vec<Notificacion>, ultimo: i64 },
}

/// Decide qué hacer con una respuesta. `a_la_vista`: la ventana está abierta y enfocada; entonces el panel ya avisa por su cuenta
/// y aquí solo se avanza hasta el último aviso, sin notificar dos veces.
pub fn procesar(estado: &EstadoAvisos, r: &RespAvisos, a_la_vista: bool) -> Vuelta {
    let ultimo = r.ultimo.max(estado.ultimo.max(0));
    if a_la_vista || estado.ultimo < 0 {
        return Vuelta::Avisos { nuevos: vec![], ultimo };
    }
    Vuelta::Avisos { nuevos: avisos_de(r), ultimo }
}

/// Agrupa para no llenar la pantalla: más de 4 avisos juntos salen en una sola notificación.
pub fn agrupar(nuevos: Vec<Notificacion>) -> Vec<Notificacion> {
    if nuevos.len() > 4 {
        let n = nuevos.len();
        let texto = nuevos[n - 4..].iter().map(|(t, d)| format!("• {t}: {d}")).collect::<Vec<_>>().join("\n");
        vec![(format!("{n} avisos del servidor"), texto)]
    } else {
        nuevos
    }
}

/// Consulta al servidor (sin sesión, solo con el permiso de avisos) y decide qué mostrar.
pub async fn revisar(estado: &EstadoAvisos, a_la_vista: bool) -> Vuelta {
    if estado.base.is_empty() || estado.permiso.is_empty() {
        return Vuelta::Nada;
    }
    let c = match reqwest::Client::builder().connect_timeout(std::time::Duration::from_secs(6)).timeout(std::time::Duration::from_secs(15)).build() {
        Ok(c) => c,
        Err(_) => return Vuelta::Nada,
    };
    let url = format!("{}/api/app/avisos", estado.base.trim_end_matches('/'));
    let resp = c.get(url).query(&[("desde", estado.ultimo.max(0))]).header("X-Permiso-Avisos", &estado.permiso).send().await;
    let Ok(resp) = resp else { return Vuelta::Nada };
    if resp.status().as_u16() == 401 {
        return Vuelta::PermisoAnulado;
    }
    if !resp.status().is_success() {
        return Vuelta::Nada;
    }
    match resp.json::<RespAvisos>().await {
        Ok(r) => procesar(estado, &r, a_la_vista),
        Err(_) => Vuelta::Nada,
    }
}

/// Anula en el servidor el permiso de avisos (al cerrar sesión).
pub async fn revocar(estado: &EstadoAvisos) {
    if estado.base.is_empty() || estado.permiso.is_empty() {
        return;
    }
    if let Ok(c) = reqwest::Client::builder().connect_timeout(std::time::Duration::from_secs(4)).timeout(std::time::Duration::from_secs(8)).build() {
        let _ = c
            .post(format!("{}/api/app/avisos/revocar", estado.base.trim_end_matches('/')))
            .header("X-Permiso-Avisos", &estado.permiso)
            .json(&serde_json::json!({}))
            .send()
            .await;
    }
}

#[cfg(test)]
mod pruebas {
    use super::*;

    fn resp(json: &str) -> RespAvisos {
        serde_json::from_str(json).unwrap()
    }

    #[test]
    fn los_avisos_salen_del_mas_viejo_al_mas_nuevo() {
        // Así responde el servidor: los más nuevos primero.
        let r = resp(
            r#"{"ultimo": 12, "avisos": [
                {"id": 12, "tipo": "ok", "titulo": "Peli (2024)", "detalle": "Guardada en el disco de películas"},
                {"id": 9, "tipo": "aviso", "titulo": "Red", "detalle": ""}]}"#,
        );
        assert_eq!(
            avisos_de(&r),
            vec![("Red".to_string(), "Red".to_string()), ("Peli (2024)".to_string(), "Guardada en el disco de películas".to_string())]
        );
        assert!(avisos_de(&resp(r#"{"ultimo": 3}"#)).is_empty());
    }

    #[test]
    fn primera_vuelta_y_ventana_a_la_vista_no_notifican() {
        let r = resp(r#"{"ultimo": 12, "avisos": [{"id": 12, "titulo": "X", "detalle": "y"}]}"#);
        let nuevo = EstadoAvisos { base: "http://h".into(), permiso: "p".into(), ultimo: -1 };
        assert_eq!(procesar(&nuevo, &r, false), Vuelta::Avisos { nuevos: vec![], ultimo: 12 });
        let viejo = EstadoAvisos { ultimo: 5, ..nuevo.clone() };
        assert_eq!(procesar(&viejo, &r, true), Vuelta::Avisos { nuevos: vec![], ultimo: 12 });
        match procesar(&viejo, &r, false) {
            Vuelta::Avisos { nuevos, ultimo } => assert_eq!((nuevos.len(), ultimo), (1, 12)),
            otro => panic!("{otro:?}"),
        }
    }

    #[test]
    fn mas_de_cuatro_se_agrupan() {
        let muchos: Vec<Notificacion> = (1..=6).map(|i| (format!("T{i}"), format!("D{i}"))).collect();
        let g = agrupar(muchos);
        assert_eq!(g.len(), 1);
        assert_eq!(g[0].0, "6 avisos del servidor");
        assert!(g[0].1.contains("• T6: D6") && !g[0].1.contains("T1:"));
        assert_eq!(agrupar(vec![("a".into(), "b".into())]).len(), 1);
    }
}

//! Entrar a Jellyfin sin escribir usuario y clave: el servidor entrega una sesión y la dejamos guardada en la página.

use serde_json::json;

/// JavaScript que deja guardada en la página de Jellyfin la sesión que pidió el servidor.
/// Los datos van como JSON (escapados), nunca pegados como texto en el código, y se evita cerrar la etiqueta `<script>`.
pub fn js_credenciales(server_id: &str, server_name: &str, user_id: &str, token: &str) -> String {
    let cred = json!({
        "Servers": [{
            "Id": server_id, "Name": server_name, "manualAddressOnly": true, "LastConnectionMode": 2,
            "UserId": user_id, "AccessToken": token,
        }]
    });
    let datos = cred.to_string().replace("</", "<\\/");
    format!(
        "(function(){{var c={datos};c.Servers[0].ManualAddress=location.origin;c.Servers[0].DateLastAccessed=Date.now();\
         localStorage.setItem('jellyfin_credentials',JSON.stringify(c));}})();"
    )
}

#[cfg(test)]
mod pruebas {
    use super::*;

    #[test]
    fn credenciales_escapan_los_datos() {
        let js = js_credenciales("srv1", "Casa \"sky\"", "u1", "tok'en</script>");
        assert!(js.starts_with("(function(){var c={") && js.ends_with("})();"));
        assert!(!js.contains("</script>"));
        let json = js.split_once("var c=").unwrap().1.split_once(";c.Servers").unwrap().0;
        let v: serde_json::Value = serde_json::from_str(json).unwrap();
        let s = &v["Servers"][0];
        assert_eq!(s["Name"], "Casa \"sky\"");
        assert_eq!(s["AccessToken"], "tok'en</script>");
        assert_eq!(s["LastConnectionMode"], 2);
        assert_eq!(s["manualAddressOnly"], true);
    }
}

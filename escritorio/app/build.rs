fn main() {
    // Las órdenes del puente (las que puede llamar el panel del servidor) llevan permiso propio:
    // el panel remoto solo puede llamar a estas, nunca a las de la interfaz local.
    let puente = &[
        "puente_abrir",
        "puente_navegador",
        "puente_pegar",
        "puente_copiar",
        "puente_notificar",
        "puente_sesion_caducada",
        "puente_version",
    ];
    let interfaz = &[
        "entorno",
        "buscar_servidor",
        "preferencias",
        "iniciar_sesion",
        "cerrar_sesion",
        "refrescar",
        "metricas_ahora",
        "red_internet",
        "uso_antena",
        "accion_torrent",
        "admin_preguntar",
        "admin_revisar",
        "admin_decidir",
        "admin_limpiar",
        "admin_leidos",
        "colocar",
        "mostrar_panel",
        "panel_ir_grupo",
        "panel_ir_tab",
        "panel_atras",
        "panel_recargar",
        "abrir_servicio",
        "cerrar_servicio",
        "servicio_recargar",
        "servicio_navegador",
        "huella_estado",
        "huella_activar",
        "huella_entrar",
        "huella_olvidar",
        "torrent_pegar",
        "info_app",
    ];
    let todas: &'static [&'static str] = Box::leak(puente.iter().chain(interfaz.iter()).copied().collect::<Vec<&'static str>>().into_boxed_slice());
    tauri_build::try_build(tauri_build::Attributes::new().app_manifest(tauri_build::AppManifest::new().commands(todas)))
        .expect("no se pudo preparar la app");
}

//! Entrar con Touch ID: la contraseña del panel se guarda en el llavero del sistema y solo se entrega
//! después de que el sistema reconoce a la persona (Touch ID o la contraseña del Mac).
//!
//! En Windows es igual con Windows Hello (`pedir` es lo único que cambia): rostro, huella o PIN.

const SERVICIO: &str = "app.svubu.escritorio";
/// Cómo se llama el reconocimiento en este sistema (para los textos).
pub const NOMBRE: &str = if cfg!(windows) { "Windows Hello" } else { "Touch ID" };
const CUENTA: &str = "contrasena-del-panel";

fn entrada() -> Result<keyring::Entry, String> {
    keyring::Entry::new(SERVICIO, CUENTA).map_err(|e| format!("No se pudo abrir el llavero: {e}"))
}

#[cfg(target_os = "macos")]
mod sistema {
    use block2::RcBlock;
    use objc2::runtime::Bool;
    use objc2_foundation::{NSError, NSString};
    use objc2_local_authentication::{LAContext, LAPolicy};
    use std::sync::mpsc;
    use std::time::Duration;

    pub fn disponible() -> bool {
        // Touch ID, Apple Watch o la contraseña del Mac: todo Mac con contraseña puede usarlo.
        let ctx = unsafe { LAContext::new() };
        unsafe { ctx.canEvaluatePolicy_error(LAPolicy::DeviceOwnerAuthentication) }.is_ok()
    }

    /// Pide reconocer a la persona. Ok(true): la reconoció; Ok(false): canceló.
    pub fn pedir(motivo: &str) -> Result<bool, String> {
        let ctx = unsafe { LAContext::new() };
        let (tx, rx) = mpsc::channel::<Result<bool, String>>();
        let respuesta = RcBlock::new(move |ok: Bool, error: *mut NSError| {
            let r = if ok.as_bool() {
                Ok(true)
            } else if error.is_null() {
                Ok(false)
            } else {
                // -2 = canceló, -4 = el sistema canceló, -3 = eligió «cancelar» en el cuadro: no es un fallo.
                let codigo = unsafe { (*error).code() };
                if matches!(codigo, -2 | -3 | -4) {
                    Ok(false)
                } else {
                    Err(format!("No se pudo usar Touch ID (código {codigo})."))
                }
            };
            let _ = tx.send(r);
        });
        let razon = NSString::from_str(motivo);
        unsafe { ctx.evaluatePolicy_localizedReason_reply(LAPolicy::DeviceOwnerAuthentication, &razon, &respuesta) };
        rx.recv_timeout(Duration::from_secs(120)).map_err(|_| "Se agotó el tiempo para reconocerte.".to_string())?
    }
}

#[cfg(windows)]
mod sistema {
    use windows::core::{factory, HSTRING};
    use windows::Security::Credentials::UI::{
        UserConsentVerificationResult, UserConsentVerifier, UserConsentVerifierAvailability,
    };
    use windows::Win32::System::WinRT::{IUserConsentVerifierInterop, RoInitialize, RO_INIT_MULTITHREADED};
    use windows::Win32::UI::WindowsAndMessaging::GetForegroundWindow;

    pub fn disponible() -> bool {
        unsafe {
            let _ = RoInitialize(RO_INIT_MULTITHREADED);
        }
        UserConsentVerifier::CheckAvailabilityAsync()
            .and_then(|o| o.get())
            .map(|d| d == UserConsentVerifierAvailability::Available)
            .unwrap_or(false)
    }

    /// Windows Hello (rostro, huella o PIN). Ok(true): la reconoció; Ok(false): canceló.
    pub fn pedir(motivo: &str) -> Result<bool, String> {
        unsafe {
            let _ = RoInitialize(RO_INIT_MULTITHREADED);
        }
        let error = |e: windows::core::Error| format!("No se pudo usar Windows Hello: {e}");
        let interop = factory::<UserConsentVerifier, IUserConsentVerifierInterop>().map_err(error)?;
        let ventana = unsafe { GetForegroundWindow() };
        let operacion: windows_future::IAsyncOperation<UserConsentVerificationResult> =
            unsafe { interop.RequestVerificationForWindowAsync(ventana, &HSTRING::from(motivo)) }.map_err(error)?;
        match operacion.get().map_err(error)? {
            UserConsentVerificationResult::Verified => Ok(true),
            UserConsentVerificationResult::Canceled | UserConsentVerificationResult::RetriesExhausted => Ok(false),
            UserConsentVerificationResult::DeviceNotPresent | UserConsentVerificationResult::NotConfiguredForUser => {
                Err("Windows Hello no está configurado en este equipo.".into())
            }
            _ => Err("No se pudo reconocerte con Windows Hello.".into()),
        }
    }
}

#[cfg(not(any(target_os = "macos", windows)))]
mod sistema {
    pub fn disponible() -> bool {
        false
    }
    pub fn pedir(_motivo: &str) -> Result<bool, String> {
        Err("Esta función aún no está disponible en este sistema.".into())
    }
}

pub fn disponible() -> bool {
    sistema::disponible()
}

pub fn guardada() -> bool {
    entrada().and_then(|e| e.get_password().map_err(|e| e.to_string())).is_ok()
}

/// Guarda la contraseña, después de reconocer a la persona.
pub fn guardar(clave: &str) -> Result<(), String> {
    if !sistema::pedir(&format!("Activar {} para entrar a skyserver", NOMBRE))? {
        return Err("Cancelaste.".into());
    }
    entrada()?.set_password(clave).map_err(|e| format!("No se pudo guardar en el llavero: {e}"))
}

/// Reconoce a la persona y entrega la contraseña guardada. Ok(None): canceló.
pub fn abrir() -> Result<Option<String>, String> {
    let e = entrada()?;
    if e.get_password().is_err() {
        return Err(format!("No hay {} activado.", NOMBRE));
    }
    if !sistema::pedir("Entrar a skyserver")? {
        return Ok(None);
    }
    e.get_password().map(Some).map_err(|e| format!("No se pudo leer la contraseña guardada: {e}"))
}

pub fn olvidar() {
    if let Ok(e) = entrada() {
        let _ = e.delete_credential();
    }
}

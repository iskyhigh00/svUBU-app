//! Núcleo de las apps de escritorio de svUBU (Mac ahora, Windows después).
//!
//! No tiene interfaz: solo habla con el panel del servidor y decide cosas (qué dirección usar, qué avisos mostrar,
//! qué torrent llegó). Cada app de escritorio es una cáscara delgada sobre este núcleo, igual que la app Android.
//! Los JSON de prueba del contrato son los mismos de la app Android (`android/app/src/test/resources/contrato`),
//! así, si el servidor cambia una respuesta, fallan las pruebas de las dos apps.

pub mod api;
pub mod avisos;
pub mod descubrir;
pub mod direccion;
pub mod error;
pub mod formatos;
pub mod jellyfin;
pub mod modelos;
pub mod torrent;

pub use api::Api;
pub use error::ApiError;

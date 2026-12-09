use thiserror::Error;

/// Un fallo al hablar con el servidor. El mensaje ya está en español y se puede mostrar tal cual.
#[derive(Debug, Error, Clone, PartialEq, Eq)]
pub enum ApiError {
    /// El servidor respondió con un error (`codigo` es el estado HTTP; `mensaje` viene de su campo «detail»).
    #[error("{mensaje}")]
    Servidor { codigo: u16, mensaje: String },
    /// No se pudo llegar al servidor (red caída, dirección equivocada, tiempo agotado).
    #[error("Sin conexión con el servidor")]
    SinConexion,
    /// El servidor respondió algo que no se entiende (versión muy distinta del panel).
    #[error("El servidor respondió algo inesperado ({0})")]
    Inesperado(String),
}

impl ApiError {
    /// La sesión caducó o nunca existió.
    pub fn es_sesion_caducada(&self) -> bool {
        matches!(self, ApiError::Servidor { codigo: 401, .. })
    }

    pub fn codigo(&self) -> Option<u16> {
        match self {
            ApiError::Servidor { codigo, .. } => Some(*codigo),
            _ => None,
        }
    }
}

impl From<reqwest::Error> for ApiError {
    fn from(e: reqwest::Error) -> Self {
        if e.is_decode() {
            ApiError::Inesperado(e.to_string())
        } else {
            ApiError::SinConexion
        }
    }
}

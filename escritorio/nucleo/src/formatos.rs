//! Cómo se escriben los números en pantalla (iguales a los de la app Android: mismas palabras, mismos redondeos).

const KIB: f64 = 1024.0;
const MIB: f64 = 1_048_576.0;
const GIB: f64 = 1_073_741_824.0;
const TIB: f64 = 1_099_511_627_776.0;

/// Memoria o disco: «512 MB», «3.5 GB», «1.20 TB».
pub fn fmt_mem(bytes: i64) -> String {
    let b = bytes as f64;
    if b >= TIB {
        format!("{:.2} TB", b / TIB)
    } else if b >= GIB {
        format!("{:.1} GB", b / GIB)
    } else {
        format!("{} MB", bytes / 1_048_576)
    }
}

/// Velocidad en palabras simples: «45 MB/s», «300 KB/s».
pub fn fmt_vel(bytes_por_seg: Option<f64>) -> String {
    let b = bytes_por_seg.unwrap_or(0.0);
    if b <= 0.0 {
        "0 MB/s".into()
    } else if b >= 10.0 * MIB {
        format!("{} MB/s", (b / MIB) as i64)
    } else if b >= MIB {
        format!("{:.1} MB/s", b / MIB)
    } else {
        format!("{} KB/s", ((b / KIB) as i64).max(1))
    }
}

/// Velocidad corta para la barra de arriba: «2.3M», «450K» (por segundo).
pub fn fmt_vel_corta(bytes_por_seg: i64) -> String {
    let b = bytes_por_seg as f64;
    if b >= 10.0 * MIB {
        format!("{}M", bytes_por_seg / 1_048_576)
    } else if b >= MIB {
        format!("{:.1}M", b / MIB)
    } else {
        format!("{}K", bytes_por_seg / 1024)
    }
}

/// Qué tan ocupado está un disco, en palabras.
pub fn estado_disco(activo: f64) -> &'static str {
    if activo >= 80.0 {
        "Al máximo"
    } else if activo >= 40.0 {
        "Trabajando"
    } else if activo >= 3.0 {
        "Poco uso"
    } else {
        "En reposo"
    }
}

/// Cuánto falta para terminar una descarga: «5 min», «1 h 20 min», «2 d».
pub fn fmt_falta(segundos: Option<i64>) -> String {
    match segundos {
        None => "—".into(),
        Some(s) if s < 0 => "—".into(),
        Some(s) if s < 60 => "menos de 1 min".into(),
        Some(s) if s < 3600 => format!("{} min", s / 60),
        Some(s) if s < 86_400 => format!("{} h {} min", s / 3600, (s % 3600) / 60),
        Some(s) => format!("{} d {} h", s / 86_400, (s % 86_400) / 3600),
    }
}

/// Tiempo encendido: «0 h 5 min», «2 d 3 h 10 min».
pub fn fmt_uptime(segundos: i64) -> String {
    let d = segundos / 86_400;
    let h = segundos % 86_400 / 3600;
    let m = segundos % 3600 / 60;
    format!("{}{h} h {m} min", if d > 0 { format!("{d} d ") } else { String::new() })
}

/// Tiempo encendido para el chip del Inicio: sin minutos cuando ya son días («12 d 15 h»).
pub fn fmt_uptime_corto(segundos: i64) -> String {
    if segundos >= 86_400 {
        format!("{} d {} h", segundos / 86_400, (segundos % 86_400) / 3600)
    } else {
        fmt_uptime(segundos)
    }
}

/// Tiempo que lleva activo un proceso: «2 d 3 h», «4 h 10 min», «7 min», «12 s».
pub fn fmt_activo(s: i64) -> String {
    if s >= 86_400 {
        format!("{} d {} h", s / 86_400, s % 86_400 / 3600)
    } else if s >= 3600 {
        format!("{} h {} min", s / 3600, s % 3600 / 60)
    } else if s >= 60 {
        format!("{} min", s / 60)
    } else {
        format!("{s} s")
    }
}

/// Velocidad de lectura o escritura en disco: «–» si no se sabe.
pub fn fmt_vel_disco(b: Option<f64>) -> String {
    match b {
        None => "–".into(),
        Some(b) if b >= MIB => format!("{:.1} MB/s", b / MIB),
        Some(b) => format!("{} KB/s", (b / KIB).round() as i64),
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, serde::Serialize)]
#[serde(rename_all = "lowercase")]
pub enum Nivel {
    Ok,
    Aviso,
    Alto,
}

/// Color de una barra de uso: verde, ámbar o rojo según el porcentaje.
pub fn nivel_de(porcentaje: f64) -> Nivel {
    if porcentaje >= 85.0 {
        Nivel::Alto
    } else if porcentaje >= 60.0 {
        Nivel::Aviso
    } else {
        Nivel::Ok
    }
}

#[cfg(test)]
mod pruebas {
    use super::*;

    #[test]
    fn tiempo_activo() {
        assert_eq!(fmt_activo(12), "12 s");
        assert_eq!(fmt_activo(7 * 60 + 30), "7 min");
        assert_eq!(fmt_activo(4 * 3600 + 10 * 60), "4 h 10 min");
        assert_eq!(fmt_activo(2 * 86400 + 3 * 3600), "2 d 3 h");
    }

    #[test]
    fn velocidad_de_disco() {
        assert_eq!(fmt_vel_disco(None), "–");
        assert_eq!(fmt_vel_disco(Some(512.0 * 1024.0)), "512 KB/s");
        assert_eq!(fmt_vel_disco(Some(3.5 * 1_048_576.0)), "3.5 MB/s");
    }

    #[test]
    fn niveles_de_uso() {
        assert_eq!(nivel_de(10.0), Nivel::Ok);
        assert_eq!(nivel_de(60.0), Nivel::Aviso);
        assert_eq!(nivel_de(85.0), Nivel::Alto);
    }

    #[test]
    fn cuanto_falta() {
        assert_eq!(fmt_falta(None), "—");
        assert_eq!(fmt_falta(Some(30)), "menos de 1 min");
        assert_eq!(fmt_falta(Some(300)), "5 min");
        assert_eq!(fmt_falta(Some(5640)), "1 h 34 min");
        assert_eq!(fmt_falta(Some(2 * 86_400 + 3 * 3600 + 59)), "2 d 3 h");
    }

    #[test]
    fn uptime_corto() {
        assert_eq!(fmt_uptime_corto(1_093_000), "12 d 15 h");
        assert_eq!(fmt_uptime_corto(9157), "2 h 32 min");
    }

    #[test]
    fn velocidad_corta() {
        assert_eq!(fmt_vel_corta(12_400_000), "11M");
        assert_eq!(fmt_vel_corta(2_400_000), "2.3M");
        assert_eq!(fmt_vel_corta(460_800), "450K");
        assert_eq!(fmt_vel_corta(0), "0K");
    }

    #[test]
    fn memoria_y_velocidad() {
        assert_eq!(fmt_mem(16_868_675_584), "15.7 GB");
        assert_eq!(fmt_mem(637_165_568), "607 MB");
        assert_eq!(fmt_mem(2 * 1_099_511_627_776), "2.00 TB");
        assert_eq!(fmt_vel(None), "0 MB/s");
        assert_eq!(fmt_vel(Some(45.0 * MIB)), "45 MB/s");
        assert_eq!(fmt_vel(Some(1.5 * MIB)), "1.5 MB/s");
        assert_eq!(fmt_vel(Some(300.0 * KIB)), "300 KB/s");
        assert_eq!(fmt_vel(Some(10.0)), "1 KB/s");
    }

    #[test]
    fn estados_de_disco() {
        assert_eq!(estado_disco(90.0), "Al máximo");
        assert_eq!(estado_disco(50.0), "Trabajando");
        assert_eq!(estado_disco(5.0), "Poco uso");
        assert_eq!(estado_disco(0.0), "En reposo");
    }
}

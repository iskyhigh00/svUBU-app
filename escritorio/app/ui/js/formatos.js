// Cómo se escriben los números en pantalla. Mismas reglas que `nucleo/src/formatos.rs` y la app Android.

const KIB = 1024, MIB = 1048576, GIB = 1073741824, TIB = 1099511627776;
const dec = (n, d) => n.toFixed(d);

export const fmtMem = b => (b >= TIB ? dec(b / TIB, 2) + " TB" : b >= GIB ? dec(b / GIB, 1) + " GB" : Math.trunc(b / MIB) + " MB");

export function fmtVel(b) {
  b = b || 0;
  if (b <= 0) return "0 MB/s";
  if (b >= 10 * MIB) return Math.trunc(b / MIB) + " MB/s";
  if (b >= MIB) return dec(b / MIB, 1) + " MB/s";
  return Math.max(1, Math.trunc(b / KIB)) + " KB/s";
}

export const fmtVelCorta = b => (b >= 10 * MIB ? Math.trunc(b / MIB) + "M" : b >= MIB ? dec(b / MIB, 1) + "M" : Math.trunc(b / KIB) + "K");

export const estadoDisco = a => (a >= 80 ? "Al máximo" : a >= 40 ? "Trabajando" : a >= 3 ? "Poco uso" : "En reposo");

export function fmtFalta(s) {
  if (s == null || s < 0) return "—";
  if (s < 60) return "menos de 1 min";
  if (s < 3600) return Math.trunc(s / 60) + " min";
  if (s < 86400) return Math.trunc(s / 3600) + " h " + Math.trunc((s % 3600) / 60) + " min";
  return Math.trunc(s / 86400) + " d " + Math.trunc((s % 86400) / 3600) + " h";
}

export function fmtUptime(s) {
  const d = Math.trunc(s / 86400), hh = Math.trunc((s % 86400) / 3600), m = Math.trunc((s % 3600) / 60);
  return (d > 0 ? d + " d " : "") + hh + " h " + m + " min";
}
export const fmtUptimeCorto = s => (s >= 86400 ? Math.trunc(s / 86400) + " d " + Math.trunc((s % 86400) / 3600) + " h" : fmtUptime(s));

export function fmtActivo(s) {
  if (s >= 86400) return Math.trunc(s / 86400) + " d " + Math.trunc((s % 86400) / 3600) + " h";
  if (s >= 3600) return Math.trunc(s / 3600) + " h " + Math.trunc((s % 3600) / 60) + " min";
  if (s >= 60) return Math.trunc(s / 60) + " min";
  return s + " s";
}

export const fmtVelDisco = b => (b == null ? "–" : b >= MIB ? dec(b / MIB, 1) + " MB/s" : Math.round(b / KIB) + " KB/s");

/** «ok» | «aviso» | «alto» según el porcentaje (umbrales de aviso y de alto). */
export const nivelDe = (p, aviso = 60, alto = 85) => (p >= alto ? "alto" : p >= aviso ? "aviso" : "ok");

export const textoIps = ips => (!ips || !ips.length ? "sin red" : ips.length === 1 ? ips[0] : ips[0] + " +" + (ips.length - 1));

export const redondo = x => Math.round(x);

/** Texto con **negrita** y `código` (lo único que usa el admin), como elementos seguros. */
export function conFormato(texto, h) {
  const out = [];
  const re = /(\*\*[^*]+\*\*|`[^`]+`)/g;
  let desde = 0, m;
  while ((m = re.exec(texto))) {
    out.push(texto.slice(desde, m.index));
    const s = m[0];
    out.push(s.startsWith("**") ? h("b", { texto: s.slice(2, -2) }) : h("code", { texto: s.slice(1, -1) }));
    desde = m.index + s.length;
  }
  out.push(texto.slice(desde));
  return out;
}

export function etapaEnProceso(estado) {
  return (
    { bajando: "Descargando", ordenando: "Ordenando", convirtiendo: "Pasando a MKV", subtitulos: "Buscando subtítulo en español", incrustando: "Incrustando el subtítulo", listo: "Lista: se guarda en el disco de películas", revisar: "Revisar en el panel" }[estado] || estado
  );
}

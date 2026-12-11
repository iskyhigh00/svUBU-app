import { h, icono, invoke, toast } from "./nucleo.js";
import { crearAdmin } from "./admin.js";
import { estadoDisco, etapaEnProceso, fmtActivo, fmtFalta, fmtMem, fmtUptimeCorto, fmtVel, fmtVelDisco, nivelDe, redondo, textoIps } from "./formatos.js";

/** En qué sección del panel está cada pestaña (para «controlar» un servicio que no se abre dentro de la app). */
const GRUPO_DE_TAB = {
  sistema: "Sistema", usb: "Sistema", discos: "Sistema", almacenamiento: "Sistema", servicios: "Sistema", jellyfin: "Sistema", kodi: "Sistema",
  audiolibros: "Sistema", navidrome: "Sistema", ollama: "Sistema", qbittorrent: "Medios", modelos: "IA", chat: "IA", admin: "IA",
  openwebui: "Ajustes", libre: "Ajustes", wifi: "Ajustes", red: "Ajustes",
};
/** Cada dato del Inicio lleva a la pestaña del panel que lo explica. */
const irA = id => acciones.controlar(GRUPO_DE_TAB[id] || "Sistema", id);
const ICONOS = { film: "pelicula", download: "descarga", chat: "chat", book: "libro", music: "musica", cpu: "cpu", play: "play" };

const S = {
  host: "",
  metricas: null, procesos: null, servicios: [], descargas: null, red: null,
  orden: "cpu", abiertos: false, procSel: null, procDet: null,
  antena: null, uso: null, usoError: null,
};
let acciones = {};
let raiz = null;
const partes = {};
let relojes = [];
let vuelta = 0;
let activo = false;

function barra(fraccion, nivel) {
  const f = Math.max(0, Math.min(1, fraccion || 0));
  return h("div", { class: "barra" }, h("i", { class: nivel === "ok" ? "" : nivel, style: `width:${(f * 100).toFixed(1)}%` }));
}

function indicador(titulo, ico, valor, detalle, fraccion, nivel, alTocar) {
  return h("div", { class: "tarjeta indicador" + (alTocar ? " clic" : ""), onclick: alTocar || null },
    h("div", { class: "titulo" }, icono(ico), titulo),
    h("div", { class: "valor", texto: valor }),
    h("div", { class: "detalle", texto: detalle || " " }),
    barra(fraccion, nivel));
}

function titulo(texto, derecha) {
  return h("div", { class: "seccion-titulo" }, h("h2", { texto }), derecha ? h("span", { texto: derecha }) : null);
}

// ------------------------------------------------------------ pintar cada parte

function pintarResumen() {
  const m = S.metricas;
  partes.resumen.replaceChildren(
    h("span", { class: "chip clic", onclick: () => irA("red") }, icono("globo"), m ? textoIps(m.ips) : "…"),
    h("span", { class: "chip clic", onclick: () => irA("servidor") }, icono("reloj"), "Encendido " + (m && m.uptime != null ? fmtUptimeCorto(m.uptime) : "…"))
  );
}

/** Procesador, temperatura y memoria llevan a «Programas», ordenado por lo que explica ese dato. */
function aProgramas(orden) {
  S.orden = orden;
  refrescar(true);
  partes.procesos.scrollIntoView({ behavior: "smooth", block: "start" });
}

function pintarIndicadores() {
  const m = S.metricas || {};
  const t = m.temp, c = m.cpu, r = m.ram, red = m.red;
  partes.indicadores.replaceChildren(
    indicador("Temperatura", "termo", t != null ? redondo(t) + " °C" : "n/d", t != null ? (t >= 80 ? "Muy caliente" : t >= 65 ? "Caliente" : "Normal") : "", (t || 0) / 90, t != null ? nivelDe(t, 65, 80) : "ok", () => aProgramas("cpu")),
    indicador("Procesador", "cpu", c ? redondo(c.percent) + " %" : "n/d", c ? (c.percent >= 85 ? "Muy ocupado" : c.percent >= 40 ? "Ocupado" : "Tranquilo") : "", c ? c.percent / 100 : 0, c ? nivelDe(c.percent) : "ok", () => aProgramas("cpu")),
    indicador("Memoria", "memoria", r ? redondo(r.percent) + " %" : "n/d", r ? fmtMem(r.used).replace(" GB", "") + " / " + fmtMem(r.total) : "", r ? r.percent / 100 : 0, r ? nivelDe(r.percent, 70, 90) : "ok", () => aProgramas("ram")),
    indicador("Internet", "descarga", red ? "↓ " + fmtVel(red.baja) : "n/d", red ? "↑ " + fmtVel(red.sube) : "", red ? red.baja / 12500000 : 0, "ok", () => irA("red"))
  );
}

function pintarInternet() {
  const red = S.red || (S.metricas && S.metricas.red);
  const antenas = (red && red.interfaces) || [];
  partes.internet.replaceChildren();
  if (!red || !antenas.length) return;
  const tope = Math.max(1048576, ...antenas.map(a => a.baja));
  partes.internet.append(titulo("Internet", "↓ " + fmtVel(red.baja) + "  ↑ " + fmtVel(red.sube)));
  const lista = h("div", { class: "lista" });
  for (const a of antenas) {
    const abierta = S.antena === a.id;
    const t = h("div", { class: "tarjeta clic", onclick: () => alternarAntena(a.id) },
      h("div", { class: "fila-datos" },
        h("div", { class: "crece" }, h("strong", { texto: a.nombre || a.id }), h("div", { class: "suave pequeno", texto: [a.ssid, a.banda].filter(Boolean).join(" · ") || " " })),
        h("div", { class: "num", style: "text-align:right" }, h("div", { texto: "↓ " + fmtVel(a.baja) }), h("div", { class: "suave pequeno", texto: "↑ " + fmtVel(a.sube) }))),
      barra(a.baja / tope, "ok"));
    if (abierta) {
      const caja = h("div", { class: "detalle-proc" });
      if (S.usoError) caja.append(h("div", { class: "suave", texto: S.usoError }));
      else if (!S.uso) caja.append(h("div", { class: "suave", texto: "Mirando qué programas la usan… (unos 2 s)" }));
      else if (!S.uso.procesos.length) caja.append(h("div", { class: "suave", texto: "Ningún programa con conexiones TCP activas por esta antena ahora. " + (S.uso.nota || "") }));
      else for (const p of S.uso.procesos) caja.append(h("div", { class: "fila-datos" }, h("span", { class: "crece", texto: p.proceso + (p.pids > 1 ? " ×" + p.pids : "") }), h("span", { class: "suave", texto: "↓ " + fmtVel(p.baja) + "  ↑ " + fmtVel(p.sube) })));
      t.append(caja);
    }
    lista.append(t);
  }
  partes.internet.append(lista);
}

function tarjetaDisco(d) {
  const a = d.activo || 0, mueve = (d.lee || 0) + (d.escribe || 0) > 0, e = d.espacio;
  const t = h("div", { class: "tarjeta clic", onclick: () => irA("almacenamiento") }, h("div", { class: "fila-datos" },
    icono("disco"), h("span", { class: "etiqueta crece nombre-largo", texto: d.rol }), d.tipo ? h("span", { class: "pastilla", texto: d.tipo === "HDD" ? "Disco duro" : "SSD" }) : null));
  if (d.activo != null) {
    t.append(h("div", { class: "valor", style: "font-size:23px;font-weight:650", texto: redondo(a) + " %" }),
      h("div", { class: "suave pequeno", texto: (d.smart != null ? "Autoprueba SMART en curso · falta " + d.smart + " %" : estadoDisco(a)) + (mueve ? " · lee " + fmtVelDisco(d.lee) + " · escribe " + fmtVelDisco(d.escribe) : "") }),
      barra(a / 100, nivelDe(a, 50, 85)));
  }
  if (e && e.total) {
    t.append(h("div", { class: "suave pequeno", style: "margin-top:8px", texto: "Espacio: " + fmtMem(e.used) + " usados de " + fmtMem(e.total) + " · " + redondo(e.percent) + " % · " + fmtMem(e.total - e.used) + " libres" }),
      barra(e.percent / 100, nivelDe(e.percent, 70, 90)));
  }
  return t;
}

function pintarDiscos() {
  const m = S.metricas;
  const discos = (m && m.discos) || [];
  const cuerpo = h("div", { class: "rejilla" });
  if (!discos.length) {
    if (m && m.disk) cuerpo.append(tarjetaDisco({ rol: "Disco del sistema", espacio: m.disk }));
    if (m && m.movies) cuerpo.append(tarjetaDisco({ rol: "Disco de películas", espacio: m.movies }));
    if (!m || !m.disk) cuerpo.append(h("div", { class: "suave", texto: "Cargando…" }));
  }
  for (const d of discos) cuerpo.append(tarjetaDisco(d));
  partes.discos.replaceChildren(titulo("Discos", "qué tan ocupados están ahora"), cuerpo);
}

function pintarDescargas() {
  const d = S.descargas;
  partes.descargas.replaceChildren();
  if (!d) return;
  const bajando = d.torrents.filter(t => t.progreso < 100);
  const t = h("div", { class: "tarjeta clic", onclick: () => acciones.verDescargas() });
  if (d.error) t.append(h("div", { class: "suave", texto: d.error }));
  else if (!bajando.length && !d.en_proceso.length) t.append(h("div", { class: "suave", texto: "No hay nada bajando ni en proceso." }));
  bajando.slice(0, 5).forEach((x, i) => {
    const pausado = x.grupo === "pausa";
    t.append(h("div", { style: i ? "margin-top:14px" : "" },
      h("div", { class: "nombre-largo", texto: x.nombre }),
      barra(x.progreso / 100, "ok"),
      h("div", { class: "fila-datos", style: "margin-top:4px" },
        h("span", { class: "suave pequeno crece", texto: Math.trunc(x.progreso) + " % · " + fmtMem(x.hecho) + " de " + fmtMem(x.tam) + " · " + (x.grupo === "baja" ? "↓ " + fmtVel(x.bajada) + " · falta " + fmtFalta(x.eta) : x.estado) }),
        x.hash ? h("button", { class: "accion", texto: pausado ? "Reanudar" : "Pausar", onclick: ev => { ev.stopPropagation(); accionTorrent(x.hash, pausado ? "reanudar" : "pausar"); } }) : null)));
  });
  if (bajando.length > 5) t.append(h("div", { class: "suave pequeno", style: "margin-top:10px", texto: "y " + (bajando.length - 5) + " más" }));
  if (d.en_proceso.length) {
    t.append(h("div", { class: "etiqueta", style: "margin-top:14px", texto: "En proceso (disco del sistema)" }));
    for (const p of d.en_proceso.slice(0, 6)) t.append(h("div", { style: "margin-top:8px" }, h("div", { texto: (p.serie ? "Episodio · " : "") + p.nombre }), h("div", { class: "pequeno", style: "color:" + (p.estado === "revisar" ? "var(--aviso)" : "var(--suave)"), texto: etapaEnProceso(p.estado) })));
  }
  partes.descargas.append(titulo("Descargas", "↓ " + fmtVel(d.bajada) + "  ↑ " + fmtVel(d.subida)), t);
}

function pintarServicios() {
  const lista = h("div", { class: "lista" });
  if (!S.servicios.length) lista.append(h("div", { class: "suave", texto: "Cargando servicios…" }));
  for (const s of S.servicios) {
    const abre = s.web && s.activo;
    lista.append(h("div", { class: "tarjeta servicio clic" + (s.activo ? "" : " apagado"), onclick: () => (abre ? acciones.abrirServicio(s.nombre, s.url || `http://${S.host}:${s.puerto}${s.ruta || ""}`) : acciones.controlar(GRUPO_DE_TAB[s.tab] || "Sistema", s.tab)) },
      h("div", { class: "ico" }, icono(ICONOS[s.icono] || "server")),
      h("div", { class: "crece" }, h("strong", { texto: s.nombre }), h("div", { class: "suave pequeno", texto: s.descripcion || " " })),
      h("span", { class: "suave pequeno", texto: s.activo ? (abre ? "Abrir" : "Controlar") : "Apagado · Controlar" }),
      h("i", { class: "est" + (s.activo ? " on" : "") })));
  }
  partes.servicios.replaceChildren(titulo("Servicios"), lista);
}

function pintarProcesos() {
  const p = S.procesos;
  const cuerpo = h("div", {});
  cuerpo.append(h("div", { class: "cabecera-proc" }, h("span", { texto: "PROGRAMA" }), h("span", { texto: "CPU" }), h("span", { texto: "MEMORIA" })));
  if (!p) cuerpo.append(h("div", { class: "suave", texto: "Cargando…" }));
  else for (const x of p.items) {
    const fila = h("div", { class: "proc", onclick: () => elegirProceso(x.nombre) },
      h("div", { class: "cols" }, h("span", { class: "nombre-largo", texto: x.nombre + (x.n > 1 ? " ×" + x.n : "") }),
        h("span", { class: "num", texto: x.cpu.toFixed(1) + " %" }), h("span", { class: "num", texto: fmtMem(x.ram) })),
      barra((S.orden === "ram" ? x.ram_pct : x.cpu) / 100, "ok"));
    if (S.procSel === x.nombre) fila.append(detalleProceso());
    cuerpo.append(fila);
  }
  const seg = h("div", { class: "segmento" },
    ...[["cpu", "CPU"], ["ram", "Memoria"]].map(([v, t]) => h("button", { class: S.orden === v ? "activo" : "", texto: t, onclick: () => { S.orden = v; refrescar(true); } })));
  partes.procesos.replaceChildren(
    h("div", { class: "seccion-titulo" }, h("h2", { texto: "Programas" }), h("span", { texto: "lo que más consume", style: "margin-right:12px" }), seg),
    h("div", { class: "tarjeta" }, cuerpo,
      p && p.grupos > 5 ? h("button", { class: "accion", style: "margin-top:8px", texto: S.abiertos ? "Ver menos" : "Ver todos (" + p.grupos + ")", onclick: () => { S.abiertos = !S.abiertos; refrescar(true); } }) : null));
}

function detalleProceso() {
  const d = S.procDet;
  const caja = h("div", { class: "detalle-proc", onclick: e => e.stopPropagation() });
  if (!d) return (caja.append(h("div", { class: "suave", texto: "Leyendo…" })), caja);
  caja.append(h("div", { class: "etiqueta", texto: "Ahora" }), h("ul", {}, ...(d.activo.length ? d.activo : ["Sin actividad."]).map(t => h("li", { texto: t }))));
  if (d.procesos.length) {
    caja.append(h("div", { class: "etiqueta", texto: "Procesos" }));
    for (const q of d.procesos.slice(0, 8)) {
      const io = q.lee != null || q.escribe != null ? " · lee " + fmtVelDisco(q.lee) + " · escribe " + fmtVelDisco(q.escribe) : "";
      caja.append(h("div", { class: "pid", texto: q.cmd + " — CPU " + q.cpu.toFixed(1) + " % · " + fmtMem(q.ram) + " · " + q.hilos + " hilos · activo " + fmtActivo(q.activo_seg) + io }));
    }
  }
  if (d.puede.length) caja.append(h("div", { class: "etiqueta", style: "margin-top:8px", texto: "Puede estar haciendo" }), h("ul", {}, ...d.puede.map(t => h("li", { texto: t }))));
  return caja;
}

// ------------------------------------------------------------ acciones

async function accionTorrent(hash, accion) {
  try {
    S.descargas = await invoke("accion_torrent", { hash, accion });
    pintarDescargas();
  } catch (e) {
    toast(String(e), "error");
  }
}

async function alternarAntena(id) {
  S.uso = null;
  S.usoError = null;
  S.antena = S.antena === id ? null : id;
  pintarInternet();
  if (S.antena) pedirUso();
}

async function pedirUso() {
  const id = S.antena;
  if (!id) return;
  try {
    const u = await invoke("uso_antena", { id });
    if (S.antena === id) { S.uso = u; S.usoError = null; pintarInternet(); }
  } catch (e) {
    if (S.antena === id) { S.usoError = String(e) || "No se pudo leer"; pintarInternet(); }
  }
}

function elegirProceso(nombre) {
  S.procSel = S.procSel === nombre ? null : nombre;
  S.procDet = null;
  pintarProcesos();
  if (S.procSel) refrescar(false);
}

// ------------------------------------------------------------ sondeo

export async function refrescar(todo) {
  if (!activo) return;
  try {
    const r = await invoke("refrescar", { args: { todo, orden: S.orden, abiertos: S.abiertos, proceso: S.procSel } });
    if (r.caducada) return acciones.sesionCaducada();
    if (r.procesos) { S.procesos = r.procesos; pintarProcesos(); }
    if (S.procSel) { if (r.detalle) S.procDet = r.detalle; pintarProcesos(); }
    if (r.servicios) { S.servicios = r.servicios; pintarServicios(); }
    if (r.admin) partes.admin.actualizar(r.admin);
    if (r.descargas) { S.descargas = r.descargas; pintarDescargas(); }
  } catch (e) {
    /* el estado de conexión lo avisa el sondeo de métricas */
  }
}

async function sondearRed() {
  if (!activo) return;
  try {
    const r = await invoke("red_internet");
    if (r) { S.red = r; pintarInternet(); }
  } catch (e) { /* el sondeo principal avisa si no hay conexión */ }
}

/** El Inicio se actualiza solo mientras está a la vista. */
export function iniciarSondeo() {
  detenerSondeo();
  activo = true;
  vuelta = 0;
  refrescar(true);
  sondearRed();
  relojes = [
    setInterval(() => { vuelta++; refrescar(vuelta % 2 === 0); }, 5000),
    setInterval(sondearRed, 2000),
    setInterval(() => S.antena && pedirUso(), 4000),
  ];
}

export function detenerSondeo() {
  activo = false;
  relojes.forEach(clearInterval);
  relojes = [];
}

export function recibirMetricas(m) {
  S.metricas = m;
  if (!raiz) return;
  pintarResumen();
  pintarIndicadores();
  pintarInternet();
  pintarDiscos();
}

export function reiniciarInicio(host) {
  detenerSondeo();
  Object.assign(S, { host, metricas: null, procesos: null, servicios: [], descargas: null, red: null, procSel: null, procDet: null, antena: null, uso: null, abiertos: false, orden: "cpu" });
}

/** Arma el Inicio una sola vez; después cada parte se vuelve a dibujar solo cuando llegan datos nuevos. */
export function montarInicio(contenedor, accionesExternas) {
  acciones = accionesExternas;
  raiz = h("div", { class: "columna" });
  partes.resumen = h("div", { class: "fichas-resumen" });
  partes.admin = crearAdmin(() => acciones.verAdmin());
  partes.indicadores = h("div", { class: "rejilla" });
  partes.internet = h("div", {});
  partes.discos = h("div", {});
  partes.descargas = h("div", {});
  partes.servicios = h("div", {});
  partes.procesos = h("div", {});
  raiz.append(partes.resumen, partes.admin.el, partes.indicadores, partes.internet, partes.discos, partes.descargas, partes.servicios, partes.procesos);
  contenedor.replaceChildren(raiz);
  pintarResumen(); pintarIndicadores(); pintarDiscos(); pintarServicios(); pintarProcesos();
}

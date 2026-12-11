import { $, BIO, TECLA, WINDOWS, escuchar, h, invoke, preguntar, rectDe, toast } from "./nucleo.js";
import { avisoLogin, iniciarLogin, limpiarClave } from "./login.js";
import { detenerSondeo, iniciarSondeo, montarInicio, recibirMetricas, refrescar, reiniciarInicio } from "./inicio.js";
import { fmtVelCorta, nivelDe, redondo } from "./formatos.js";

const SECCIONES = ["Inicio", "Sistema", "Medios", "IA", "Trades", "Ajustes"];
const E = { seccion: "Inicio", servicio: null, sesion: false, metricas: null };

// ------------------------------------------------------------ dónde van las vistas web

/** Le dice a la app dónde poner el visor del panel o del servicio (lo que mide el hueco de la interfaz). */
function colocar(destino, el) {
  const r = rectDe(el);
  if (r.w > 0 && r.h > 0) invoke("colocar", { destino, x: r.x, y: r.y, w: r.w, h: r.h }).catch(() => {});
}

let marco = 0;
function colocarTodo() {
  cancelAnimationFrame(marco);
  marco = requestAnimationFrame(() => {
    colocar("panel", $("#hueco-panel"));
    colocar("servicio", $("#hueco-servicio"));
  });
}
new ResizeObserver(colocarTodo).observe($("#contenido"));
window.addEventListener("resize", colocarTodo);

// ------------------------------------------------------------ secciones y servicios

function pintarNav() {
  document.querySelectorAll("#nav button").forEach(b => b.classList.toggle("activo", !E.servicio && b.dataset.sec === E.seccion));
}

function pintarMini() {
  const m = E.metricas;
  const caja = $("#mini");
  caja.classList.toggle("oculto", E.seccion === "Inicio" && !E.servicio);
  if (!m) return caja.replaceChildren();
  const dato = (n, v, nivel) => h("div", {}, h("span", { texto: n }), h("b", { class: nivel === "ok" ? "" : nivel, texto: v }));
  const discoMax = Math.max(-1, ...(m.discos || []).map(d => (d.activo == null ? -1 : d.activo)));
  caja.replaceChildren(
    dato("Temp", m.temp != null ? redondo(m.temp) + "°" : "–", m.temp != null ? nivelDe(m.temp, 65, 80) : "ok"),
    dato("CPU", m.cpu ? redondo(m.cpu.percent) + "%" : "–", m.cpu ? nivelDe(m.cpu.percent) : "ok"),
    dato("RAM", m.ram ? redondo(m.ram.percent) + "%" : "–", m.ram ? nivelDe(m.ram.percent, 70, 90) : "ok"),
    ...(m.red ? [dato("↓", fmtVelCorta(m.red.baja), "ok")] : []),
    ...(discoMax >= 0 ? [dato("Disco", redondo(discoMax) + "%", nivelDe(discoMax, 50, 85))] : [])
  );
}

async function irASeccion(s) {
  if (!E.sesion) return;
  if (E.servicio) await cerrarServicio(false);
  E.seccion = s;
  const inicio = s === "Inicio";
  $("#inicio").classList.toggle("oculto", !inicio);
  $("#hueco-panel").classList.toggle("oculto", inicio);
  pintarNav();
  pintarMini();
  if (inicio) {
    await invoke("mostrar_panel", { ver: false });
    iniciarSondeo();
  } else {
    detenerSondeo();
    colocar("panel", $("#hueco-panel"));
    await invoke("mostrar_panel", { ver: true });
    invoke("panel_ir_grupo", { grupo: s });
  }
}

async function abrirServicio(titulo, url) {
  $("#serv-titulo").textContent = titulo;
  $("#servicio").classList.remove("oculto");
  $("#inicio").classList.add("oculto");
  $("#hueco-panel").classList.add("oculto");
  E.servicio = { titulo, url };
  detenerSondeo();
  pintarNav();
  pintarMini();
  // El hueco ya tiene su tamaño: el visor del servicio nace en su sitio.
  await new Promise(r => requestAnimationFrame(r));
  colocar("servicio", $("#hueco-servicio"));
  try {
    await invoke("abrir_servicio", { titulo, url });
  } catch (e) {
    toast(String(e), "error");
    await cerrarServicio(true);
  }
}

async function cerrarServicio(volver) {
  if (!E.servicio) return;
  E.servicio = null;
  $("#servicio").classList.add("oculto");
  await invoke("cerrar_servicio");
  if (volver) await irASeccion(E.seccion);
}

async function controlar(grupo, tab) {
  await irASeccion(grupo);
  invoke("panel_ir_tab", { id: tab });
}

// ------------------------------------------------------------ sesión

async function sesionIniciada(s) {
  E.sesion = true;
  E.metricas = null;
  $("#host").textContent = s.host || "skyserver";
  reiniciarInicio(s.host);
  $("#login").classList.add("oculto");
  $("#shell").classList.remove("oculto");
  E.seccion = "Inicio";
  E.servicio = null;
  $("#servicio").classList.add("oculto");
  $("#hueco-panel").classList.add("oculto");
  $("#inicio").classList.remove("oculto");
  pintarNav();
  pintarMini();
  iniciarSondeo();
  invoke("metricas_ahora").then(m => alMetricas(m)).catch(() => {});
}

async function cerrarSesion(aviso) {
  if (!E.sesion) return;
  E.sesion = false;
  detenerSondeo();
  await invoke("cerrar_sesion").catch(() => {});
  E.servicio = null;
  $("#shell").classList.add("oculto");
  $("#login").classList.remove("oculto");
  limpiarClave();
  avisoLogin(aviso || "");
  $("#clave").focus();
}

function alMetricas(m) {
  E.metricas = m;
  recibirMetricas(m);
  pintarMini();
}

// ------------------------------------------------------------ arranque

async function arrancar() {
  montarInicio($("#inicio"), {
    abrirServicio,
    controlar,
    verAdmin: () => controlar("IA", "admin"),
    verDescargas: () => controlar("Medios", "qbittorrent"),
    sesionCaducada: () => cerrarSesion("Tu sesión caducó. Vuelve a entrar."),
  });
  document.querySelectorAll("#nav button").forEach(b => b.addEventListener("click", () => irASeccion(b.dataset.sec)));
  $("#salir").addEventListener("click", async () => {
    const r = await preguntar("¿Cerrar sesión?", "Tendrás que escribir la contraseña de nuevo.", [
      { texto: "Cancelar", valor: false },
      { texto: "Salir", valor: true, clase: "primario" },
    ]);
    if (r) cerrarSesion();
  });
  $("#pegar-magnet").addEventListener("click", () => invoke("torrent_pegar"));
  $("#serv-volver").addEventListener("click", () => cerrarServicio(true));
  $("#serv-recargar").addEventListener("click", () => invoke("servicio_recargar"));
  $("#serv-navegador").addEventListener("click", () => invoke("servicio_navegador"));

  // «Atrás» (Esc o ⌘[ / Ctrl+[): primero lo que haya abierto dentro del panel; si no hay nada, vuelve al Inicio.
  async function atras() {
    if (!E.sesion) return;
    if (E.servicio) return cerrarServicio(true);
    if (E.seccion === "Inicio") return;
    const atendido = await invoke("panel_atras").catch(() => false);
    if (!atendido) irASeccion("Inicio");
  }
  document.addEventListener("keydown", e => (e.key === "Escape" || (e.key === "[" && (WINDOWS ? e.ctrlKey : e.metaKey))) && atras());
  // Los atajos que muestra la barra lateral dependen del sistema.
  document.querySelectorAll("kbd").forEach(k => (k.textContent = k.textContent.replace("⌘", TECLA)));
  document.querySelectorAll("[data-bio]").forEach(b => (b.textContent = b.textContent.replace("Touch ID", BIO)));

  await escuchar("metricas", alMetricas);
  await escuchar("conexion", c => {
    $("#punto").classList.toggle("mal", !c.ok);
    $("#estado-texto").textContent = c.ok ? "En línea" : "Sin conexión";
  });
  await escuchar("sesion-caducada", () => cerrarSesion("Tu sesión caducó. Vuelve a entrar."));
  await escuchar("abrir-servicio", s => abrirServicio(s.titulo, s.url));
  await escuchar("aviso", a => toast(a.texto, a.tipo));
  await escuchar("ir", s => SECCIONES.includes(s) && irASeccion(s));
  await escuchar("menu", m => {
    if (m === "salir-sesion") cerrarSesion();
    else if (m === "recargar") (E.servicio ? invoke("servicio_recargar") : E.seccion === "Inicio" ? refrescar(true) : invoke("panel_recargar"));
    else if (m === "atras") atras();
  });
  await iniciarLogin(sesionIniciada);
}

arrancar().catch(e => {
  document.body.prepend(h("pre", { style: "color:#fb7185;padding:20px;user-select:text", texto: "Error al iniciar la interfaz: " + (e && e.stack ? e.stack : e) }));
});

// Utilidades comunes de la interfaz: llamar a la app (Rust), eventos, dibujar elementos, avisos y cuadros de confirmación.

/** Sistema donde corre la app: cambia solo el nombre del reconocimiento biométrico y la tecla de los atajos. */
export const WINDOWS = /Windows/.test(navigator.userAgent);
export const BIO = WINDOWS ? "Windows Hello" : "Touch ID";
export const TECLA = WINDOWS ? "Ctrl+" : "⌘";
export const $ = s => document.querySelector(s);

/** Llama a una orden de la app. Los errores llegan como texto en español. */
export function invoke(orden, args) {
  return window.__TAURI__.core.invoke(orden, args || {});
}

export function escuchar(evento, f) {
  return window.__TAURI__.event.listen(evento, e => f(e.payload));
}

/** Crea un elemento. Los textos se ponen como texto (nunca como HTML): lo que manda el servidor no puede inyectar código. */
export function h(tag, attrs, ...hijos) {
  const e = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs || {})) {
    if (v === false || v == null) continue;
    if (k === "class") e.className = v;
    else if (k.startsWith("on")) e.addEventListener(k.slice(2), v);
    else if (k === "texto") e.textContent = v;
    else e.setAttribute(k, v === true ? "" : v);
  }
  for (const c of hijos.flat()) if (c != null && c !== false) e.append(c.nodeType ? c : document.createTextNode(String(c)));
  return e;
}

export function icono(id) {
  const s = document.createElementNS("http://www.w3.org/2000/svg", "svg");
  s.setAttribute("viewBox", "0 0 24 24");
  const u = document.createElementNS("http://www.w3.org/2000/svg", "use");
  u.setAttribute("href", "#i-" + id);
  s.append(u);
  return s;
}

export function toast(texto, tipo) {
  const t = h("div", { class: "aviso-flotante " + (tipo || "info"), texto });
  $("#avisos").append(t);
  setTimeout(() => t.remove(), 7000);
}

/** Cuadro de confirmación: devuelve el valor del botón elegido (o null si se cierra). */
export function preguntar(titulo, texto, botones) {
  return new Promise(res => {
    $("#modal-titulo").textContent = titulo;
    $("#modal-texto").textContent = texto;
    const caja = $("#modal-botones");
    caja.replaceChildren();
    const cerrar = v => {
      $("#modal").classList.add("oculto");
      res(v);
    };
    for (const b of botones) caja.append(h("button", { class: "boton chico " + (b.clase || "ghost"), texto: b.texto, onclick: () => cerrar(b.valor) }));
    $("#modal").classList.remove("oculto");
  });
}

export function rectDe(el) {
  const r = el.getBoundingClientRect();
  return { x: r.left, y: r.top, w: r.width, h: r.height };
}

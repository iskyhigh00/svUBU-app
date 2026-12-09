import { h, icono, invoke, toast } from "./nucleo.js";
import { conFormato } from "./formatos.js";

const hora = ts => new Date(ts * 1000).toLocaleTimeString("es", { hour: "2-digit", minute: "2-digit" });

/** Tarjeta «skyadmin»: el admin del servidor (IA). Solo lee el servidor; lo que propone lo confirmas tú con un botón. */
export function crearAdmin(alVerCompleto) {
  let estado = null, pensando = false, abierto = false, pegado = true, firma = "";
  const raiz = h("div", { class: "tarjeta oculto" });
  const cab = h("div", { class: "admin-cab" });
  const motor = h("div", { class: "motor" });
  const chat = h("div", { class: "admin-chat" });
  const sugerencias = h("div", { class: "sugerencias" });
  const entrada = h("input", { placeholder: "Pregúntale al admin…", maxlength: "800" });
  const enviarBtn = h("button", { class: "boton primario chico", texto: "Enviar", onclick: () => enviar(entrada.value) });
  entrada.addEventListener("keydown", e => e.key === "Enter" && enviar(entrada.value));
  chat.addEventListener("scroll", () => (pegado = chat.scrollHeight - chat.scrollTop - chat.clientHeight < 120));
  raiz.append(cab, motor, chat, sugerencias, h("div", { class: "admin-entrada" }, entrada, enviarBtn));

  const recibir = e => {
    estado = e;
    pintar();
  };
  async function ejecutar(accion, ...args) {
    if (pensando && accion !== "admin_leidos") return;
    pensando = true;
    pintar();
    try {
      recibir(await invoke(accion, ...args));
    } catch (e) {
      toast(String(e), "error");
    } finally {
      pensando = false;
      pintar();
    }
  }
  function enviar(t) {
    t = (t || "").trim();
    if (!t || pensando) return;
    entrada.value = "";
    abierto = true;
    ejecutar("admin_preguntar", { texto: t });
  }

  function burbuja(mio, texto, meta, propuesta) {
    const b = h("div", { class: "burbuja" + (mio ? " mio" : "") }, conFormato(texto, h));
    if (propuesta) b.append(bloquePropuesta(propuesta));
    if (meta) b.append(h("small", { texto: meta }));
    return b;
  }
  function bloquePropuesta(p) {
    const caja = h("div", { class: "propuesta" }, h("b", { texto: p.texto }));
    if (p.motivo) caja.append(h("div", { class: "suave pequeno", texto: p.motivo }));
    if (p.estado === "pendiente") {
      caja.append(
        h(
          "div",
          { class: "botones" },
          h("button", { class: "boton chico " + (p.peligro ? "boton-peligro" : "primario"), texto: p.peligro ? "Borrar definitivamente" : "Confirmar", disabled: pensando, onclick: () => ejecutar("admin_decidir", { id: p.id, que: "confirmar" }) }),
          h("button", { class: "boton chico ghost", texto: "Cancelar", disabled: pensando, onclick: () => ejecutar("admin_decidir", { id: p.id, que: "cancelar" }) })
        ),
        h("div", { class: "suave pequeno", texto: "No se hace nada hasta que confirmes." })
      );
    } else {
      const e = { confirmada: "Hecho", cancelada: "Cancelada", error: "No se pudo" }[p.estado] || p.estado;
      caja.append(h("div", { class: "suave pequeno", texto: e + (p.resultado ? " · " + p.resultado : "") }));
    }
    return caja;
  }

  function pintar() {
    if (!estado) return;
    raiz.classList.remove("oculto");
    const items = [...(estado.mensajes || []).map(m => ({ ...m, rol: "admin" })), ...(estado.chat || []).filter(c => c.rol)]
      .map((v, i) => ({ v, i }))
      .sort((a, b) => a.v.ts - b.v.ts || a.i - b.i)
      .map(x => x.v);
    const visibles = abierto ? items : items.slice(-2);
    const ultimo = items[items.length - 1];
    const sug = ultimo && ultimo.rol === "admin" ? ultimo.sugerencias || [] : items.length === 0 ? ["¿Cómo está todo?", "¿Qué descargas hay en proceso?"] : [];
    const nueva = JSON.stringify([estado.no_leidos, estado.ia, estado.activo, estado.modelo, estado.ultimo_motor, visibles, pensando, abierto]);
    if (nueva === firma) return;
    firma = nueva;

    cab.replaceChildren(
      h("div", { class: "logo" }, icono("ia")),
      h("div", { class: "relleno" }, h("strong", { texto: "skyadmin" }), estado.no_leidos > 0 && !abierto ? h("span", { class: "insignia", texto: String(estado.no_leidos) }) : null,
        h("div", { class: "suave pequeno", texto: estado.ia && estado.activo ? "Tu administrador del servidor" : "IA apagada: solo avisos" })),
      h("button", { class: "boton ghost chico", texto: "Revisar", disabled: pensando, onclick: () => ejecutar("admin_revisar") }),
      h("button", { class: "boton ghost chico", texto: "Limpiar", disabled: pensando, onclick: () => ejecutar("admin_limpiar") }),
      h("button", { class: "boton ghost chico", texto: "Ver completo", onclick: alVerCompleto }),
      h("button", { class: "boton ghost chico", texto: abierto ? "Cerrar" : "Abrir", onclick: () => {
        abierto = !abierto;
        firma = "";
        pintar();
        if (abierto) ejecutar("admin_leidos");
      } })
    );
    motor.classList.toggle("oculto", !(estado.ia && estado.activo));
    motor.textContent = "Motor: " + (estado.ultimo_motor || (estado.modelo === "gratis" ? "rotando entre IA gratis" : estado.modelo || "IA")) + (estado.modelo === "gratis" ? " · rotación gratis" : "");
    chat.classList.toggle("abierto", abierto);
    const filas = [];
    if (!items.length) filas.push(burbuja(false, "Hola, soy **skyadmin**. Miro el servidor por ti: discos, descargas, servicios, la IA… Pregúntame lo que quieras o dime «revisa todo».", ""));
    for (const x of visibles) {
      const meta = [x.ts > 0 ? hora(x.ts) : "", x.tipo === "aviso" ? "⚠ aviso" : x.tipo === "resumen" ? "☀ resumen" : "", x.modelo].filter(Boolean).join(" · ");
      filas.push(burbuja(x.rol === "yo", x.texto, meta, x.propuesta));
    }
    if (pensando) filas.push(burbuja(false, "Mirando el estado del servidor y pensando…", ""));
    chat.replaceChildren(...filas);
    if (pegado) chat.scrollTop = chat.scrollHeight;
    sugerencias.replaceChildren(...(pensando ? [] : sug.slice(0, 3)).map(s => h("button", { type: "button", texto: s, onclick: () => enviar(s) })));
    entrada.disabled = pensando;
    enviarBtn.disabled = pensando;
  }
  return { el: raiz, actualizar: e => !pensando && recibir(e) };
}

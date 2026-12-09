import { $, BIO, h, invoke, preguntar, toast } from "./nucleo.js";

let alEntrar = () => {};
let ultimaFirma = "";
let buscando = false;

/** Pantalla de acceso: dirección (con búsqueda automática del servidor), contraseña y Touch ID / Windows Hello. */
export async function iniciarLogin(cuandoEntra) {
  alEntrar = cuandoEntra;
  const prefs = await invoke("preferencias");
  $("#direccion").value = prefs.direccion || "";
  llenarRecientes(prefs.recientes);
  $("#form-login").addEventListener("submit", e => {
    e.preventDefault();
    entrar($("#direccion").value, $("#clave").value);
  });
  $("#buscar").addEventListener("click", () => buscar(true));
  $("#ver-clave").addEventListener("click", () => {
    const c = $("#clave");
    const ver = c.type === "password";
    c.type = ver ? "text" : "password";
    $("#ver-clave").textContent = ver ? "Ocultar" : "Ver";
  });
  $("#huella").addEventListener("click", entrarConHuella);
  $("#huella-quitar").addEventListener("click", async () => {
    await invoke("huella_olvidar");
    await mostrarHuella();
    toast(BIO + " desactivado.", "info");
  });
  await mostrarHuella();
  // El entorno cambia al conectarse a otra red: se vuelve a buscar el servidor (solo si el acceso está a la vista).
  setInterval(vigilarRed, 4000);
  vigilarRed();
}

function llenarRecientes(lista) {
  $("#recientes").replaceChildren(...(lista || []).map(d => h("option", { value: d })));
}

async function vigilarRed() {
  if ($("#login").classList.contains("oculto")) return;
  try {
    const e = await invoke("entorno");
    $("#entorno").textContent = e.etiqueta;
    const firma = e.etiqueta + "|" + e.redes.join(",");
    if (firma !== ultimaFirma) {
      const primera = ultimaFirma === "";
      ultimaFirma = firma;
      // Primera vez: solo si no hay una dirección guardada. Al cambiar de red: siempre.
      if (!primera || !$("#direccion").value.trim()) buscar(false);
    }
  } catch (e) {
    /* sin datos de red: no pasa nada */
  }
}

async function buscar(manual) {
  if (buscando) return;
  buscando = true;
  const msg = $("#buscando");
  msg.classList.remove("oculto");
  msg.textContent = "Buscando el servidor en la red…";
  $("#buscar").disabled = true;
  try {
    const halladas = await invoke("buscar_servidor");
    const caja = $("#encontrados");
    caja.replaceChildren();
    if (halladas.length) {
      msg.textContent = halladas.length === 1 ? "Servidor encontrado:" : "Servidores encontrados:";
      for (const d of halladas) caja.append(h("button", { type: "button", class: "ficha", texto: d, onclick: () => ($("#direccion").value = d) }));
      caja.classList.remove("oculto");
      // Si el campo está vacío (o la dirección guardada no está entre las halladas y solo hay un servidor), se rellena sola.
      const actual = $("#direccion").value.trim();
      if (!actual || (halladas.length === 1 && !halladas.includes(actual))) $("#direccion").value = halladas[0];
    } else {
      caja.classList.add("oculto");
      msg.textContent = manual ? "No se encontró el servidor en esta red. Escribe su dirección." : "";
      if (!manual) msg.classList.add("oculto");
    }
  } catch (e) {
    msg.textContent = String(e);
  } finally {
    buscando = false;
    $("#buscar").disabled = false;
  }
}

async function mostrarHuella() {
  const est = await invoke("huella_estado");
  const prefs = await invoke("preferencias");
  const activa = est.disponible && est.activada && prefs.huella;
  $("#huella").classList.toggle("oculto", !activa);
  $("#huella-quitar").classList.toggle("oculto", !activa);
}

async function entrarConHuella() {
  $("#error-login").textContent = "";
  try {
    const clave = await invoke("huella_entrar");
    if (clave) await entrar($("#direccion").value, clave, true);
  } catch (e) {
    $("#error-login").textContent = String(e);
    await mostrarHuella();
  }
}

export function avisoLogin(texto) {
  $("#error-login").textContent = texto || "";
}

export function limpiarClave() {
  $("#clave").value = "";
  $("#clave").type = "password";
  $("#ver-clave").textContent = "Ver";
}

async function entrar(direccion, clave, conHuella) {
  const err = $("#error-login");
  err.textContent = "";
  if (!direccion.trim()) return (err.textContent = "Escribe la dirección del servidor.");
  if (!clave) return (err.textContent = "Escribe la contraseña.");
  const boton = $("#entrar");
  boton.disabled = true;
  boton.textContent = "Entrando…";
  try {
    const s = await invoke("iniciar_sesion", { direccion, clave });
    limpiarClave();
    await alEntrar(s);
    // Justo después de entrar con la contraseña se ofrece Touch ID (solo si el equipo lo permite y aún no está activado).
    if (s.ofrecer_huella && !conHuella) {
      const r = await preguntar("¿Entrar con " + BIO + "?", "La contraseña se guarda en el almacén seguro del sistema y solo se abre con " + BIO + ".", [
        { texto: "Ahora no", valor: false },
        { texto: "Activar", valor: true, clase: "primario" },
      ]);
      if (r) {
        try {
          await invoke("huella_activar", { clave });
          toast(BIO + " activado.", "ok");
        } catch (e) {
          toast(String(e), "error");
        }
      }
    }
  } catch (e) {
    err.textContent = String(e);
  } finally {
    boton.disabled = false;
    boton.textContent = "Entrar";
  }
}

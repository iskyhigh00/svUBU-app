// Puente entre el panel del servidor y la app de escritorio. Lleva el mismo nombre que en la app Android
// («AndroidApp») para que el panel use las mismas rutas de código: abrir servicios dentro de la app, copiar y pegar,
// avisos del sistema y volver al acceso cuando caduca la sesión. Solo se instala en el propio panel (mismo origen).
(function () {
  var base = "__BASE__";
  if (window.AndroidApp || location.origin !== base) return;
  var inv = function (orden, args) {
    try {
      return window.__TAURI_INTERNALS__.invoke(orden, args || {});
    } catch (e) {
      return Promise.resolve(null);
    }
  };
  var version = 0;
  // La versión publicada de la app Android no aplica aquí: se entrega la misma para que el panel no ofrezca «actualizar».
  try {
    fetch("/api/app/version", { credentials: "same-origin" })
      .then(function (r) { return r.json(); })
      .then(function (v) { version = Number(v && v.version) || 0; })
      .catch(function () {});
  } catch (e) {}
  window.AndroidApp = {
    plataforma: function () { return "escritorio"; },
    abrir: function (url, titulo) { inv("puente_abrir", { url: String(url), titulo: String(titulo || "") }); },
    navegador: function (url) { inv("puente_navegador", { url: String(url) }); },
    pegar: function () { return inv("puente_pegar").then(function (t) { return t || ""; }); },
    copiar: function (texto) { inv("puente_copiar", { texto: String(texto) }); },
    notificar: function (titulo, texto) { inv("puente_notificar", { titulo: String(titulo), texto: String(texto || "") }); },
    sesionCaducada: function () { inv("puente_sesion_caducada"); },
    versionApp: function () { return version; },
    estadoActualizacion: function () { return ""; },
    actualizarApp: function () {},
    version: function () { return "__VERSION__"; }
  };
})();

# skyserver para escritorio (Rust + Tauri)

App de escritorio para el panel del servidor. Paridad con la app Android (Kotlin) y algunas extras.
macOS y Windows comparten el núcleo y casi toda la app; lo propio de cada sistema está aislado (ver abajo).

## Estructura
- `nucleo/` (`svubu-nucleo`): sin interfaz. API del servidor, modelos, descubrimiento en la red local,
  avisos, torrents/magnet, formatos. Sus pruebas leen los JSON de contrato de `android/app/src/test/resources/contrato/`,
  así que si el servidor o la app Kotlin cambian el contrato, fallan aquí también.
- `app/` (`svubu-escritorio`): Tauri 2. Interfaz local en `app/ui/` (login, Inicio nativo, servicios) y el
  panel web real cargado en un webview hijo, con la sesión inyectada y un puente `window.AndroidApp`
  (`app/src/puente.js`) que reemplaza al de Android.

## Funciones
Login con búsqueda automática del servidor, Inicio (métricas, internet por antena, discos, descargas, servicios,
procesos), panel web completo, Jellyfin/qBittorrent con inicio de sesión automático, bandeja con temperatura/CPU,
avisos nativos, `magnet:` y archivos `.torrent` (menú, arrastrar, abrir con), skyadmin, Touch ID (Mac) o Windows Hello (Windows).

## Lo propio de cada sistema
| | macOS | Windows |
|---|---|---|
| Reconocimiento | Touch ID (`LAContext`) + Llavero | Windows Hello (`UserConsentVerifier`) + Administrador de credenciales |
| Menú | barra de menús del Mac | barra dentro de la ventana (Archivo/Ver/Ventana), Ctrl+Q sale |
| Bandeja | texto «45° 12%» junto al icono | icono de color; los datos van en el texto emergente |
| `magnet:` / `.torrent` | `Info.plist` + evento `Opened` | `tauri.windows.conf.json` (esquema `magnet`, registrado por el instalador) + argumentos |
| Instalador | `.dmg` | NSIS `.exe` por usuario (necesita WebView2, que Windows 10/11 ya trae) |

## Actualizaciones
- El panel web se carga en vivo desde el servidor: se actualiza solo cuando actualizas el servidor.
- La app (pantalla de acceso, Inicio, bandeja…) se actualiza sola: revisa al abrir y cada 6 h un `latest.json` firmado
  (release `escritorio-actualizacion` de `svUBU-app`), pregunta con un cuadro nativo e instala. También en el menú: «Buscar actualizaciones…».
- Cada compilación del workflow sube de versión (`0.1.N`). La clave de firma se crea una vez y vive en la caché privada de Actions
  (`clave-tauri-v1`); si se borra, hay que reinstalar a mano una vez. La clave pública está en `tauri.conf.json` solo para desarrollo:
  el workflow pone la real con `TAURI_CONFIG`.

## Desarrollo
```
cd escritorio
cargo test -p svubu-nucleo
cd app && cargo tauri dev          # requiere: cargo install tauri-cli --version "^2"
cargo tauri build --bundles dmg    # solo en macOS
cargo tauri build --bundles nsis   # solo en Windows
```
Prueba contra un servidor real: `SVUBU_URL=... SVUBU_CLAVE=... cargo test -p svubu-nucleo --test vivo -- --ignored`.

## Estado de verificación
Probado en Linux (pruebas del núcleo, servidor real, app real bajo Xvfb/WebKitGTK; compila para `aarch64-apple-darwin`).
También compila para `x86_64-pc-windows-msvc`.
No probado en un Mac ni en un Windows real: Touch ID / Windows Hello, WKWebView / WebView2, notificaciones, registro de `magnet:` y los instaladores (los compila el workflow `escritorio.yml`).

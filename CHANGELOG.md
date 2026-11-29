# Changelog

Todos los cambios notables de **Ext2Drive** (`com.laralnet.ext2drive`) se documentan en este archivo siguiendo [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/) y [Conventional Commits v1.0.0](https://www.conventionalcommits.org/en/v1.0.0/).

## [1.0.2] - 2026-11-29

### 🔒 Seguridad y Entornos
- **Restricción del Modo Demo**: El Modo Demo y las tarjetas SD simuladas ahora solo están disponibles en compilaciones `debug` ejecutadas sobre un emulador Android (`Development · Emulador`). En dispositivos físicos (`Staging` en debug o `Producción` en release) y en cualquier APK release queda completamente deshabilitado y oculto en la interfaz.
- **Indicador de entorno**: La pantalla *Acerca de* muestra el entorno activo (`Producción`, `Staging` o `Development · Emulador`).

## [1.0.1] - 2026-11-29

### 🛡️ Mejorado
- **Protección del botón Atrás del sistema**: navegar hacia atrás sube jerárquicamente entre subcarpetas del Explorador, vuelve desde subpantallas (*Acerca de* → *Ajustes*, *Reglas*/*Logs* → *Inicio*), y en *Inicio* requiere pulsar Atrás **dos veces en 2 segundos** mostrando un aviso claro (indicando además si hay un backup activo en segundo plano) antes de cerrar la app.

## [1.0.0] - 2026-11-29

### ✨ Añadido
- **Respaldo inteligente hacia Google Drive API v3** por subida resumible (`uploadType=resumable`) en streaming para fotos RAW y vídeo 4K/360°.
- **Detección automática de procedencia de cámara** por carpetas y archivos característicos:
  - `nikon` (Nikon Z50II `100NCZ50`, `.NEF`, `.NRW`)
  - `gopro` (GoPro HERO 9 Black `100GOPRO`, `GX*.MP4`, `.LRV`)
  - `insta360` (Insta360 X4 `Camera01`, `.insv`, `.insp`)
  - Más DJI, Sony, Canon, Fujifilm y editor completo de reglas personalizadas.
- **Diálogo de origen desconocido** cuando no coincide ninguna regla, con opción de recordar como regla nueva.
- **Deduplicación y resolución de conflictos estilo FileZilla**: omite archivos idénticos ya subidos y, ante archivos modificados, permite *Sobreescribir*, *Omitir*, *Renombrar* o aplicar reglas durante toda la sesión (*siempre*, *si es más reciente*, *si cambia el tamaño*).
- **Selección total o parcial**: respaldo completo en un toque o selección de carpetas y archivos individuales desde el Explorador.
- **Ejecución en segundo plano (`ForegroundService`) y telemetría en vivo**: anillo radial, porcentaje, MB/GB subidos, velocidad (`MB/s`), ETA, notificación persistente con botón **Abortar** y control seguro de desconexión USB/SD.
- **Configuración completa y accesibilidad**: selector de cuenta Google Drive, carpeta destino en Drive, política *Solo Wi-Fi* o *Wi-Fi y datos*, modo *Manual* o *Automático*, tema Claro/Oscuro/Auto, 4 escalas de texto y diseño adaptativo Smartphone/Tablet.
- **Actualizador automático desde GitHub Releases**: comprobación configurable (manual, al abrir, diaria, semanal), descarga opcional solo por Wi-Fi e instalación segura con `FileProvider`.
- **Guía de usuario en GitHub Pages (`https://laralbir.github.io/ext2drive/`)** enlazada desde la app y `/README.md`, documentación SDD en `/docs` y guías HTML en `/guides`.
- **Script de despliegue USB y Wi-Fi** (`scripts/deploy-device.sh`) y pipelines GitHub Actions (`ci.yml`, `release.yml`, `pages.yml`).
- **Licencia Open Source Apache 2.0** y pantalla *Acerca de* con versión y catálogo completo de librerías de terceros.

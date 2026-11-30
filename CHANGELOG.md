# Changelog

Todos los cambios notables de **Ext2Drive** (`com.laralnet.ext2drive`) se documentan en este archivo siguiendo [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/) y [Conventional Commits v1.0.0](https://www.conventionalcommits.org/en/v1.0.0/).

## [1.0.6] - 2026-11-30

### ✨ Añadido
- **Navegador de carpetas existentes en Google Drive**: El selector de *Carpeta base en Drive* en Ajustes ahora permite navegar jerárquicamente por cualquier carpeta existente de *Mi unidad* y unidades compartidas (`supportsAllDrives=true` + paginación completa + migas de pan), elegir cualquier carpeta abierta o subcarpeta con un toque y crear nuevas subcarpetas sin ofrecer nunca opciones de borrado.
- **Permiso completo no destructivo de Google Drive**: Actualización del alcance OAuth a `https://www.googleapis.com/auth/drive` para poder listar, seleccionar y subir copias a carpetas preexistentes (sin usar nunca operaciones de borrado ni papelera).

### 🎨 Mejorado
- **Barra lateral compacta en modo horizontal**: Sustituido `NavigationRail` ancho por `CompactNavigationRail` (`64 dp` en móvil apaisado / `72 dp` en tablet) eliminando los márgenes dobles de ventana para aprovechar todo el ancho útil de la pantalla.

## [1.0.5] - 2026-11-30

### 🐛 Corregido
- **Contador de ficheros por subir y ETA al omitir archivos**: Cuando se omiten archivos modificados o repetidos durante el backup, se descuentan en vivo del total pendiente (`subidos / a subir`), se indica cuántos han sido omitidos en la cabecera de la cola y se actualiza inmediatamente el total de bytes para el cálculo de tiempo restante.

### 🎨 Mejorado
- **Telemetría fija y compacta en la vista de Backup**: El porcentaje, *Transferido*, *Velocidad*, *Tiempo restante*, indicador de paralelismo y botón *Abortar* quedan fijados arriba en una tarjeta compacta (anillo reducido a la izquierda y métricas apiladas a la derecha), haciendo que **solo haga scroll la cola de archivos**.

## [1.0.4] - 2026-11-30

### 🚀 Añadido y Mejorado
- **Subida múltiple simultánea configurable**: Selector en *Ajustes → Subida simultánea de archivos* (`1`, `2`, `3`, `4` o `6` archivos en paralelo; `3` por defecto) con pool de workers en `BackupEngine`, `OkHttp` optimizado (`maxRequestsPerHost = 12`, buffer de 256 KB), SQLite en modo WAL e indicador en vivo de transferencias paralelas en *Inicio*, *Backup* (fijando los archivos activos arriba) y notificación.
- **Abortado instantáneo con diálogo de confirmación**: Al pulsar *Abortar Backup* o *Cancelar*, se solicita confirmación antes de detener la operación y la cancelación cierra al instante las peticiones HTTP activas en curso, el stream de lectura y el escaneo sin esperas.

### 🎨 Diseño
- **Nuevo icono de la aplicación y splash**: Mantiene la tarjeta SD y la nube con flecha de subida eliminando el fondo circular azul en favor de un lienzo claro minimalista de alto contraste.

## [1.0.3] - 2026-11-30

### 🐛 Corregido
- **Creación de carpetas en Google Drive**: Se fuerza la serialización explícita de `mimeType = "application/vnd.google-apps.folder"` al crear la carpeta destino en Google Drive (hasta ahora `kotlinx.serialization` omitía el valor por defecto y Drive creaba un archivo vacío en lugar de una carpeta).
- **Refresco silencioso de sesión OAuth y diagnóstico visible**: Si el token de Google Drive caduca o se reinicia la app, el cliente solicita automáticamente un nuevo token en segundo plano y reintenta ante `HTTP 401`, mostrando además el progreso y cualquier error real dentro del diálogo de carpetas de Ajustes.

### ✨ Añadido
- **Progreso real y porcentaje al analizar carpetas**: El recorrido de carpetas externas (SAF y backups) muestra en tiempo real el porcentaje (`0%–100%`), barra de progreso, ruta actual analizada, archivos encontrados y volumen acumulado en Inicio, Explorador, Backup y la notificación en segundo plano.
- **Detección automática de almacenamiento externo (USB OTG / SD)**: Al conectar una tarjeta SD o unidad USB OTG se detecta dinámicamente el volumen montado y se pregunta al usuario si desea seleccionarlo para analizarlo y respaldarlo, abriendo el selector de Android directamente sobre esa unidad.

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

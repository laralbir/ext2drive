# 📋 02 — Especificación Funcional y No Funcional (SDD)

> [!IMPORTANT]
> Este documento actúa como contrato de especificación (**Spec-Driven Development**). Toda la lógica de dominio y las pruebas unitarias TDD se derivan directamente de los códigos `RF-*` y `RNF-*` definidos aquí.

---

## ✅ Matriz de Requisitos Funcionales

| ID | Título | Descripción detallada |
| :--- | :--- | :--- |
| **RF-01** | **Acceso a almacenamiento externo** | La app permite seleccionar unidades externas (tarjetas SD / USB OTG) mediante Storage Access Framework (SAF) y detectar volúmenes removibles conectados al dispositivo. Incluye un modo demostración con tarjetas simuladas para pruebas sin hardware. |
| **RF-02** | **Selector de cuenta Google Drive** | El usuario puede vincular, cambiar o desconectar la cuenta de Google sobre la que se realizarán los respaldos, mostrando nombre y correo electrónico activo. |
| **RF-03** | **Selección de carpeta raíz en Drive** | El usuario puede navegar por sus carpetas en Google Drive, crear una nueva carpeta raíz y fijar el destino base de los respaldos. |
| **RF-04** | **Política de red (Wi-Fi / Datos)** | Configurable entre *Solo Wi-Fi* o *Wi-Fi y datos móviles*. Si la red actual incumple la política, el respaldo se bloquea/avisa antes de consumir datos. |
| **RF-05** | **Modo automático o manual** | Configurable entre *Manual* (el usuario pulsa "Hacer Backup") o *Automático* (al conectar un almacenamiento externo autorizado se inicia o propone inmediatamente el flujo de respaldo). |
| **RF-06** | **Detección de procedencia de cámara** | Analiza rutas de carpetas, archivos característicos y extensiones para deducir el origen (`nikon`, `gopro`, `insta360`, `dji`, `sony`, `canon`, `fujifilm`, etc.) y guardar en `<carpeta_base>/<origen>`. |
| **RF-07** | **Pregunta ante origen desconocido y reglas personalizables** | Si no reconoce la procedencia, pregunta al usuario en qué subcarpeta guardar el backup (permitiendo opcionalmente guardar esa ruta como nueva regla). El usuario puede listar, activar, editar, crear y borrar reglas de directorios. |
| **RF-08** | **Selección total o parcial** | Permite iniciar respaldo de **todo** el almacenamiento externo o abrir el explorador para seleccionar carpetas o archivos concretos. |
| **RF-09** | **Detección de archivos ya subidos (deduplicación)** | Omite automáticamente los archivos ya respaldados cuando coinciden tamaño y fecha/checksum respecto al índice local y los metadatos de Google Drive. |
| **RF-10** | **Resolución de conflictos estilo FileZilla** | Si un archivo ya existe en destino pero ha cambiado en el almacenamiento externo, pausa ese ítem y pregunta: *Sobreescribir*, *Omitir*, *Renombrar*, con modificadores de sesión (*Sobreescribir siempre durante este backup*, *Sobreescribir si es más reciente*, *Sobreescribir si cambia el tamaño*, *Omitir siempre*). |
| **RF-11** | **Progreso y telemetría en vivo + notificaciones** | Muestra porcentaje global y por archivo, MB/GB subidos sobre el total, velocidad de subida (`KB/s`, `MB/s`) y tiempo estimado restante (`ETA`), tanto en la UI como en la notificación persistente. |
| **RF-12** | **Segundo plano y opción de abortar** | Ejecuta las transferencias dentro de un `ForegroundService` (`dataSync`) para que Android no las interrumpa al minimizar la app, con botón **Abortar** en pantalla y en la notificación. |
| **RF-13** | **Control de desconexión externa** | Detecta eventos de expulsión USB/SD y errores `IOException` en lectura de origen; detiene la operación de forma limpia, evita archivos corruptos y muestra un error claro y accionable. |
| **RF-14** | **Manejador robusto de errores y log** | Captura y clasifica errores de red, cuota Drive, autenticación, permisos y hardware; guarda un registro cronológico consultable, filtrable y exportable de eventos y errores. |
| **RF-15** | **Versión y librerías de terceros** | Muestra la versión (`v1.0.0`), build, dominio (`ext2drive.laralnet.com`), licencia Apache 2.0 y el listado completo de dependencias open source. |
| **RF-16** | **Actualizador automático desde GitHub** | Comprueba versiones nuevas en GitHub Releases (`laralbir/ext2drive`) de forma configurable (Manual, Al abrir, Diaria, Semanal), permite descarga automática opcional solo por Wi-Fi y lanza la instalación segura vía `FileProvider`. |

---

## 🛡️ Requisitos No Funcionales

| ID | Categoría | Requisito |
| :--- | :--- | :--- |
| **RNF-01** | **Nativo Android** | Kotlin + Jetpack Compose + Material 3 personalizado, `minSdk = 26` (Android 8.0) hasta `targetSdk = 36`. |
| **RNF-02** | **Temas y accesibilidad** | Tema Claro, Tema Oscuro y Seguimiento del sistema; 4 niveles de tamaño de fuente configurables. |
| **RNF-03** | **Adaptabilidad** | Diseño responsive para Smartphone (`< 600dp`) y Tablet (`>= 600dp`) con `NavigationRail` y paneles dobles. |
| **RNF-04** | **Seguridad de credenciales** | Uso de `androidx.security` / OAuth oficial de Google (`drive.file` scope mínimo necesario); sin servidores intermedios propios. |
| **RNF-05** | **Open Source y trazabilidad** | Todo el código y dependencias bajo licencias OSI compatibles; APK de release firmada y verificable con `apksigner`. |
| **RNF-06** | **Rendimiento en streaming** | Subida resumible por bloques (`chunks`) sin cargar archivos de vídeo 4K/360° completos en memoria RAM. |

---

## 🔄 Máquina de Estados del Motor de Backup

```mermaid
stateDiagram-v2
    [*] --> Idle
    Idle --> CheckingPolicy : Iniciar backup
    CheckingPolicy --> Error : Red no permitida / Sin cuenta
    CheckingPolicy --> Scanning : Política válida
    Scanning --> AwaitingOrigin : Origen desconocido
    AwaitingOrigin --> Planning : Carpeta elegida
    AwaitingOrigin --> Aborted : Usuario cancela
    Scanning --> Planning : Cámara detectada
    Planning --> Completed : 0 archivos pendientes
    Planning --> Uploading : Hay archivos por subir
    Uploading --> AwaitingConflict : Archivo modificado detectado
    AwaitingConflict --> Uploading : Decisión FileZilla aplicada
    AwaitingConflict --> Aborted : Usuario cancela
    Uploading --> Aborted : Usuario pulsa Abortar
    Uploading --> Error : Desconexión SD / Error fatal
    Uploading --> Completed : Cola finalizada
    Completed --> Idle : Nuevo backup
    Aborted --> Idle : Reiniciar
    Error --> Idle : Reintentar / Cerrar
```

---

## 🧪 Criterios de Aceptación Verificables (Gherkin)

```gherkin
Escenario: Detección automática de Nikon Z50II y deduplicación
  Dado una tarjeta SD con la carpeta "DCIM/100NCZ50" y 5 fotos .NEF
  Cuando el usuario inicia un backup completo hacia "Backups"
  Entonces Ext2Drive identifica el origen como "nikon"
  Y sube las 5 fotos a "Backups/nikon"
  Cuando el usuario vuelve a ejecutar el backup sin modificar la tarjeta
  Entonces se omiten las 5 fotos (0 subidas redundantes)

Escenario: Archivo modificado con resolución estilo FileZilla
  Dado que "GX010042.MP4" ya existe en Google Drive con tamaño 120 MB
  Y en la tarjeta GoPro el archivo "GX010042.MP4" ahora pesa 145 MB
  Cuando comienza el backup
  Entonces la app solicita decisión al usuario (Sobreescribir, Omitir, Renombrar)
  Y si marca "Sobreescribir siempre durante este backup", los siguientes conflictos se sobreescriben sin preguntar
```

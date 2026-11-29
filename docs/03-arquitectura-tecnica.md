# 🏗️ 03 — Arquitectura Técnica

## 🧱 Arquitectura en Capas (Clean Architecture Pragmática)

Ext2Drive separa estrictamente las reglas de negocio puras (100% testables en JVM sin emulador) de los detalles de plataforma Android (SAF, SQLite, OkHttp, ForegroundService, Compose).

```mermaid
flowchart TB
    subgraph UI["🎨 Capa UI (Jetpack Compose + ViewModels)"]
        U1["Home / Explorer / Backup"]
        U2["Rules / Logs / Settings / About"]
        U3["Theme + FontScale + Adaptive Navigation"]
    end

    subgraph SERVICE["⚙️ Capa Servicio (Android Background)"]
        S1["BackupForegroundService (dataSync)"]
        S2["BackupNotificationManager"]
        S3["ExternalStorageReceiver"]
    end

    subgraph DOMAIN["🧠 Capa Dominio (Kotlin Puro - TDD)"]
        D1["BackupEngine & BackupPlanner"]
        D2["CameraDetector & ConflictResolver"]
        D3["TransferTelemetryCalculator & BackupErrorHandler"]
        D4["Interfaces: StorageRepository, DriveClient, Stores"]
    end

    subgraph DATA["💾 Capa Data (Implementaciones Concretas)"]
        DA1["SafExternalStorageRepository + SimulatedStorageRepository"]
        DA2["GoogleDriveRestClient (OkHttp v3 Resumable) + SimulatedDriveClient"]
        DA3["Ext2DriveDatabaseHelper (SQLite) + SettingsDataStore"]
        DA4["GoogleAuthManager + NetworkMonitor"]
    end

    UI --> DOMAIN
    UI --> SERVICE
    SERVICE --> DOMAIN
    DATA -.->|implementa| DOMAIN
```

---

## 🔄 Secuencia de Subida Resumible a Google Drive API v3

Para soportar archivos grandes de cámaras de acción (GoPro `.MP4`) o vídeo 360° (Insta360 `.insv`) sin agotar la memoria RAM, el cliente HTTP realiza **subida resumible por bloques (`uploadType=resumable`)**.

```mermaid
sequenceDiagram
    autonumber
    participant UI as 📱 UI / Notificación
    participant Eng as 🧠 BackupEngine
    participant SAF as 💾 SAF InputStream
    participant API as ☁️ Google Drive API v3

    Eng->>API: POST/PATCH /upload/drive/v3/files?uploadType=resumable (metadatos JSON)
    API-->>Eng: 200 OK + Header Location (uploadSessionUri)
    loop Por cada bloque en streaming
        Eng->>SAF: Leer buffer (64 KB)
        SAF-->>Eng: Bytes leídos (detecta IOException si se extrae SD)
        Eng->>API: PUT uploadSessionUri (Content-Range)
        Eng-->>UI: Actualizar %, MB/s y ETA
    end
    API-->>Eng: 200 OK / 201 Created (FileMetadata con id y md5Checksum)
    Eng->>Eng: Registrar en SQLite UploadedFileStore
```

> [!TIP]
> Si se elige **Sobreescribir** un archivo existente en Google Drive, se utiliza `PATCH /upload/drive/v3/files/{fileId}?uploadType=resumable` conservando el mismo ID de archivo en Drive en lugar de generar copias duplicadas.

---

## 🗄️ Modelo de Datos Local (SQLite + DataStore)

```mermaid
erDiagram
    UPLOADED_FILES {
        string id PK
        string local_relative_path
        string camera_origin
        string drive_file_id
        string drive_folder_id
        long file_size
        long last_modified_ms
        string md5_checksum
        long uploaded_at_ms
    }

    CAMERA_RULES {
        string id PK
        string name
        string target_folder
        string folder_patterns
        string file_extensions
        string filename_prefixes
        int priority
        boolean is_custom
        boolean is_enabled
    }

    EVENT_LOGS {
        string id PK
        long timestamp_ms
        string level
        string category
        string title
        string message
        string technical_detail
    }
```

### Preferencias en `DataStore`
- Cuenta de Google seleccionada (`accountEmail`, `accountDisplayName`)
- Carpeta raíz seleccionada en Google Drive (`driveRootFolderId`, `driveRootFolderName`)
- Política de red (`WIFI_ONLY` / `WIFI_AND_CELLULAR`)
- Modo de respaldo (`MANUAL` / `AUTOMATIC`)
- Apariencia (`LIGHT` / `DARK` / `SYSTEM`) y escala tipográfica (`0.85x`, `1.0x`, `1.15x`, `1.30x`)
- Actualizador GitHub (`autoCheckUpdates`, `updateCheckFrequency`, `autoDownloadOnWifi`, `lastUpdateCheckMillis`)
- Modo demostración (`demoModeEnabled`) para probar tarjetas SD simuladas en cualquier dispositivo o emulador.

### Actualizador automático de versiones (GitHub Releases + `FileProvider`)
`GitHubReleaseUpdateClient` consulta `GET /repos/laralbir/ext2drive/releases/latest`, compara etiquetas semánticas mediante `SemVerComparator`, descarga atómicamente el asset `.apk` firmado en `cacheDir/updates/` y `ApkInstaller` solicita al sistema Android su instalación segura verificando `REQUEST_INSTALL_PACKAGES`.

---

## 🔌 Seguridad ante Desconexión de Tarjeta SD / USB OTG

1. `ExternalStorageReceiver` escucha en tiempo real las acciones del sistema `ACTION_MEDIA_UNMOUNTED`, `ACTION_MEDIA_EJECT`, `ACTION_MEDIA_BAD_REMOVAL` y `UsbManager.ACTION_USB_DEVICE_DETACHED`.
2. Adicionalmente, `BackupEngine` comprueba durante el streaming si el `DocumentFile` sigue siendo legible; ante una `IOException` de lectura o una notificación del receptor USB, cancela la petición HTTP en curso y emite `BackupError.StorageDisconnected`.
3. Ningún archivo a medias se marca como subido en SQLite.

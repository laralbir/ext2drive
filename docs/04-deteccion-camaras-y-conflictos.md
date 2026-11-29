# 📷 04 — Detección de Cámaras y Conflictos (Estilo FileZilla)

## 🔍 Cómo averigua Ext2Drive la procedencia de los archivos

Cuando conectas una tarjeta SD o pendrive, las cámaras crean estructuras `DCIM/` muy características. El motor `CameraDetector` evalúa las reglas activas ordenadas por **prioridad**, combinando tres señales:

1. **Nombre de carpetas** (p. ej. `100NCZ50`, `100GOPRO`, `Camera01`).
2. **Archivos o extensiones específicas** (p. ej. `.NEF`, `.insv`, `.insp`, `MISC/version.txt`).
3. **Prefijos de nombre de archivo** (p. ej. `GX`, `GH`, `DSC_`, `VID_*_00_`).

### 📊 Tabla de firmas incorporadas por defecto

| Origen (`targetFolder`) | Carpetas clave | Extensiones / Archivos | Prefijos típicos | Ejemplos reales |
| :--- | :--- | :--- | :--- | :--- |
| **`nikon`** | `100NCZ50`, `100NIKON`, `101NIKON`, `NCZ_*` | `.nef`, `.nrw`, `.ndf` | `DSC_`, `NCZ_` | **Nikon Z50II**, Z6III, D7500 |
| **`gopro`** | `100GOPRO`, `101GOPRO`, `GOPRO` | `.lrv`, `.thm`, `MISC/version.txt` | `GX`, `GH`, `GOPR`, `GP` | **GoPro HERO 9 Black**, 10, 11, 12 |
| **`insta360`** | `Camera01`, `Camera02`, `Insta360` | `.insv`, `.insp`, `fileinfo_list.list` | `VID_`, `IMG_`, `LRV_` | **Insta360 X4**, X3, Ace Pro |
| **`dji`** | `100MEDIA`, `DJI_001`, `PANORAMA` | `.dng`, `.srt` | `DJI_` | DJI Osmo Pocket / Mavic / Mini |
| **`sony`** | `100MSDCF`, `M4ROOT`, `CLIP` | `.arw`, `.xavc` | `DSC0`, `C00` | Sony Alpha A7 / ZV-E10 |
| **`canon`** | `100CANON`, `101CANON`, `CANONMSC` | `.cr2`, `.cr3` | `IMG_`, `MVI_` | Canon EOS R / PowerShot |
| **`fujifilm`** | `100_FUJI`, `101_FUJI` | `.raf` | `DSCF` | Fujifilm X-T5 / X100VI |

> [!NOTE]
> El listado completo es **100% personalizable** desde la pantalla *Reglas de cámaras*: puedes cambiar la carpeta destino (por ejemplo `nikon` → `Camaras/Nikon_Z50II`), desactivar marcas o añadir nuevas reglas con tus propios patrones.

---

## ❓ Flujo cuando no se detecta la procedencia

Si ninguna regla coincide (por ejemplo, una memoria USB con documentos varios o una cámara menos común):
1. El respaldo **se detiene amablemente** antes de subir nada y abre el diálogo **"Origen no reconocido"**.
2. El usuario puede escribir o elegir el nombre de la subcarpeta en Google Drive (p. ej. `varios` o `sony_rx100`).
3. Opcionalmente marca **"Recordar esta carpeta como nueva regla"** para futuras ocasiones.

---

## 🛠️ Resolución de conflictos estilo FileZilla

Cuando un archivo ya existe en el destino de Google Drive, `BackupPlanner` distingue dos casos:

- **Archivo idéntico** (mismo tamaño y fecha/checksum): se **omite silenciosamente** como ya subido para ahorrar tiempo y datos.
- **Archivo modificado** (cambió el tamaño o la fecha de modificación): se dispara el flujo interactivo de conflicto inspirado en FileZilla.

```mermaid
flowchart TD
    C["⚠️ Conflicto detectado:<br/>archivo local ≠ archivo en Drive"] --> P{"¿Hay política de sesión activa?"}
    P -- "Sobreescribir siempre" --> O["♻️ Sobreescribir (PATCH)"]
    P -- "Omitir siempre" --> S["⏭️ Omitir archivo"]
    P -- "Renombrar siempre" --> R["🏷️ Renombrar: nombre (2).ext"]
    P -- "Si es más reciente" --> N{"localTime > remoteTime?"}
    N -- Sí --> O
    N -- No --> S
    P -- "Preguntar al usuario" --> D["🪟 Mostrar diálogo FileZilla"]
    D --> U["Usuario elige acción +<br/>checkbox 'Aplicar durante todo este backup'"]
    U --> O
    U --> S
    U --> R
```

### Opciones disponibles en el diálogo
1. **Sobreescribir** (reemplaza el archivo en Google Drive).
2. **Omitir** (conserva el archivo de Drive y pasa al siguiente).
3. **Renombrar** (sube la nueva versión como `archivo (2).ext`).
4. Modificadores aplicables a toda la sesión actual de backup:
   - *Sobreescribir siempre durante este backup*
   - *Sobreescribir solo si el origen es más reciente*
   - *Sobreescribir solo si cambia el tamaño*
   - *Omitir siempre durante este backup*
   - *Renombrar siempre durante este backup*

# 🎯 01 — Visión y Producto

## 🌟 ¿Qué problema resuelve Ext2Drive?

Cuando un fotógrafo, videógrafo o viajero está fuera de casa con varias cámaras (**Nikon Z50II**, **GoPro HERO 9 Black**, **Insta360 X4**, drones DJI, etc.), suele llevar tarjetas SD llenas de material valioso y **no quiere depender de un ordenador portátil** para poner sus archivos a salvo en la nube.

Los flujos manuales actuales en Android presentan tres fricciones graves:
1. **Desorden en Google Drive:** Copiar carpetas `DCIM` a mano mezcla archivos de distintas cámaras o obliga a crear subcarpetas manualmente cada vez.
2. **Duplicados y tiempo perdido:** Sin un control inteligente, volver a respaldar la misma tarjeta sube de nuevo cientos de megas o gigas ya guardados.
3. **Cortes en segundo plano y cero visibilidad:** Si Android suspende la app o se suelta el lector USB OTG, la subida falla en silencio sin saber qué archivos quedaron a salvo.

---

## 💡 Propuesta de valor

**Ext2Drive** (`ext2drive.laralnet.com`) convierte cualquier smartphone o tablet Android en una **estación de respaldo inteligente, suave y transparente**:

- 🧠 **Clasificación automática por cámara:** Inspecciona la estructura real de carpetas y extensiones de la tarjeta para deducir la procedencia (`nikon`, `gopro`, `insta360`, `dji`, `sony`, `canon`, `fujifilm`...) y archivar cada respaldo en su carpeta correspondiente.
- 🤝 **Control total en conflictos (estilo FileZilla):** Si un archivo ya existía y cambió en la tarjeta SD, la app pregunta claramente qué hacer y permite recordar la decisión durante todo ese respaldo.
- 📡 **Ejecución resiliente en segundo plano:** Funciona como servicio en primer plano (`ForegroundService`) mostrando porcentaje, MB/GB subidos, velocidad (`MB/s`), tiempo restante estimado (`ETA`) y un botón inmediato para abortar de forma segura.
- 🎨 **Diseño amigable ("Soft Slate & Indigo"):** Alejado de la rigidez del Material básico, con tarjetas suaves, modo claro y oscuro, tamaño de texto configurable y adaptación nativa tanto a teléfonos como a tablets.

---

## 📸 Casos de uso principales

| Escenario | Dispositivo / Tarjeta | Qué detecta Ext2Drive | Carpeta destino sugerida en Drive |
| :--- | :--- | :--- | :--- |
| 📷 Sesión fotográfica | **Nikon Z50II** | `DCIM/100NCZ50`, `.NEF`, `DSC_*.JPG` | `Ext2Drive Backups/nikon` |
| 🏄 Acción y deporte | **GoPro HERO 9 Black** | `DCIM/100GOPRO`, `GX*.MP4`, `MISC/version.txt` | `Ext2Drive Backups/gopro` |
| 🌐 Vídeo 360° | **Insta360 X4** | `DCIM/Camera01`, `.insv`, `.insp`, `fileinfo_list.list` | `Ext2Drive Backups/insta360` |
| ❓ Tarjeta genérica o USB | **Pendrive / Lector mixto** | Sin firma de cámara conocida | *Pregunta al usuario y permite guardar una nueva regla* |

---

## 🗺️ Recorrido de experiencia de usuario (UX)

```mermaid
flowchart TD
    S1["1️⃣ Pantalla de Inicio<br/>Resumen de tarjeta conectada y cuenta Drive"] --> S2["2️⃣ Explorador<br/>Elegir todo o marcar carpetas/archivos"]
    S1 --> S3["3️⃣ Backup en Curso<br/>Anillo radial, MB/s, ETA y cola"]
    S2 --> S3
    S3 --> S4["4️⃣ Diálogos Inteligentes<br/>Origen desconocido o Conflicto FileZilla"]
    S1 --> S5["5️⃣ Ajustes y Reglas<br/>Wi-Fi/Datos, Auto/Manual, Tema, Letra, Cámaras"]
    S1 --> S6["6️⃣ Log de Eventos y Acerca de<br/>Diagnóstico claro y licencias Open Source"]
```

---

## 🧩 Pilares de diseño visual

- **Claridad sin ruido:** Tarjetas blancas (o pizarra profunda en modo oscuro) con bordes sutiles de `1dp` en lugar de sombras pesadas.
- **Datos fiables a golpe de vista:** Cifras de capacidad, velocidad y tiempo restante con tipografía monoespaciada tabular (`JetBrains Mono`) para que los números no "salten" mientras cambian.
- **Accesibilidad real:** Escala de texto configurable en 4 niveles (`Compacto`, `Normal`, `Grande`, `Extra grande`) y soporte nativo de navegación inferior en smartphone y barra lateral (`NavigationRail`) en tablet.

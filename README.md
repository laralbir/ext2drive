# 📸☁️ Ext2Drive

> **Backups inteligentes y amigables desde tarjetas SD y almacenamientos externos hacia Google Drive.**

[![License](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android_8.0%2B_(API_26%2B)-3DDC84.svg)]()
[![User Guide](https://img.shields.io/badge/Gu%C3%ADa_de_Usuario-GitHub_Pages-16A39A.svg)](https://laralbir.github.io/ext2drive/)
[![Package](https://img.shields.io/badge/Package-com.laralnet.ext2drive-3B66F5.svg)]()

**Ext2Drive** es una aplicación Android nativa de código abierto diseñada para fotógrafos, creadores de contenido y viajeros que necesitan respaldar tarjetas SD (Nikon Z50II, GoPro HERO 9 Black, Insta360 X4, DJI, Sony, Canon, etc.) y unidades USB conectadas por OTG directamente hacia su cuenta de Google Drive, sin PC de por medio.

---

## ✨ Características principales

- 🔍 **Detección automática de cámara y procedencia**: Analiza carpetas (`100NCZ50`, `100GOPRO`, `Camera01`...) y extensiones (`.NEF`, `.MP4`, `.insv`, `.insp`) para organizar automáticamente en subcarpetas (`nikon/`, `gopro/`, `insta360/`, etc.). Si no reconoce la tarjeta, te pregunta dónde guardarla y permite crear nuevas reglas.
- 🗂️ **Todo o selección granular**: Haz copia de seguridad de toda la tarjeta con un toque o selecciona carpetas y ficheros individuales.
- 🔄 **Deduplicación y resolución de conflictos estilo FileZilla**: Omite archivos ya subidos. Si un archivo cambió en la tarjeta SD, te permite decidir: *Sobreescribir*, *Omitir*, *Renombrar*, o aplicar *Sobreescribir siempre durante este backup*, *si es más reciente*, etc.
- 📊 **Telemetría en vivo y segundo plano**: Progreso en porcentaje, MB/GB subidos, velocidad en MB/s y tiempo estimado (ETA) tanto en pantalla como en la notificación persistente, con botón para **abortar** en cualquier momento y detección segura de desconexión USB.
- ⚙️ **Totalmente configurable**: Selector de cuenta Google Drive, carpeta destino, solo Wi-Fi o datos móviles, backup automático al conectar o manual, modo claro/oscuro, tamaño de texto configurable y soporte adaptado a smartphone y tablet.
- 🛡️ **Tolerante a fallos y transparente**: Registro detallado de eventos y errores, versión y listado completo de librerías de terceros open source.
- 🔄 **Actualizador automático desde GitHub**: Comprueba nuevas versiones firmadas en GitHub Releases con frecuencia configurable (manual, al abrir, diaria o semanal) y descarga opcional solo por Wi-Fi.

---

## 📚 Documentación y Guías

- 🌐 **Guía de usuario online (GitHub Pages)**: <https://laralbir.github.io/ext2drive/>
- 🛠️ **Documentación técnica y de producto (SDD, arquitectura, TDD, Git Flow)**: [`/docs`](docs/README.md)
- 📖 **Guías de usuario en HTML locales (sin tecnicismos, con capturas y descargo de responsabilidad)**: [`/guides`](guides/index.html)
- 📲 **Despliegue por USB o Wi-Fi**: Usa `./scripts/deploy-device.sh --usb` o `./scripts/deploy-device.sh --wifi <IP:PUERTO>` (ver `--help` para emparejamiento inalámbrico Android 11+ y modo `--usb-to-wifi`).

---

## 📜 Metodología y Licencia

- **Spec-Driven Development (SDD)** y **Test-Driven Development (TDD)**
- **Git Flow** (`main`, `develop`, `feature/*`, `release/*`) + **Conventional Commits v1.0.0**
- **Licencia Open Source:** [Apache License 2.0](LICENSE)

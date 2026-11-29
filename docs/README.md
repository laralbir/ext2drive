# 📚 Documentación de Ext2Drive (`/docs`)

> [!NOTE]
> Esta documentación sigue el enfoque **SDD (Spec-Driven Development)** y está diseñada para ser clara tanto para **Negocio / Producto** como para **Ingeniería y QA**.

---

## 🧭 Mapa de documentación

| Documento | Audiencia principal | Contenido clave |
| :--- | :--- | :--- |
| 🎯 [01 — Visión y Producto](01-vision-y-producto.md) | Negocio, Producto, Diseño | Problema que resuelve, propuesta de valor, casos de uso con Nikon Z50II, GoPro HERO 9 Black e Insta360 X4, y principios UX |
| 📋 [02 — Especificación Funcional (SDD)](02-especificacion-funcional-sdd.md) | Producto, QA, Ingeniería | Requisitos funcionales (`RF-01`..`RF-15`), no funcionales (`RNF-01`..`RNF-08`), criterios Gherkin y máquina de estados del backup |
| 🏗️ [03 — Arquitectura Técnica](03-arquitectura-tecnica.md) | Ingeniería, Arquitectura | Capas limpias, flujo de subida resumible a Google Drive API v3, esquema SQLite, acceso SAF/USB y ejecución en segundo plano |
| 📷 [04 — Detección de Cámaras y Conflictos](04-deteccion-camaras-y-conflictos.md) | Producto, Ingeniería | Reglas de identificación automática, editor de directorios, flujo de origen desconocido y resolución estilo FileZilla |
| 🧪 [05 — Estrategia TDD y Calidad](05-estrategia-tdd-y-calidad.md) | Ingeniería, QA | Ciclo Red-Green-Refactor, pirámide de pruebas, simulación de errores USB/red y registro de eventos |
| 🔀 [06 — Git Flow, Releases y Licencia](06-git-flow-releases-y-licencia.md) | DevOps, Legal, Equipo | Ramas Git Flow, Conventional Commits v1.0.0, firmado de APKs, configuración OAuth Google Cloud y elección de Apache 2.0 |

---

## 🚀 Vista rápida del flujo principal

```mermaid
flowchart LR
    A["🔌 Conectar SD / USB OTG"] --> B["🔍 Analizar carpetas y archivos"]
    B --> C{"📷 ¿Origen conocido?"}
    C -- "Sí (Nikon / GoPro / Insta360...)" --> D["📁 Asignar subcarpeta en Drive"]
    C -- "No" --> E["❓ Preguntar carpeta al usuario"]
    E --> D
    D --> F["⚡ Comparar ya subidos / cambios"]
    F --> G{"⚠️ ¿Archivo modificado?"}
    G -- "No" --> H["☁️ Subida resumible en segundo plano"]
    G -- "Sí" --> I["🛠️ Diálogo FileZilla (Sobreescribir / Omitir / Renombrar)"]
    I --> H
    H --> J["✅ Notificación, resumen y log"]
```

> [!TIP]
> Si buscas instrucciones sencillas paso a paso para usuarios finales (sin tecnicismos), abre el directorio [`/guides`](../guides/index.html).

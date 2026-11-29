# 🧪 05 — Estrategia TDD y Calidad

## 🔄 Metodología TDD (Red → Green → Refactor)

Toda la lógica crítica de **Ext2Drive** se desarrolla siguiendo **Test-Driven Development**:

1. **Red:** Escribir primero la prueba unitaria expresando el requisito de la especificación (`/docs/02-especificacion-funcional-sdd.md`) y confirmar que falla.
2. **Green:** Implementar el código mínimo, limpio y tipado en la capa `domain` o `data` hasta que la suite pase en verde.
3. **Refactor:** Eliminar duplicaciones, mejorar nombres y legibilidad manteniendo el 100% de las pruebas en verde.

---

## 🔺 Pirámide de pruebas de Ext2Drive

```mermaid
flowchart TB
    E2E["📱 Verificación en Emulador Android<br/>Instalación APK release firmada, navegación UI y capturas reales"]
    INT["🌐 Tests de Integración HTTP<br/>MockWebServer con GoogleDriveRestClient (resumable upload, 401/429/507)"]
    UNIT["⚡ Tests Unitarios de Dominio (JVM)<br/>CameraDetector, ConflictResolver, BackupPlanner, Telemetry, ErrorHandler, BackupEngine"]

    UNIT --> INT --> E2E
```

### Cobertura clave de las suites TDD

| Suite de test | Qué verifica |
| :--- | :--- |
| `CameraDetectorTest` | Identificación de Nikon Z50II, GoPro HERO 9 Black, Insta360 X4, reglas personalizadas, prioridad y caso `Unknown`. |
| `ConflictResolverTest` | Políticas FileZilla (`OVERWRITE_ALL`, `SKIP_ALL`, `RENAME_ALL`, `OVERWRITE_IF_NEWER`, `OVERWRITE_IF_SIZE_DIFFERS`), generación de sufijos únicos y reseteo por sesión. |
| `BackupPlannerTest` | Selección completa vs parcial (carpetas y archivos sueltos), omisión de archivos idénticos y detección de conflictos cuando varía tamaño o fecha. |
| `TransferTelemetryTest` | Porcentaje exacto, cálculo de velocidad (`bytes/s`), ETA restante y formateo humano (`MB`, `GB`, `mm:ss`). |
| `ErrorHandlerTest` | Traducción de excepciones (`IOException` USB, `SocketTimeoutException`, HTTP 401/403/429/507) en errores tipados amigables y reintentables. |
| `BackupEngineTest` | Orquestación completa: bloqueo por política Wi-Fi, pausa por origen desconocido, diálogo asíncrono de conflicto, aborto limpio, desconexión de tarjeta SD en mitad de la subida y escritura en `EventLogStore`. |
| `GoogleDriveRestClientTest` | Peticiones HTTP v3 contra `MockWebServer` (búsqueda/creación de carpetas, subida resumible `POST`/`PATCH`, envío de Bearer token y manejo de errores). |

---

## 🧯 Resiliencia y registro de errores

- **Reintentos inteligentes:** Errores transitorios (`429 Too Many Requests`, `503`, timeouts puntuales) aplican backoff exponencial corto antes de rendirse.
- **Errores fatales inmediatos:** Desconexión de tarjeta SD (`StorageDisconnected`), token revocado (`401`), o falta de espacio en Google Drive (`507` / `storageQuotaExceeded`) detienen la cola de inmediato con un mensaje comprensible y accionable.
- **Log de eventos y errores:** Toda acción relevante (`INFO`, `WARNING`, `ERROR`) queda persistida en SQLite con marca temporal, descripción en lenguaje natural y detalle técnico expandible para diagnóstico.

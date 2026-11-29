# 🔀 06 — Git Flow, Releases Firmadas, OAuth y Licencia Open Source

## 🌿 Flujo de trabajo Git Flow

El repositorio oficial en GitHub (`https://github.com/laralbir/ext2drive`) sigue **Git Flow** estricto con **Conventional Commits v1.0.0** (`feat:`, `fix:`, `docs:`, `test:`, `build:`, `ci:`, `chore:`):

```mermaid
gitGraph
    commit id: "chore(repo): init"
    branch develop
    checkout develop
    branch feature/sdd-documentation
    commit id: "docs(sdd): specs"
    checkout develop
    merge feature/sdd-documentation
    branch feature/android-scaffold
    commit id: "feat(design): theme"
    checkout develop
    merge feature/android-scaffold
    branch feature/domain-tdd
    commit id: "test(domain): tdd"
    commit id: "feat(domain): engine"
    checkout develop
    merge feature/domain-tdd
    branch release/v1.0.0
    commit id: "chore(release): 1.0.0"
    checkout main
    merge release/v1.0.0 tag: "v1.0.0"
    checkout develop
    merge release/v1.0.0
```

- **`main`:** Código en producción. Cada merge desde `release/*` genera un tag anotado (`v1.0.0`) y una GitHub Release con el APK firmado.
- **`develop`:** Rama de integración continua donde convergen todas las `feature/*` mediante merges `--no-ff`.
- **`feature/*`:** Ramas efímeras para cada incremento funcional o técnico.
- **`release/*`:** Preparación de versión, changelog, verificación de firma y publicación.

---

## 🔐 Gestión segura de Keystore y Firmado de APKs

> [!CAUTION]
> **Nunca** se debe subir un archivo `.jks`, `.keystore` o `keystore.properties` al repositorio Git. El archivo `.gitignore` bloquea explícitamente todos estos patrones.

### Cómo funciona el firmado en local y en CI/CD
1. **En local:** El almacén PKCS12 reside fuera del repositorio (`~/.ext2drive/keystore/ext2drive-release.jks`), referenciado mediante `keystore.properties` (ignorado por Git; se versiona `keystore.properties.example` como plantilla).
2. **En GitHub Actions (`.github/workflows/release.yml`):** Al publicar un tag `v*`, el workflow decodifica los **GitHub Secrets** (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`), compila `./gradlew assembleRelease`, verifica la firma con `apksigner` y adjunta el APK firmado a la release de GitHub.

### 🌐 Configuración de OAuth Google Drive (`ext2drive.laralnet.com`)
Para habilitar la autenticación real de Google Drive en tu proyecto propio de Google Cloud Console:
1. Crea un proyecto en [Google Cloud Console](https://console.cloud.google.com/) y habilita la **Google Drive API**.
2. Configura la pantalla de consentimiento OAuth con el dominio `ext2drive.laralnet.com` y el scope `https://www.googleapis.com/auth/drive.file`.
3. Crea un **ID de cliente OAuth 2.0 para Android** con:
   - **Nombre del paquete:** `com.laralnet.ext2drive`
   - **Huella SHA-1 del certificado de firma (release):** `A9:A9:1E:45:F9:98:F8:DF:B8:50:06:D5:2E:BC:2B:83:E5:A8:9A:D9`
   - **Huella SHA-256:** `14:3F:90:60:AB:0E:73:EB:B6:BB:04:98:AE:DB:FA:EE:70:FF:D0:3F:09:18:3F:CE:1A:CC:1A:EB:6E:20:5E:D5`

---

## 📲 Despliegue rápido en dispositivos por USB o Wi-Fi

El proyecto incluye el script [`scripts/deploy-device.sh`](../scripts/deploy-device.sh) para compilar e instalar la app en dispositivos Android reales o emuladores mediante ADB:

```bash
# Por cable USB (compila debug, instala y abre la app)
./scripts/deploy-device.sh --usb

# Instalar APK release firmado por USB
./scripts/deploy-device.sh --variant release --usb

# Pasar de USB a Wi-Fi automáticamente (adb tcpip 5555)
./scripts/deploy-device.sh --usb-to-wifi

# Conectar directamente por Wi-Fi
./scripts/deploy-device.sh --wifi 192.168.1.45:5555

# Emparejamiento inalámbrico Android 11+ (código de 6 dígitos)
./scripts/deploy-device.sh --pair 192.168.1.45:37123 --code 482910 --wifi 192.168.1.45:41205
```

---

## ⚖️ Elección de Licencia Open Source: Apache License 2.0

Se ha seleccionado **Apache License 2.0** frente a otras licencias open source tras evaluar el ecosistema Android y Google Drive:

| Criterio | Apache License 2.0 ✅ | MIT | GPL v3 |
| :--- | :--- | :--- | :--- |
| **Compatibilidad con Android / AOSP / Jetpack** | Nativa (es la licencia de AOSP y Jetpack) | Alta | Compleja con SDKs propietarios (Play Services) |
| **Concesión explícita de patentes** | **Sí** (protege a usuarios y contribuidores) | No | Sí |
| **Permisividad para forks y comunidad** | Alta (permite uso personal y comercial con atribución) | Alta | Obliga a copyleft fuerte |
| **Compatibilidad con Google Play Services Auth** | Total, sin fricciones legales | Total | Posible incompatibilidad de redistribución |

> [!NOTE]
> Todas las librerías de terceros incluidas en Ext2Drive utilizan licencias compatibles (principalmente **Apache 2.0** y **SIL Open Font License 1.1** para las fuentes) y se muestran listadas con su versión y licencia dentro de la pantalla **Acerca de** de la aplicación.

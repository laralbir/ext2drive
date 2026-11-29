#!/usr/bin/env bash
set -euo pipefail

# ==============================================================================
# Ext2Drive — Script de compilación e instalación por USB o Wi-Fi (ADB)
# Uso: ./scripts/deploy-device.sh [opciones]
# ==============================================================================

APP_ID="com.laralnet.ext2drive"
MAIN_ACTIVITY="com.laralnet.ext2drive/.MainActivity"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"

MODE="usb"
VARIANT="debug"
APK_PATH=""
SERIAL=""
WIFI_ADDR=""
PAIR_ADDR=""
PAIR_CODE=""
BUILD_APP=true
LAUNCH_APP=true

print_help() {
  cat << 'EOF'
Ext2Drive — Despliegue en dispositivos Android por USB o Wi-Fi

Uso:
  ./scripts/deploy-device.sh [opciones]

Modos de conexión:
  --usb                   Instala en dispositivo conectado por cable USB o emulador (por defecto)
  --wifi <IP[:PUERTO]>    Conecta por ADB sobre Wi-Fi (puerto 5555 si se omite) e instala
  --pair <IP:PUERTO>      Empareja Android 11+ por Depuración Inalámbrica antes de conectar
  --code <PIN>            Código de emparejamiento de 6 dígitos (junto con --pair)
  --usb-to-wifi           Activa ADB TCP/IP (5555) en un móvil conectado por USB, obtiene su IP
                          Wi-Fi y cambia la conexión a inalámbrica automáticamente

Opciones de compilación e instalación:
  --variant <debug|release>   Variante a compilar (por defecto: debug)
  --apk <ruta>                Ruta a un APK concreto (implica --no-build)
  --serial <id>               Serial ADB explícito (útil si hay varios dispositivos)
  --no-build                  No compilar; usa el último APK existente
  --no-launch                 Instala sin abrir la aplicación al terminar
  -h, --help                  Muestra esta ayuda

Ejemplos:
  ./scripts/deploy-device.sh --usb
  ./scripts/deploy-device.sh --variant release --usb
  ./scripts/deploy-device.sh --usb-to-wifi
  ./scripts/deploy-device.sh --wifi 192.168.1.45:5555
  ./scripts/deploy-device.sh --pair 192.168.1.45:37123 --code 482910 --wifi 192.168.1.45:41205
EOF
}

log_info()  { printf "\033[1;34m[Ext2Drive]\033[0m %s\n" "$*"; }
log_ok()    { printf "\033[1;32m[OK]\033[0m %s\n" "$*"; }
log_warn()  { printf "\033[1;33m[AVISO]\033[0m %s\n" "$*"; }
log_err()   { printf "\033[1;31m[ERROR]\033[0m %s\n" "$*" >&2; }

while [[ $# -gt 0 ]]; do
  case "$1" in
    --usb)
      MODE="usb"
      shift
      ;;
    --wifi)
      MODE="wifi"
      WIFI_ADDR="${2:-}"
      if [[ -z "$WIFI_ADDR" ]]; then
        log_err "Debes indicar la dirección IP (y opcionalmente :PUERTO) tras --wifi"
        exit 1
      fi
      shift 2
      ;;
    --pair)
      PAIR_ADDR="${2:-}"
      shift 2
      ;;
    --code)
      PAIR_CODE="${2:-}"
      shift 2
      ;;
    --usb-to-wifi)
      MODE="usb-to-wifi"
      shift
      ;;
    --variant)
      VARIANT="${2:-debug}"
      if [[ "$VARIANT" != "debug" && "$VARIANT" != "release" ]]; then
        log_err "Variante inválida '$VARIANT'. Usa 'debug' o 'release'."
        exit 1
      fi
      shift 2
      ;;
    --apk)
      APK_PATH="${2:-}"
      BUILD_APP=false
      shift 2
      ;;
    --serial)
      SERIAL="${2:-}"
      shift 2
      ;;
    --no-build)
      BUILD_APP=false
      shift
      ;;
    --no-launch)
      LAUNCH_APP=false
      shift
      ;;
    -h|--help)
      print_help
      exit 0
      ;;
    *)
      log_err "Opción desconocida: $1"
      print_help
      exit 1
      ;;
  esac
done

# Localizar adb
find_adb() {
  if command -v adb >/dev/null 2>&1; then
    command -v adb
  elif [[ -n "${ANDROID_HOME:-}" && -x "${ANDROID_HOME}/platform-tools/adb" ]]; then
    echo "${ANDROID_HOME}/platform-tools/adb"
  elif [[ -x "${HOME}/Library/Android/sdk/platform-tools/adb" ]]; then
    echo "${HOME}/Library/Android/sdk/platform-tools/adb"
  else
    return 1
  fi
}

ADB_BIN="$(find_adb || true)"
if [[ -z "$ADB_BIN" ]]; then
  log_err "No se encontró 'adb'. Asegúrate de tener Android SDK Platform-Tools en PATH o ANDROID_HOME."
  exit 1
fi

# Configurar JAVA_HOME compatible si hace falta (Android Studio JBR 21 en macOS)
if [[ -z "${JAVA_HOME:-}" && -d "/Applications/Android Studio.app/Contents/jbr/Contents/Home" ]]; then
  export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
fi

# 1. Emparejamiento inalámbrico opcional (Android 11+)
if [[ -n "$PAIR_ADDR" ]]; then
  if [[ -z "$PAIR_CODE" ]]; then
    read -r -p "Introduce el código de emparejamiento de 6 dígitos: " PAIR_CODE
  fi
  log_info "Emparejando con $PAIR_ADDR..."
  "$ADB_BIN" pair "$PAIR_ADDR" "$PAIR_CODE"
fi

# 2. Gestión de conexión según modo
if [[ "$MODE" == "wifi" ]]; then
  if [[ "$WIFI_ADDR" != *:* ]]; then
    WIFI_ADDR="${WIFI_ADDR}:5555"
  fi
  log_info "Conectando por Wi-Fi a $WIFI_ADDR..."
  "$ADB_BIN" connect "$WIFI_ADDR"
  SERIAL="$WIFI_ADDR"
elif [[ "$MODE" == "usb-to-wifi" ]]; then
  USB_SERIAL="$SERIAL"
  if [[ -z "$USB_SERIAL" ]]; then
    USB_SERIAL="$("$ADB_BIN" devices | awk 'NR>1 && $2=="device" && $1 !~ /:/ {print $1; exit}')"
  fi
  if [[ -z "$USB_SERIAL" ]]; then
    log_err "No se detectó ningún dispositivo conectado por USB en estado 'device'."
    exit 1
  fi
  log_info "Activando modo ADB TCP/IP (puerto 5555) en $USB_SERIAL..."
  "$ADB_BIN" -s "$USB_SERIAL" tcpip 5555
  sleep 2
  DEVICE_IP="$("$ADB_BIN" -s "$USB_SERIAL" shell ip -f inet addr show wlan0 | awk '/inet / {print $2}' | cut -d/ -f1 | head -n1 | tr -d '\r')"
  if [[ -z "$DEVICE_IP" ]]; then
    log_err "No se pudo detectar la IP Wi-Fi (wlan0) del dispositivo. Conéctalo a la misma red Wi-Fi e inténtalo de nuevo."
    exit 1
  fi
  SERIAL="${DEVICE_IP}:5555"
  log_info "Conectando por Wi-Fi a $SERIAL..."
  "$ADB_BIN" connect "$SERIAL"
  log_ok "Ya puedes desconectar el cable USB si lo deseas."
fi

# 3. Selección de dispositivo si no se especificó serial
if [[ -z "$SERIAL" ]]; then
  mapfile_devices=()
  while IFS= read -r line; do
    [[ -n "$line" ]] && mapfile_devices+=("$line")
  done < <("$ADB_BIN" devices | awk 'NR>1 && $2=="device" {print $1}')

  if [[ ${#mapfile_devices[@]} -eq 0 ]]; then
    log_err "No hay dispositivos Android conectados ni autorizados."
    log_info "Comprueba que la Depuración USB o Inalámbrica esté activa y acepta el diálogo en la pantalla del teléfono."
    exit 1
  elif [[ ${#mapfile_devices[@]} -eq 1 ]]; then
    SERIAL="${mapfile_devices[0]}"
  else
    log_info "Se detectaron varios dispositivos:"
    for i in "${!mapfile_devices[@]}"; do
      MODEL="$("$ADB_BIN" -s "${mapfile_devices[$i]}" shell getprop ro.product.model 2>/dev/null | tr -d '\r' || echo "Android")"
      printf "  [%d] %s (%s)\n" "$((i+1))" "${mapfile_devices[$i]}" "$MODEL"
    done
    read -r -p "Elige un número [1-${#mapfile_devices[@]}]: " CHOICE
    IDX=$((CHOICE - 1))
    if [[ $IDX -lt 0 || $IDX -ge ${#mapfile_devices[@]} ]]; then
      log_err "Selección fuera de rango."
      exit 1
    fi
    SERIAL="${mapfile_devices[$IDX]}"
  fi
fi

# 4. Compilación si procede
if [[ "$BUILD_APP" == true ]]; then
  cd "$ROOT_DIR"
  if [[ "$VARIANT" == "release" ]]; then
    log_info "Compilando APK release firmada..."
    ./gradlew assembleRelease --no-daemon
    APK_PATH="${ROOT_DIR}/app/build/outputs/apk/release/app-release.apk"
  else
    log_info "Compilando APK debug..."
    ./gradlew assembleDebug --no-daemon
    APK_PATH="${ROOT_DIR}/app/build/outputs/apk/debug/app-debug.apk"
  fi
elif [[ -z "$APK_PATH" ]]; then
  if [[ "$VARIANT" == "release" ]]; then
    APK_PATH="${ROOT_DIR}/app/build/outputs/apk/release/app-release.apk"
  else
    APK_PATH="${ROOT_DIR}/app/build/outputs/apk/debug/app-debug.apk"
  fi
fi

if [[ ! -f "$APK_PATH" ]]; then
  log_err "No existe el APK en: $APK_PATH"
  exit 1
fi

# 5. Instalación y arranque
log_info "Instalando $(basename "$APK_PATH") en dispositivo '$SERIAL'..."
"$ADB_BIN" -s "$SERIAL" install -r -d "$APK_PATH"
log_ok "Instalación completada."

if [[ "$LAUNCH_APP" == true ]]; then
  log_info "Iniciando $MAIN_ACTIVITY..."
  "$ADB_BIN" -s "$SERIAL" shell am start -n "$MAIN_ACTIVITY"
  log_ok "Ext2Drive abierta en $SERIAL."
fi
